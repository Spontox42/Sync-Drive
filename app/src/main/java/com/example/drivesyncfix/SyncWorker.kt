package com.example.drivesyncfix

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.drivesyncfix.data.SyncSettings
import com.example.drivesyncfix.data.SyncSettingsRepository
import com.example.drivesyncfix.domain.ConflictResolutionChoice
import com.example.drivesyncfix.domain.LocalFileSnapshot
import com.example.drivesyncfix.domain.RemoteFileSnapshot
import com.example.drivesyncfix.domain.SyncActionDecision
import com.example.drivesyncfix.domain.SyncConflictEvaluator
import com.example.drivesyncfix.domain.SyncConflictResolver
import com.example.drivesyncfix.domain.SyncMode
import com.example.drivesyncfix.domain.TransferSlotParser
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Multi-mode parallel Google Drive sync engine supporting:
 *   - TWO_WAY (newest modified time wins conflicts)
 *   - UPLOAD_ONLY (device -> Drive, keep local)
 *   - DOWNLOAD_ONLY (Drive -> device, keep on Drive)
 *   - MOVE_TO_DRIVE (upload & delete local after verified Drive ID)
 *   - MOVE_TO_LOCAL (atomic download & trash Drive copy after verification)
 */
class SyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME_MANUAL_SYNC = "manual_sync"
        const val WORK_NAME_PERIODIC_SYNC = "daily_sync"
        private const val NOTIFICATION_CHANNEL_ID = "sync_channel"
        private const val NOTIFICATION_ID = 1001
        const val PARALLEL_UPLOADS = SyncSettings.DEFAULT_PARALLEL_UPLOADS

        // Progress data keys
        const val KEY_STATUS = "status"
        const val KEY_CURRENT_FILE = "current_file"
        const val KEY_CURRENT_PAIR = "current_pair"
        const val KEY_FILES_DONE = "files_done"
        const val KEY_FILES_TOTAL = "files_total"
        const val KEY_FILES_UPLOADED = "files_uploaded"
        const val KEY_FILES_DOWNLOADED = "files_downloaded"
        const val KEY_FILES_MOVED = "files_moved"
        const val KEY_FILES_SKIPPED = "files_skipped"
        const val KEY_FILES_FAILED = "files_failed"
        const val KEY_FORCE_SYNC = "force_sync"
        const val KEY_RETRY_FAILED_ONLY = "retry_failed_only"
        const val KEY_TARGET_PAIR_ID = "target_pair_id"

        // Active simultaneous transfer slots (supports 1..6 configurable workers)
        const val KEY_ACTIVE_COUNT = "active_count"
        const val KEY_SLOT_0 = "slot_0"
        const val KEY_SLOT_1 = "slot_1"
        const val KEY_SLOT_2 = "slot_2"
        const val KEY_SLOT_3 = "slot_3"
        const val KEY_SLOT_4 = "slot_4"
        const val KEY_SLOT_5 = "slot_5"

        val SLOT_KEYS = listOf(
            KEY_SLOT_0,
            KEY_SLOT_1,
            KEY_SLOT_2,
            KEY_SLOT_3,
            KEY_SLOT_4,
            KEY_SLOT_5
        )

        const val STATUS_SCANNING = "scanning"
        const val STATUS_SYNCING = "syncing"
        const val STATUS_COMPLETE = "complete"
        const val STATUS_FAILED = "failed"
    }

    data class ActiveTransfer(
        val fileName: String,
        @Volatile var bytesTransferred: Long,
        val totalBytes: Long
    )

    private data class TransferTask(
        val decision: SyncActionDecision,
        val pair: SyncPair,
        val relativePath: String,
        val localFile: File,
        val remoteFile: RemoteDriveFile?
    )

    private val atomicUploaded = AtomicInteger(0)
    private val atomicDownloaded = AtomicInteger(0)
    private val atomicMoved = AtomicInteger(0)
    private val atomicSkipped = AtomicInteger(0)
    private val atomicFailed = AtomicInteger(0)
    private val atomicConflicts = AtomicInteger(0)
    private val activeSlots = ConcurrentHashMap<Int, ActiveTransfer>()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            doSyncWork()
        } catch (e: Exception) {
            android.util.Log.e("SyncWorker", "Sync failed", e)
            reportProgress(
                status = STATUS_FAILED,
                currentFile = "Error: ${e.message}",
                currentPair = "",
                done = 0,
                total = 0
            )
            Result.failure(
                Data.Builder()
                    .putString(KEY_STATUS, STATUS_FAILED)
                    .putString("error", e.message ?: "Unknown error")
                    .build()
            )
        }
    }

    private suspend fun doSyncWork(): Result {
        safeSetForeground("Starting sync…")

        val db = SyncDatabase.getInstance(applicationContext)
        val syncedDao = db.syncedFileDao()
        val logDao = db.syncLogDao()
        val conflictDao = db.syncConflictDao()
        val settingsRepo = SyncSettingsRepository(applicationContext)
        val currentSettings = settingsRepo.currentSettings()
        val parallelWorkers = currentSettings.parallelUploads.coerceIn(
            SyncSettings.MIN_PARALLEL_UPLOADS,
            SyncSettings.MAX_PARALLEL_UPLOADS
        )

        val allPairs = db.syncPairDao().getAll()
        val targetPairId = inputData.getLong(KEY_TARGET_PAIR_ID, -1L)
        val pairs = if (targetPairId > 0L) {
            allPairs.filter { it.id == targetPairId }
        } else {
            allPairs
        }

        if (pairs.isEmpty()) {
            val message = if (targetPairId > 0L) {
                "Selected sync folder no longer exists"
            } else {
                "No sync folders configured"
            }
            reportProgress(STATUS_FAILED, message, "", 0, 0)
            return Result.failure(
                Data.Builder()
                    .putString(KEY_STATUS, STATUS_FAILED)
                    .putString("error", message)
                    .build()
            )
        }

        val excludedDirs = settingsRepo.effectiveExcludedDirs(currentSettings)
        val excludedExts = settingsRepo.effectiveExcludedExtensions(currentSettings)
        val scanner = FileScanner(
            excludedDirNames = excludedDirs,
            excludedExtensions = excludedExts
        )
        val uploadManager = DriveUploadManager(applicationContext) {
            AuthManager.getFreshAccessToken(applicationContext)
        }

        val pairResolvers = mutableMapOf<Long, DriveFolderResolver>()
        for (pair in pairs) {
            pairResolvers[pair.id] = DriveFolderResolver(applicationContext, pair.driveFolderId)
        }

        val retryFailedOnly = inputData.getBoolean(KEY_RETRY_FAILED_ONLY, false)
        val forceSync = inputData.getBoolean(KEY_FORCE_SYNC, false)
        val tasks = mutableListOf<TransferTask>()
        var totalItemsConsidered = 0

        if (retryFailedOnly) {
            reportProgress(STATUS_SCANNING, "Loading failed files to retry…", "", 0, 0)
            val failedLogs = logDao.getFailedFiles()

            if (failedLogs.isEmpty()) {
                reportProgress(STATUS_COMPLETE, "No failed files to retry", "", 0, 0)
                return Result.success(buildOutputData(0))
            }

            // Cache remote listings lazily only if a failed item needs Drive lookup
            val remoteCacheByPair = mutableMapOf<Long, Map<String, RemoteDriveFile>>()

            for (log in failedLogs) {
                val file = File(log.filePath)
                val matchingPair = pairs.find { file.path.startsWith(it.localPath) } ?: pairs.first()
                val localRoot = File(matchingPair.localPath)
                val relativePath = runCatching {
                    file.toRelativeString(localRoot).replace('\\', '/')
                }.getOrDefault(file.name)
                val mode = matchingPair.resolvedSyncMode()

                if (file.exists() && file.canRead() && mode.uploadsToDrive) {
                    val decision = if (mode == SyncMode.MOVE_TO_DRIVE) {
                        SyncActionDecision.UPLOAD_AND_DELETE_LOCAL
                    } else {
                        SyncActionDecision.UPLOAD_NEW
                    }
                    tasks.add(
                        TransferTask(
                            decision = decision,
                            pair = matchingPair,
                            relativePath = relativePath,
                            localFile = file,
                            remoteFile = null
                        )
                    )
                } else if (mode.downloadsFromDrive) {
                    val remoteMap = remoteCacheByPair.getOrPut(matchingPair.id) {
                        pairResolvers[matchingPair.id]!!.listAllFilesRecursively(
                            excludedDirNames = excludedDirs,
                            excludedExtensions = excludedExts
                        ).associateBy { it.relativePath.replace('\\', '/') }
                    }
                    val remote = remoteMap[relativePath]
                    if (remote != null) {
                        val decision = if (mode == SyncMode.MOVE_TO_LOCAL) {
                            SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE
                        } else {
                            SyncActionDecision.DOWNLOAD_NEW
                        }
                        tasks.add(
                            TransferTask(
                                decision = decision,
                                pair = matchingPair,
                                relativePath = relativePath,
                                localFile = file,
                                remoteFile = remote
                            )
                        )
                    }
                }
            }

            totalItemsConsidered = tasks.size
            if (totalItemsConsidered == 0) {
                reportProgress(STATUS_COMPLETE, "Failed files no longer available to retry", "", 0, 0)
                return Result.success(buildOutputData(0))
            }
        } else {
            // ═══════ Phase 1 & 2: Scan local + Drive and compute sync plan per pair ═══════
            reportProgress(STATUS_SCANNING, "Scanning folders and comparing with Drive…", "", 0, 0)
            safeSetForeground("Scanning folders and Google Drive…")

            val now = System.currentTimeMillis()
            for ((index, pair) in pairs.withIndex()) {
                if (isStopped) break
                val mode = pair.resolvedSyncMode()
                val localRoot = File(pair.localPath)
                if (!localRoot.exists() && mode.downloadsFromDrive) {
                    localRoot.mkdirs()
                }

                reportProgress(
                    STATUS_SCANNING,
                    "Comparing ${pair.localDisplayName} (${mode.shortLabel})…",
                    pair.localDisplayName,
                    atomicSkipped.get(),
                    totalItemsConsidered
                )

                val localMap = if (localRoot.exists()) {
                    scanner.scan(localRoot).associateBy { it.relativePath.replace('\\', '/') }
                } else {
                    emptyMap()
                }

                val resolver = pairResolvers[pair.id]!!
                val remoteList = resolver.listAllFilesRecursively(
                    excludedDirNames = excludedDirs,
                    excludedExtensions = excludedExts
                )
                // If Drive has duplicate names in the same folder, pick the most recently modified copy
                val remoteMap = mutableMapOf<String, RemoteDriveFile>()
                for (remote in remoteList) {
                    val key = remote.relativePath.replace('\\', '/')
                    val existing = remoteMap[key]
                    if (existing == null || remote.modifiedTimeMs > existing.modifiedTimeMs) {
                        remoteMap[key] = remote
                    }
                }

                val allRelPaths = (localMap.keys + remoteMap.keys).sorted()
                totalItemsConsidered += allRelPaths.size

                val verifiedInPair = mutableListOf<SyncedFile>()

                for (relPath in allRelPaths) {
                    val localScanned = localMap[relPath]
                    val remoteFile = remoteMap[relPath]

                    val localSnap = localScanned?.let {
                        LocalFileSnapshot(
                            size = it.file.length(),
                            lastModifiedMs = it.file.lastModified()
                        )
                    }
                    val remoteSnap = remoteFile?.let {
                        RemoteFileSnapshot(
                            driveFileId = it.id,
                            size = it.size,
                            modifiedTimeMs = it.modifiedTimeMs
                        )
                    }

                    val isTwoWayConflict = mode == SyncMode.TWO_WAY &&
                        !forceSync &&
                        SyncConflictEvaluator.isTwoWayConflict(localSnap, remoteSnap)

                    if (isTwoWayConflict && localScanned != null && remoteFile != null && localSnap != null && remoteSnap != null) {
                        val defaultChoice = SyncConflictEvaluator.recommendedDefaultChoice(localSnap, remoteSnap)
                        val existingConflict = conflictDao.findPendingByLocalPath(localScanned.file.path)
                        if (existingConflict != null) {
                            conflictDao.updatePendingSnapshot(
                                id = existingConflict.id,
                                localSize = localSnap.size,
                                localModifiedMs = localSnap.lastModifiedMs,
                                remoteSize = remoteSnap.size,
                                remoteModifiedMs = remoteSnap.modifiedTimeMs,
                                driveFileId = remoteFile.id,
                                defaultChoice = defaultChoice.name,
                                detectedAt = now
                            )
                        } else {
                            conflictDao.insert(
                                SyncConflict(
                                    pairId = pair.id,
                                    pairName = pair.localDisplayName,
                                    fileName = localScanned.file.name,
                                    relativePath = relPath,
                                    localPath = localScanned.file.path,
                                    driveFileId = remoteFile.id,
                                    driveFolderId = remoteFile.parentFolderId,
                                    localSize = localSnap.size,
                                    localModifiedMs = localSnap.lastModifiedMs,
                                    remoteSize = remoteSnap.size,
                                    remoteModifiedMs = remoteSnap.modifiedTimeMs,
                                    defaultChoice = defaultChoice.name,
                                    detectedAt = now
                                )
                            )
                        }

                        if (currentSettings.pauseOnTwoWayConflict) {
                            atomicConflicts.incrementAndGet()
                            val defaultLabel = if (defaultChoice == ConflictResolutionChoice.KEEP_LOCAL) {
                                "Default (Newest): Keep Device copy"
                            } else {
                                "Default (Newest): Keep Drive copy"
                            }
                            logDao.insert(
                                SyncLog(
                                    fileName = localScanned.file.name,
                                    filePath = localScanned.file.path,
                                    action = "conflict",
                                    fileSize = localSnap.size.coerceAtLeast(remoteSnap.size),
                                    errorMessage = "Two-Way conflict detected • $defaultLabel",
                                    syncPairName = pair.localDisplayName
                                )
                            )
                            continue
                        }
                    }

                    val decision = SyncConflictResolver.decide(
                        mode = mode,
                        local = localSnap,
                        remote = remoteSnap,
                        forceSync = forceSync
                    )

                    if (decision == SyncActionDecision.SKIP) {
                        atomicSkipped.incrementAndGet()
                        if (localScanned != null && remoteFile != null) {
                            verifiedInPair.add(
                                SyncedFile(
                                    localPath = localScanned.file.path,
                                    driveFileId = remoteFile.id,
                                    driveFolderId = remoteFile.parentFolderId,
                                    size = localScanned.file.length(),
                                    lastModified = localScanned.file.lastModified(),
                                    syncedAt = now
                                )
                            )
                        }
                    } else {
                        val localFile = localScanned?.file ?: File(localRoot, relPath)
                        tasks.add(
                            TransferTask(
                                decision = decision,
                                pair = pair,
                                relativePath = relPath,
                                localFile = localFile,
                                remoteFile = remoteFile
                            )
                        )
                    }
                }

                if (verifiedInPair.isNotEmpty()) {
                    syncedDao.upsertAll(verifiedInPair)
                }

                val skippedSoFar = atomicSkipped.get()
                reportProgress(
                    STATUS_SCANNING,
                    "Checked ${index + 1}/${pairs.size} pairs ($skippedSoFar up to date, ${tasks.size} queued)",
                    pair.localDisplayName,
                    skippedSoFar,
                    totalItemsConsidered
                )
            }

            if (totalItemsConsidered == 0) {
                reportProgress(STATUS_COMPLETE, "No files to sync", "", 0, 0)
                return Result.success(buildOutputData(0))
            }

            if (tasks.isEmpty()) {
                val totalSkipped = atomicSkipped.get()
                val conflictCount = atomicConflicts.get()
                val pendingConflicts = conflictDao.getPending()
                ConflictNotificationHelper.postConflictNotification(applicationContext, pendingConflicts)
                val completeMsg = if (conflictCount > 0) {
                    "$conflictCount Two-Way conflict(s) detected — review or override"
                } else {
                    "All $totalItemsConsidered files up to date"
                }
                reportProgress(
                    STATUS_COMPLETE,
                    completeMsg,
                    "",
                    totalItemsConsidered,
                    totalItemsConsidered
                )
                safeSetForeground(completeMsg)
                if (conflictCount == 0) {
                    notifySyncComplete("SyncDrive", "All $totalItemsConsidered files are up to date ($totalSkipped skipped)")
                }
                return Result.success(buildOutputData(totalItemsConsidered))
            }
        }

        // ═══════ Phase 3: Parallel multi-mode transfer execution ═══════
        val toTransferCount = tasks.size
        val alreadySkipped = atomicSkipped.get()
        reportProgress(
            STATUS_SYNCING,
            "Syncing $toTransferCount files ($parallelWorkers workers)…",
            "",
            alreadySkipped,
            totalItemsConsidered
        )
        safeSetForeground("Syncing $toTransferCount files ($parallelWorkers parallel)…")

        val taskChannel = Channel<TransferTask>(Channel.UNLIMITED)
        for (task in tasks) {
            taskChannel.send(task)
        }
        taskChannel.close()

        val lastProgressBroadcast = AtomicInteger(0)

        suspend fun broadcastProgress(force: Boolean = false) {
            val transferred = atomicUploaded.get() + atomicDownloaded.get() + atomicMoved.get()
            val skipped = atomicSkipped.get()
            val failed = atomicFailed.get()
            val done = skipped + transferred + failed

            val currentCounter = transferred + failed
            if (!force && currentCounter == lastProgressBroadcast.get() && activeSlots.isEmpty()) {
                return
            }
            lastProgressBroadcast.set(currentCounter)

            reportProgressWithSlots(
                status = STATUS_SYNCING,
                currentFile = "Synced $transferred of $toTransferCount files (${activeSlots.size} active)",
                currentPair = "",
                done = done,
                total = totalItemsConsidered
            )
        }

        coroutineScope {
            val workers = List(parallelWorkers) { slotIndex ->
                launch(Dispatchers.IO) {
                    for (task in taskChannel) {
                        if (isStopped) break

                        val expectedBytes = when (task.decision) {
                            SyncActionDecision.DOWNLOAD_NEW,
                            SyncActionDecision.DOWNLOAD_UPDATE,
                            SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE,
                            SyncActionDecision.TRASH_REMOTE_ALREADY_ON_LOCAL ->
                                task.remoteFile?.size ?: 0L
                            else -> task.localFile.length()
                        }

                        val transferLabel = when (task.decision) {
                            SyncActionDecision.DOWNLOAD_NEW,
                            SyncActionDecision.DOWNLOAD_UPDATE -> "↓ ${task.localFile.name}"
                            SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE,
                            SyncActionDecision.TRASH_REMOTE_ALREADY_ON_LOCAL -> "⇄↓ ${task.localFile.name}"
                            SyncActionDecision.UPLOAD_AND_DELETE_LOCAL,
                            SyncActionDecision.DELETE_LOCAL_ALREADY_ON_DRIVE -> "⇄↑ ${task.localFile.name}"
                            else -> "↑ ${task.localFile.name}"
                        }

                        val transfer = ActiveTransfer(
                            fileName = transferLabel,
                            bytesTransferred = 0L,
                            totalBytes = expectedBytes
                        )
                        activeSlots[slotIndex] = transfer
                        broadcastProgress(force = true)

                        try {
                            val resolver = pairResolvers[task.pair.id]!!
                            var lastChunkTime = 0L
                            val progressCallback: (Long, Long) -> Unit = { bytesDone, _ ->
                                transfer.bytesTransferred = bytesDone
                                val now = System.currentTimeMillis()
                                if (now - lastChunkTime > 250) {
                                    lastChunkTime = now
                                    runBlocking { broadcastProgress(force = true) }
                                }
                            }

                            executeTask(
                                task = task,
                                resolver = resolver,
                                uploadManager = uploadManager,
                                syncedDao = syncedDao,
                                logDao = logDao,
                                progressCallback = progressCallback
                            )
                        } catch (e: Exception) {
                            atomicFailed.incrementAndGet()
                            android.util.Log.e("SyncWorker", "Transfer failed (${task.decision}) for ${task.localFile.path}", e)
                            logDao.insert(
                                SyncLog(
                                    fileName = task.localFile.name,
                                    filePath = task.localFile.path,
                                    action = "failed",
                                    fileSize = expectedBytes,
                                    errorMessage = e.message ?: "Transfer failed",
                                    syncPairName = task.pair.localDisplayName
                                )
                            )
                        } finally {
                            activeSlots.remove(slotIndex)
                            broadcastProgress(force = true)
                        }
                    }
                }
            }
            workers.joinAll()
        }

        // ═══════ Done ═══════
        val finalUploaded = atomicUploaded.get()
        val finalDownloaded = atomicDownloaded.get()
        val finalMoved = atomicMoved.get()
        val finalSkipped = atomicSkipped.get()
        val finalFailed = atomicFailed.get()
        val finalConflicts = atomicConflicts.get()

        ConflictNotificationHelper.postConflictNotification(applicationContext, conflictDao.getPending())

        reportProgress(
            STATUS_COMPLETE,
            "Sync complete",
            "",
            totalItemsConsidered,
            totalItemsConsidered
        )

        val summaryParts = buildList {
            if (finalUploaded > 0) add("$finalUploaded uploaded")
            if (finalDownloaded > 0) add("$finalDownloaded downloaded")
            if (finalMoved > 0) add("$finalMoved moved")
            if (finalConflicts > 0) add("$finalConflicts conflicts")
            add("$finalSkipped skipped")
            if (finalFailed > 0) add("$finalFailed failed")
        }.joinToString(", ")

        safeSetForeground("Done: $summaryParts")
        notifySyncComplete("SyncDrive", "Sync complete: $summaryParts")

        // Clean logs older than 14 days
        logDao.deleteOlderThan(System.currentTimeMillis() - 14L * 24 * 60 * 60 * 1000L)

        return Result.success(buildOutputData(totalItemsConsidered))
    }

    private fun executeTask(
        task: TransferTask,
        resolver: DriveFolderResolver,
        uploadManager: DriveUploadManager,
        syncedDao: SyncedFileDao,
        logDao: SyncLogDao,
        progressCallback: (Long, Long) -> Unit
    ) {
        val file = task.localFile
        val now = System.currentTimeMillis()

        when (task.decision) {
            SyncActionDecision.UPLOAD_NEW -> {
                val folderId = resolver.resolveFolderFor(task.relativePath)
                val fileSize = file.length()
                val fileId = uploadManager.uploadFile(file, folderId, progressCallback)
                syncedDao.upsert(
                    SyncedFile(
                        localPath = file.path,
                        driveFileId = fileId,
                        driveFolderId = folderId,
                        size = fileSize,
                        lastModified = file.lastModified(),
                        syncedAt = now
                    )
                )
                resolver.addToCache(folderId, file.name, fileSize, fileId)
                atomicUploaded.incrementAndGet()
                logDao.removeFailed(file.path)
                logDao.insert(
                    SyncLog(
                        fileName = file.name,
                        filePath = file.path,
                        action = "uploaded",
                        fileSize = fileSize,
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.UPLOAD_UPDATE -> {
                val existingId = task.remoteFile?.id
                val folderId = task.remoteFile?.parentFolderId ?: resolver.resolveFolderFor(task.relativePath)
                val fileSize = file.length()
                val fileId = if (existingId != null) {
                    uploadManager.updateFile(existingId, file, progressCallback)
                } else {
                    uploadManager.uploadFile(file, folderId, progressCallback)
                }
                syncedDao.upsert(
                    SyncedFile(
                        localPath = file.path,
                        driveFileId = fileId,
                        driveFolderId = folderId,
                        size = fileSize,
                        lastModified = file.lastModified(),
                        syncedAt = now
                    )
                )
                resolver.addToCache(folderId, file.name, fileSize, fileId)
                atomicUploaded.incrementAndGet()
                logDao.removeFailed(file.path)
                logDao.insert(
                    SyncLog(
                        fileName = file.name,
                        filePath = file.path,
                        action = "uploaded",
                        fileSize = fileSize,
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.UPLOAD_AND_DELETE_LOCAL -> {
                val existingId = task.remoteFile?.id
                val folderId = task.remoteFile?.parentFolderId ?: resolver.resolveFolderFor(task.relativePath)
                val fileSize = file.length()
                val fileId = if (existingId != null) {
                    uploadManager.updateFile(existingId, file, progressCallback)
                } else {
                    uploadManager.uploadFile(file, folderId, progressCallback)
                }
                if (fileId.isBlank()) {
                    throw IOException("Drive did not return a verified file ID before deleting local copy")
                }
                resolver.addToCache(folderId, file.name, fileSize, fileId)
                if (file.exists() && !file.delete()) {
                    throw IOException("Uploaded to Drive, but failed to delete local file: ${file.name}")
                }
                syncedDao.delete(file.path)
                atomicMoved.incrementAndGet()
                logDao.removeFailed(file.path)
                logDao.insert(
                    SyncLog(
                        fileName = file.name,
                        filePath = file.path,
                        action = "moved_to_drive",
                        fileSize = fileSize,
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.DELETE_LOCAL_ALREADY_ON_DRIVE -> {
                val remote = task.remoteFile
                    ?: throw IOException("Cannot remove local file without verified Drive copy")
                val fileSize = file.length()
                if (file.exists() && !file.delete()) {
                    throw IOException("Failed to delete local copy already backed up on Drive: ${file.name}")
                }
                syncedDao.delete(file.path)
                atomicMoved.incrementAndGet()
                logDao.removeFailed(file.path)
                logDao.insert(
                    SyncLog(
                        fileName = file.name,
                        filePath = file.path,
                        action = "moved_to_drive",
                        fileSize = if (fileSize > 0L) fileSize else remote.size,
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.DOWNLOAD_NEW,
            SyncActionDecision.DOWNLOAD_UPDATE -> {
                val remote = task.remoteFile
                    ?: throw IOException("Missing Drive metadata for download: ${file.name}")
                val downloaded = uploadManager.downloadFile(
                    driveFileId = remote.id,
                    destinationFile = file,
                    expectedSize = remote.size,
                    remoteModifiedTimeMs = remote.modifiedTimeMs,
                    progressListener = progressCallback
                )
                syncedDao.upsert(
                    SyncedFile(
                        localPath = downloaded.path,
                        driveFileId = remote.id,
                        driveFolderId = remote.parentFolderId,
                        size = downloaded.length(),
                        lastModified = downloaded.lastModified(),
                        syncedAt = now
                    )
                )
                atomicDownloaded.incrementAndGet()
                logDao.removeFailed(downloaded.path)
                logDao.insert(
                    SyncLog(
                        fileName = downloaded.name,
                        filePath = downloaded.path,
                        action = "downloaded",
                        fileSize = downloaded.length(),
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE -> {
                val remote = task.remoteFile
                    ?: throw IOException("Missing Drive metadata for move to device: ${file.name}")
                val downloaded = uploadManager.downloadFile(
                    driveFileId = remote.id,
                    destinationFile = file,
                    expectedSize = remote.size,
                    remoteModifiedTimeMs = remote.modifiedTimeMs,
                    progressListener = progressCallback
                )
                if (!downloaded.exists() || (remote.size > 0L && downloaded.length() != remote.size)) {
                    throw IOException("Downloaded file verification failed before trashing Drive copy")
                }
                uploadManager.trashFile(remote.id)
                syncedDao.delete(downloaded.path)
                atomicMoved.incrementAndGet()
                logDao.removeFailed(downloaded.path)
                logDao.insert(
                    SyncLog(
                        fileName = downloaded.name,
                        filePath = downloaded.path,
                        action = "moved_to_local",
                        fileSize = downloaded.length(),
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.TRASH_REMOTE_ALREADY_ON_LOCAL -> {
                val remote = task.remoteFile
                    ?: throw IOException("Missing Drive metadata to trash remote duplicate: ${file.name}")
                uploadManager.trashFile(remote.id)
                syncedDao.delete(file.path)
                atomicMoved.incrementAndGet()
                logDao.removeFailed(file.path)
                logDao.insert(
                    SyncLog(
                        fileName = file.name,
                        filePath = file.path,
                        action = "moved_to_local",
                        fileSize = remote.size,
                        syncPairName = task.pair.localDisplayName
                    )
                )
            }

            SyncActionDecision.SKIP -> Unit
        }
    }

    private fun buildOutputData(totalFiles: Int) = Data.Builder()
        .putString(KEY_STATUS, STATUS_COMPLETE)
        .putInt(KEY_FILES_UPLOADED, atomicUploaded.get())
        .putInt(KEY_FILES_DOWNLOADED, atomicDownloaded.get())
        .putInt(KEY_FILES_MOVED, atomicMoved.get())
        .putInt(KEY_FILES_SKIPPED, atomicSkipped.get())
        .putInt(KEY_FILES_FAILED, atomicFailed.get())
        .putInt(KEY_FILES_TOTAL, totalFiles)
        .build()

    private suspend fun reportProgress(
        status: String,
        currentFile: String,
        currentPair: String,
        done: Int,
        total: Int
    ) {
        runCatching {
            setProgress(
                Data.Builder()
                    .putString(KEY_STATUS, status)
                    .putString(KEY_CURRENT_FILE, currentFile)
                    .putString(KEY_CURRENT_PAIR, currentPair)
                    .putInt(KEY_FILES_DONE, done)
                    .putInt(KEY_FILES_TOTAL, total)
                    .putInt(KEY_FILES_UPLOADED, atomicUploaded.get())
                    .putInt(KEY_FILES_DOWNLOADED, atomicDownloaded.get())
                    .putInt(KEY_FILES_MOVED, atomicMoved.get())
                    .putInt(KEY_FILES_SKIPPED, atomicSkipped.get())
                    .putInt(KEY_FILES_FAILED, atomicFailed.get())
                    .putInt(KEY_ACTIVE_COUNT, 0)
                    .build()
            )
        }
    }

    private suspend fun reportProgressWithSlots(
        status: String,
        currentFile: String,
        currentPair: String,
        done: Int,
        total: Int
    ) {
        runCatching {
            val builder = Data.Builder()
                .putString(KEY_STATUS, status)
                .putString(KEY_CURRENT_FILE, currentFile)
                .putString(KEY_CURRENT_PAIR, currentPair)
                .putInt(KEY_FILES_DONE, done)
                .putInt(KEY_FILES_TOTAL, total)
                .putInt(KEY_FILES_UPLOADED, atomicUploaded.get())
                .putInt(KEY_FILES_DOWNLOADED, atomicDownloaded.get())
                .putInt(KEY_FILES_MOVED, atomicMoved.get())
                .putInt(KEY_FILES_SKIPPED, atomicSkipped.get())
                .putInt(KEY_FILES_FAILED, atomicFailed.get())
                .putInt(KEY_ACTIVE_COUNT, activeSlots.size)

            for (i in SLOT_KEYS.indices) {
                val slot = activeSlots[i]
                val key = SLOT_KEYS[i]
                if (slot != null) {
                    builder.putString(
                        key,
                        TransferSlotParser.encodeSlot(slot.fileName, slot.bytesTransferred, slot.totalBytes)
                    )
                } else {
                    builder.putString(key, "")
                }
            }

            setProgress(builder.build())
        }
    }

    private fun createForegroundInfo(message: String): ForegroundInfo {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID, "SyncDrive Sync", NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("SyncDrive")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun safeSetForeground(message: String) {
        runCatching {
            setForeground(createForegroundInfo(message))
        }.onFailure { e ->
            android.util.Log.d("SyncWorker", "safeSetForeground skipped (background restrictions): ${e.message}")
        }
    }

    private fun notifySyncComplete(title: String, message: String) {
        runCatching {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID, "SyncDrive Sync", NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(channel)
            }
            val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(message)
                .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID + 1, notification)
        }
    }
}
