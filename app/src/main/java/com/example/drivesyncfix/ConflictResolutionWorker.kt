package com.example.drivesyncfix

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.drivesyncfix.domain.ConflictResolutionChoice
import com.example.drivesyncfix.domain.SyncConflictEvaluator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Executes manual conflict overrides or applies the newest-wins default resolution
 * for pending Two-Way Sync conflicts.
 */
class ConflictResolutionWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val db = SyncDatabase.getInstance(applicationContext)
        val conflictDao = db.syncConflictDao()
        val syncedDao = db.syncedFileDao()
        val logDao = db.syncLogDao()

        val resolveAllDefault = inputData.getBoolean(KEY_RESOLVE_ALL_DEFAULT, false)
        val conflictId = inputData.getLong(KEY_CONFLICT_ID, -1L)
        val requestedChoice = ConflictResolutionChoice.fromStorageValue(
            inputData.getString(KEY_CHOICE)
        )

        val targets = if (resolveAllDefault) {
            conflictDao.getPending()
        } else if (conflictId > 0L) {
            listOfNotNull(conflictDao.findById(conflictId))
        } else {
            emptyList()
        }

        if (targets.isEmpty()) {
            ConflictNotificationHelper.postConflictNotification(applicationContext, conflictDao.getPending())
            return@withContext Result.success()
        }

        val uploadManager = DriveUploadManager(applicationContext) {
            AuthManager.getFreshAccessToken(applicationContext)
        }

        var resolvedCount = 0
        var failedCount = 0
        var lastError: String? = null

        for (conflict in targets) {
            val effectiveChoice = if (requestedChoice == ConflictResolutionChoice.KEEP_NEWER_DEFAULT) {
                conflict.defaultResolutionChoice()
            } else {
                requestedChoice
            }

            try {
                applyResolution(
                    conflict = conflict,
                    choice = effectiveChoice,
                    uploadManager = uploadManager,
                    syncedDao = syncedDao,
                    logDao = logDao
                )
                conflictDao.markResolved(conflict.id, effectiveChoice.name)
                resolvedCount++
            } catch (e: Exception) {
                failedCount++
                lastError = e.message ?: "Conflict resolution failed"
                logDao.insert(
                    SyncLog(
                        fileName = conflict.fileName,
                        filePath = conflict.localPath,
                        action = "failed",
                        fileSize = conflict.localSize.coerceAtLeast(conflict.remoteSize),
                        errorMessage = "Conflict override failed: $lastError",
                        syncPairName = conflict.pairName
                    )
                )
            }
        }

        val remaining = conflictDao.getPending()
        ConflictNotificationHelper.postConflictNotification(applicationContext, remaining)

        if (failedCount > 0 && resolvedCount == 0) {
            Result.failure(workDataOf("error" to (lastError ?: "Unable to resolve conflict")))
        } else {
            Result.success(
                workDataOf(
                    "resolved_count" to resolvedCount,
                    "failed_count" to failedCount
                )
            )
        }
    }

    private fun applyResolution(
        conflict: SyncConflict,
        choice: ConflictResolutionChoice,
        uploadManager: DriveUploadManager,
        syncedDao: SyncedFileDao,
        logDao: SyncLogDao
    ) {
        val localFile = File(conflict.localPath)
        val now = System.currentTimeMillis()

        when (choice) {
            ConflictResolutionChoice.KEEP_LOCAL,
            ConflictResolutionChoice.KEEP_NEWER_DEFAULT -> {
                if (!localFile.exists() || !localFile.canRead()) {
                    throw IOException("Local file no longer exists: ${conflict.fileName}")
                }
                val fileSize = localFile.length()
                val fileId = uploadManager.updateFile(conflict.driveFileId, localFile)
                syncedDao.upsert(
                    SyncedFile(
                        localPath = localFile.path,
                        driveFileId = fileId,
                        driveFolderId = conflict.driveFolderId,
                        size = fileSize,
                        lastModified = localFile.lastModified(),
                        syncedAt = now
                    )
                )
                logDao.removeFailed(localFile.path)
                logDao.insert(
                    SyncLog(
                        fileName = conflict.fileName,
                        filePath = localFile.path,
                        action = "uploaded",
                        fileSize = fileSize,
                        syncPairName = conflict.pairName
                    )
                )
            }

            ConflictResolutionChoice.KEEP_REMOTE -> {
                val downloaded = uploadManager.downloadFile(
                    driveFileId = conflict.driveFileId,
                    destinationFile = localFile,
                    expectedSize = conflict.remoteSize,
                    remoteModifiedTimeMs = conflict.remoteModifiedMs
                )
                syncedDao.upsert(
                    SyncedFile(
                        localPath = downloaded.path,
                        driveFileId = conflict.driveFileId,
                        driveFolderId = conflict.driveFolderId,
                        size = downloaded.length(),
                        lastModified = downloaded.lastModified(),
                        syncedAt = now
                    )
                )
                logDao.removeFailed(downloaded.path)
                logDao.insert(
                    SyncLog(
                        fileName = downloaded.name,
                        filePath = downloaded.path,
                        action = "downloaded",
                        fileSize = downloaded.length(),
                        syncPairName = conflict.pairName
                    )
                )
            }

            ConflictResolutionChoice.KEEP_BOTH -> {
                val parent = localFile.parentFile
                    ?: throw IOException("Missing parent folder for ${localFile.path}")
                val copyName = SyncConflictEvaluator.conflictCopyFileName(conflict.fileName)
                val conflictCopyFile = File(parent, copyName)

                val downloadedCopy = uploadManager.downloadFile(
                    driveFileId = conflict.driveFileId,
                    destinationFile = conflictCopyFile,
                    expectedSize = conflict.remoteSize,
                    remoteModifiedTimeMs = conflict.remoteModifiedMs
                )
                val uploadedCopyId = uploadManager.uploadFile(downloadedCopy, conflict.driveFolderId)
                syncedDao.upsert(
                    SyncedFile(
                        localPath = downloadedCopy.path,
                        driveFileId = uploadedCopyId,
                        driveFolderId = conflict.driveFolderId,
                        size = downloadedCopy.length(),
                        lastModified = downloadedCopy.lastModified(),
                        syncedAt = now
                    )
                )
                logDao.insert(
                    SyncLog(
                        fileName = downloadedCopy.name,
                        filePath = downloadedCopy.path,
                        action = "downloaded",
                        fileSize = downloadedCopy.length(),
                        syncPairName = conflict.pairName
                    )
                )

                if (localFile.exists() && localFile.canRead()) {
                    val fileId = uploadManager.updateFile(conflict.driveFileId, localFile)
                    syncedDao.upsert(
                        SyncedFile(
                            localPath = localFile.path,
                            driveFileId = fileId,
                            driveFolderId = conflict.driveFolderId,
                            size = localFile.length(),
                            lastModified = localFile.lastModified(),
                            syncedAt = now
                        )
                    )
                    logDao.insert(
                        SyncLog(
                            fileName = conflict.fileName,
                            filePath = localFile.path,
                            action = "uploaded",
                            fileSize = localFile.length(),
                            syncPairName = conflict.pairName
                        )
                    )
                }
            }
        }
    }

    companion object {
        const val WORK_NAME_CONFLICT_RESOLVE = "conflict_resolve"
        const val KEY_CONFLICT_ID = "conflict_id"
        const val KEY_CHOICE = "conflict_choice"
        const val KEY_RESOLVE_ALL_DEFAULT = "resolve_all_default"
    }
}
