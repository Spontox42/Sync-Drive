package com.example.drivesyncfix.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.drivesyncfix.AuthManager
import com.example.drivesyncfix.ConflictResolutionWorker
import com.example.drivesyncfix.DriveFolderItem
import com.example.drivesyncfix.DriveFolderResolver
import com.example.drivesyncfix.DriveUploadManager
import com.example.drivesyncfix.SyncConflict
import com.example.drivesyncfix.SyncDriveApp
import com.example.drivesyncfix.SyncLog
import com.example.drivesyncfix.SyncPair
import com.example.drivesyncfix.SyncWorker
import com.example.drivesyncfix.data.SyncSettings
import com.example.drivesyncfix.data.ThemeMode
import com.example.drivesyncfix.domain.ConflictResolutionChoice
import com.example.drivesyncfix.domain.DeviceStorageProvider
import com.example.drivesyncfix.domain.DriveQuotaState
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.domain.StorageUsageMetrics
import com.example.drivesyncfix.domain.SyncMode
import com.example.drivesyncfix.domain.TransferSlotParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SyncDriveApp
    private val syncRepository = app.syncRepository
    private val settingsRepository = app.settingsRepository
    private val workManager = WorkManager.getInstance(application)

    val settings: StateFlow<SyncSettings> = settingsRepository.settings

    val pairs: StateFlow<List<SyncPair>> = syncRepository.observePairs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLogs: StateFlow<List<SyncLog>> = syncRepository.observeRecentLogs(500)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val failedFileCount: StateFlow<Int> = syncRepository.observeFailedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingConflicts: StateFlow<List<SyncConflict>> = syncRepository.observePendingConflicts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logFilterCounts: StateFlow<SyncLogFilterCounts> = allLogs.map { logs ->
        SyncLogFilterCounts(
            all = logs.size,
            success = logs.count { SyncLogFilter.SUCCESS.matches(it.action) },
            errors = logs.count { SyncLogFilter.ERRORS.matches(it.action) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncLogFilterCounts())

    private val _logFilter = MutableStateFlow(SyncLogFilter.ALL)
    val logFilter: StateFlow<SyncLogFilter> = _logFilter.asStateFlow()

    private val _logSearchQuery = MutableStateFlow("")
    val logSearchQuery: StateFlow<String> = _logSearchQuery.asStateFlow()

    val filteredLogs: StateFlow<List<SyncLog>> = combine(
        allLogs,
        logFilter,
        logSearchQuery
    ) { logs, filter, query ->
        val trimmed = query.trim()
        logs.filter { log ->
            val matchesAction = filter.matches(log.action)
            val matchesQuery = trimmed.isEmpty() ||
                log.fileName.contains(trimmed, ignoreCase = true) ||
                log.filePath.contains(trimmed, ignoreCase = true) ||
                log.syncPairName.contains(trimmed, ignoreCase = true) ||
                log.action.contains(trimmed, ignoreCase = true) ||
                (log.errorMessage?.contains(trimmed, ignoreCase = true) == true)
            matchesAction && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _signedInEmail = MutableStateFlow<String?>(null)
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()

    private val _needsStoragePermission = MutableStateFlow(false)
    val needsStoragePermission: StateFlow<Boolean> = _needsStoragePermission.asStateFlow()

    private val _isBatteryUnrestricted = MutableStateFlow(false)
    val isBatteryUnrestricted: StateFlow<Boolean> = _isBatteryUnrestricted.asStateFlow()

    private val _deviceStorage = MutableStateFlow(StorageUsageMetrics(0L, 0L))
    val deviceStorage: StateFlow<StorageUsageMetrics> = _deviceStorage.asStateFlow()

    private val _driveQuotaState = MutableStateFlow<DriveQuotaState>(DriveQuotaState.SignedOut)
    val driveQuotaState: StateFlow<DriveQuotaState> = _driveQuotaState.asStateFlow()

    private val _driveBrowserState = MutableStateFlow(DriveBrowserUiState())
    val driveBrowserState: StateFlow<DriveBrowserUiState> = _driveBrowserState.asStateFlow()

    private val _syncState = MutableStateFlow(SyncWorkUiState())
    val syncState: StateFlow<SyncWorkUiState> = _syncState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var lastSucceededWorkId: String? = null

    init {
        refreshSystemState()
        refreshStorageTelemetry()
        observeWorkState()
    }

    fun refreshSystemState() {
        val previousEmail = _signedInEmail.value
        val account = AuthManager.getLastSignedInAccount(app)
        val newEmail = account?.email
        _signedInEmail.value = newEmail

        _needsStoragePermission.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            !Environment.isExternalStorageManager()
        } else {
            false
        }

        refreshBatteryOptimizationState()

        if (previousEmail != newEmail) {
            refreshStorageTelemetry()
        } else {
            _deviceStorage.value = DeviceStorageProvider.readDeviceStorage()
        }
    }

    fun refreshBatteryOptimizationState() {
        val powerManager = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        _isBatteryUnrestricted.value = powerManager?.isIgnoringBatteryOptimizations(app.packageName) ?: false
    }

    fun refreshStorageTelemetry() {
        _deviceStorage.value = DeviceStorageProvider.readDeviceStorage()

        if (_signedInEmail.value == null) {
            _driveQuotaState.value = DriveQuotaState.SignedOut
            return
        }

        viewModelScope.launch {
            if (_driveQuotaState.value !is DriveQuotaState.Loaded) {
                _driveQuotaState.value = DriveQuotaState.Loading
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = DriveUploadManager(app) {
                        AuthManager.getFreshAccessToken(app)
                    }
                    manager.fetchStorageQuota()
                }
            }
            _driveQuotaState.value = result.fold(
                onSuccess = { loaded -> loaded },
                onFailure = { err ->
                    DriveQuotaState.Error(
                        err.message?.take(64) ?: "Unable to fetch Drive quota"
                    )
                }
            )
        }
    }

    // ═══════ Interactive Google Drive Folder Browser ═══════

    fun openDriveBrowserRoot() {
        val rootItem = DriveFolderItem("root", "My Drive")
        loadDriveFolder(
            targetFolder = rootItem,
            breadcrumbs = listOf(rootItem)
        )
    }

    fun navigateIntoDriveFolder(folder: DriveFolderItem) {
        val currentCrumbs = _driveBrowserState.value.breadcrumbs
        val updatedCrumbs = if (currentCrumbs.lastOrNull()?.id == folder.id) {
            currentCrumbs
        } else {
            currentCrumbs + folder
        }
        loadDriveFolder(targetFolder = folder, breadcrumbs = updatedCrumbs)
    }

    fun navigateDriveBreadcrumb(index: Int) {
        val crumbs = _driveBrowserState.value.breadcrumbs
        if (index !in crumbs.indices) return
        val updated = crumbs.take(index + 1)
        loadDriveFolder(targetFolder = updated.last(), breadcrumbs = updated)
    }

    fun navigateDriveUp() {
        val crumbs = _driveBrowserState.value.breadcrumbs
        if (crumbs.size <= 1) return
        val updated = crumbs.dropLast(1)
        loadDriveFolder(targetFolder = updated.last(), breadcrumbs = updated)
    }

    fun retryDriveFolderLoad() {
        val state = _driveBrowserState.value
        loadDriveFolder(state.currentFolder, state.breadcrumbs)
    }

    fun createDriveFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            emitMessage("Enter a folder name")
            return
        }
        if (_signedInEmail.value == null) {
            emitMessage("Please sign in with Google first")
            return
        }

        val current = _driveBrowserState.value
        viewModelScope.launch {
            _driveBrowserState.value = current.copy(isCreatingFolder = true, errorMessage = null)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = DriveFolderResolver(app, "root")
                    val created = resolver.createChildFolder(current.currentFolder.id, trimmed)
                    val refreshed = resolver.listChildFolders(current.currentFolder.id)
                    created to refreshed
                }
            }
            result.fold(
                onSuccess = { (created, refreshed) ->
                    _driveBrowserState.value = _driveBrowserState.value.copy(
                        currentFolder = created,
                        breadcrumbs = current.breadcrumbs + created,
                        subfolders = emptyList(),
                        isCreatingFolder = false,
                        isLoading = true,
                        errorMessage = null
                    )
                    // Load subfolders of the newly created/opened folder cleanly
                    loadDriveFolder(
                        targetFolder = created,
                        breadcrumbs = current.breadcrumbs + created
                    )
                    emitMessage("Created Drive folder \"${created.name}\"")
                },
                onFailure = { err ->
                    _driveBrowserState.value = _driveBrowserState.value.copy(
                        isCreatingFolder = false,
                        errorMessage = err.message ?: "Unable to create Drive folder"
                    )
                }
            )
        }
    }

    private fun loadDriveFolder(
        targetFolder: DriveFolderItem,
        breadcrumbs: List<DriveFolderItem>
    ) {
        if (_signedInEmail.value == null) {
            _driveBrowserState.value = DriveBrowserUiState(
                currentFolder = targetFolder,
                breadcrumbs = breadcrumbs,
                subfolders = emptyList(),
                isLoading = false,
                errorMessage = null
            )
            return
        }

        viewModelScope.launch {
            _driveBrowserState.value = _driveBrowserState.value.copy(
                currentFolder = targetFolder,
                breadcrumbs = breadcrumbs,
                isLoading = true,
                errorMessage = null
            )
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    DriveFolderResolver(app, "root").listChildFolders(targetFolder.id)
                }
            }
            result.fold(
                onSuccess = { folders ->
                    _driveBrowserState.value = _driveBrowserState.value.copy(
                        currentFolder = targetFolder,
                        breadcrumbs = breadcrumbs,
                        subfolders = folders,
                        isLoading = false,
                        errorMessage = null
                    )
                },
                onFailure = { err ->
                    _driveBrowserState.value = _driveBrowserState.value.copy(
                        currentFolder = targetFolder,
                        breadcrumbs = breadcrumbs,
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to load Google Drive folders"
                    )
                }
            )
        }
    }

    // ═══════ WorkManager Observation ═══════

    private fun observeWorkState() {
        viewModelScope.launch {
            combine(
                workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.WORK_NAME_MANUAL_SYNC),
                workManager.getWorkInfosForUniqueWorkFlow(SyncWorker.WORK_NAME_PERIODIC_SYNC)
            ) { manualInfos, periodicInfos ->
                val activePeriodic = periodicInfos.firstOrNull { it.state == WorkInfo.State.RUNNING }
                activePeriodic ?: manualInfos.firstOrNull()
            }.collect { workInfo ->
                if (workInfo != null) {
                    _syncState.value = mapWorkInfoToUiState(workInfo)
                    if (workInfo.state == WorkInfo.State.SUCCEEDED) {
                        val workId = workInfo.id.toString()
                        if (lastSucceededWorkId != workId) {
                            lastSucceededWorkId = workId
                            refreshStorageTelemetry()
                        }
                    }
                }
            }
        }
    }

    private fun mapWorkInfoToUiState(workInfo: WorkInfo): SyncWorkUiState {
        return when (workInfo.state) {
            WorkInfo.State.ENQUEUED -> SyncWorkUiState(
                phase = SyncPhase.STARTING,
                statusLabel = "Queued for Sync…",
                progressSubtitle = "Waiting for network availability"
            )
            WorkInfo.State.RUNNING -> {
                val p = workInfo.progress
                val status = p.getString(SyncWorker.KEY_STATUS)
                val currentFile = p.getString(SyncWorker.KEY_CURRENT_FILE) ?: ""
                val done = p.getInt(SyncWorker.KEY_FILES_DONE, 0)
                val total = p.getInt(SyncWorker.KEY_FILES_TOTAL, 0)
                val uploaded = p.getInt(SyncWorker.KEY_FILES_UPLOADED, 0)
                val downloaded = p.getInt(SyncWorker.KEY_FILES_DOWNLOADED, 0)
                val moved = p.getInt(SyncWorker.KEY_FILES_MOVED, 0)
                val skipped = p.getInt(SyncWorker.KEY_FILES_SKIPPED, 0)
                val failed = p.getInt(SyncWorker.KEY_FILES_FAILED, 0)

                if (status == null) {
                    return SyncWorkUiState(
                        phase = SyncPhase.STARTING,
                        statusLabel = "Starting sync…"
                    )
                }

                when (status) {
                    SyncWorker.STATUS_SCANNING -> SyncWorkUiState(
                        phase = SyncPhase.SCANNING,
                        statusLabel = "Comparing with Drive…",
                        progressSubtitle = if (total > 0) "$done of $total files verified" else "",
                        currentFile = currentFile,
                        done = done,
                        total = total,
                        uploaded = uploaded,
                        downloaded = downloaded,
                        moved = moved,
                        skipped = skipped,
                        failed = failed
                    )
                    else -> {
                        val slots = SyncWorker.SLOT_KEYS.mapIndexedNotNull { idx, key ->
                            TransferSlotParser.parseSlot(idx, p.getString(key))
                        }
                        val percent = if (total > 0) ((done * 100) / total).coerceIn(0, 100) else 0
                        SyncWorkUiState(
                            phase = SyncPhase.SYNCING,
                            statusLabel = "Syncing…",
                            progressSubtitle = if (total > 0) "$done of $total files ($percent%)" else "",
                            currentFile = currentFile,
                            done = done,
                            total = total,
                            uploaded = uploaded,
                            downloaded = downloaded,
                            moved = moved,
                            skipped = skipped,
                            failed = failed,
                            activeSlots = slots
                        )
                    }
                }
            }
            WorkInfo.State.SUCCEEDED -> {
                val out = workInfo.outputData
                val uploaded = out.getInt(SyncWorker.KEY_FILES_UPLOADED, 0)
                val downloaded = out.getInt(SyncWorker.KEY_FILES_DOWNLOADED, 0)
                val moved = out.getInt(SyncWorker.KEY_FILES_MOVED, 0)
                val skipped = out.getInt(SyncWorker.KEY_FILES_SKIPPED, 0)
                val failed = out.getInt(SyncWorker.KEY_FILES_FAILED, 0)
                val total = out.getInt(SyncWorker.KEY_FILES_TOTAL, 0)
                SyncWorkUiState(
                    phase = SyncPhase.SUCCEEDED,
                    statusLabel = "Sync Complete",
                    progressSubtitle = "$total files processed",
                    done = total,
                    total = total,
                    uploaded = uploaded,
                    downloaded = downloaded,
                    moved = moved,
                    skipped = skipped,
                    failed = failed
                )
            }
            WorkInfo.State.FAILED -> {
                val out = workInfo.outputData
                val error = out.getString("error") ?: "Unknown error"
                SyncWorkUiState(
                    phase = SyncPhase.FAILED,
                    statusLabel = "Sync Failed",
                    progressSubtitle = error,
                    uploaded = out.getInt(SyncWorker.KEY_FILES_UPLOADED, 0),
                    downloaded = out.getInt(SyncWorker.KEY_FILES_DOWNLOADED, 0),
                    moved = out.getInt(SyncWorker.KEY_FILES_MOVED, 0),
                    skipped = out.getInt(SyncWorker.KEY_FILES_SKIPPED, 0),
                    failed = out.getInt(SyncWorker.KEY_FILES_FAILED, 0),
                    errorMessage = error
                )
            }
            WorkInfo.State.CANCELLED -> SyncWorkUiState(
                phase = SyncPhase.CANCELLED,
                statusLabel = "Sync Cancelled"
            )
            WorkInfo.State.BLOCKED -> SyncWorkUiState(
                phase = SyncPhase.STARTING,
                statusLabel = "Waiting to Start…"
            )
        }
    }

    fun setLogFilter(filter: SyncLogFilter) {
        _logFilter.value = filter
    }

    fun setLogSearchQuery(query: String) {
        _logSearchQuery.value = query
    }

    fun addSyncPair(
        localPath: String,
        driveFolderId: String,
        driveFolderName: String = driveFolderId,
        syncMode: SyncMode = settings.value.defaultSyncMode
    ) {
        viewModelScope.launch {
            val resolvedName = if (driveFolderName.isBlank() || driveFolderName == driveFolderId) {
                if (_signedInEmail.value != null) {
                    withContext(Dispatchers.IO) {
                        DriveFolderResolver(app, driveFolderId).getFolderDisplayName(driveFolderId)
                    }
                } else {
                    driveFolderId
                }
            } else {
                driveFolderName
            }
            syncRepository.addPair(
                localPath = localPath,
                driveFolderId = driveFolderId,
                driveFolderName = resolvedName,
                syncMode = syncMode
            )
            emitMessage("Added folder pair (${syncMode.shortLabel} → $resolvedName)")
        }
    }

    fun updatePairSyncMode(pairId: Long, syncMode: SyncMode) {
        viewModelScope.launch {
            syncRepository.updatePairSyncMode(pairId, syncMode)
            emitMessage("Sync type set to ${syncMode.title}")
        }
    }

    fun removeSyncPair(pair: SyncPair) {
        viewModelScope.launch {
            syncRepository.removePair(pair.id)
            emitMessage("Removed folder pair")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            syncRepository.clearHistory()
            emitMessage("Sync logs cleared")
        }
    }

    fun resolveConflict(conflictId: Long, choice: ConflictResolutionChoice) {
        if (_signedInEmail.value == null) {
            emitMessage("Please sign in with Google first")
            return
        }
        val request = OneTimeWorkRequestBuilder<ConflictResolutionWorker>()
            .setInputData(
                workDataOf(
                    ConflictResolutionWorker.KEY_CONFLICT_ID to conflictId,
                    ConflictResolutionWorker.KEY_CHOICE to choice.name
                )
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        workManager.enqueueUniqueWork(
            ConflictResolutionWorker.WORK_NAME_CONFLICT_RESOLVE,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
        emitMessage("Resolving conflict: ${choice.label}…")
    }

    fun resolveAllConflictsWithDefault() {
        if (_signedInEmail.value == null) {
            emitMessage("Please sign in with Google first")
            return
        }
        val request = OneTimeWorkRequestBuilder<ConflictResolutionWorker>()
            .setInputData(
                workDataOf(ConflictResolutionWorker.KEY_RESOLVE_ALL_DEFAULT to true)
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        workManager.enqueueUniqueWork(
            ConflictResolutionWorker.WORK_NAME_CONFLICT_RESOLVE,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
        emitMessage("Applying Newest-Wins resolution to all conflicts…")
    }

    fun triggerSyncNow(forceSync: Boolean = false, targetPairId: Long? = null) {
        if (_signedInEmail.value == null) {
            emitMessage("Please sign in with Google first")
            return
        }
        viewModelScope.launch {
            val currentPairs = syncRepository.getAllPairs()
            if (currentPairs.isEmpty()) {
                emitMessage("Add a sync folder pair first")
                return@launch
            }
            val inputPairs = mutableListOf<Pair<String, Any>>()
            if (forceSync) {
                inputPairs.add(SyncWorker.KEY_FORCE_SYNC to true)
            }
            if (targetPairId != null) {
                inputPairs.add(SyncWorker.KEY_TARGET_PAIR_ID to targetPairId)
            }

            val requestBuilder = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
            if (inputPairs.isNotEmpty()) {
                requestBuilder.setInputData(workDataOf(*inputPairs.toTypedArray()))
            }

            workManager.enqueueUniqueWork(
                SyncWorker.WORK_NAME_MANUAL_SYNC,
                ExistingWorkPolicy.REPLACE,
                requestBuilder.build()
            )

            _syncState.value = SyncWorkUiState(
                phase = SyncPhase.STARTING,
                statusLabel = when {
                    forceSync -> "Starting full re-sync…"
                    targetPairId != null -> "Starting folder sync…"
                    else -> "Starting sync…"
                }
            )
            if (targetPairId != null) {
                val folderName = currentPairs.firstOrNull { it.id == targetPairId }
                    ?.localPath?.substringAfterLast("/")?.ifEmpty { "folder" } ?: "folder"
                emitMessage("Syncing $folderName…")
            } else if (forceSync) {
                emitMessage("Full re-sync started")
            } else {
                emitMessage("Syncing all ${currentPairs.size} folder pair${if (currentPairs.size == 1) "" else "s"}…")
            }
        }
    }

    fun retryFailedFiles() {
        if (_syncState.value.isSyncing) return
        if (_signedInEmail.value == null) {
            emitMessage("Please sign in with Google first")
            return
        }
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf(SyncWorker.KEY_RETRY_FAILED_ONLY to true))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        workManager.enqueueUniqueWork(
            SyncWorker.WORK_NAME_MANUAL_SYNC,
            ExistingWorkPolicy.REPLACE,
            request
        )
        _syncState.value = SyncWorkUiState(
            phase = SyncPhase.STARTING,
            statusLabel = "Retrying failed files…"
        )
        emitMessage("Retrying failed files…")
    }

    fun cancelSync() {
        workManager.cancelUniqueWork(SyncWorker.WORK_NAME_MANUAL_SYNC)
        emitMessage("Sync cancelled")
    }

    fun signOut() {
        AuthManager.signOut(app) {
            refreshSystemState()
            if (settings.value.periodicEnabled) {
                disablePeriodicSync(showToast = false)
            }
            emitMessage("Signed out of Google Drive")
        }
    }

    // ═══════ Periodic Sync Constraints ═══════

    fun setPeriodicEnabled(enabled: Boolean) {
        if (enabled) {
            if (_signedInEmail.value == null) {
                emitMessage("Please connect your Google account first")
                return
            }
            settingsRepository.setPeriodicEnabled(true)
            schedulePeriodicWork(settingsRepository.currentSettings(), announce = true)
        } else {
            disablePeriodicSync(showToast = true)
        }
    }

    fun setPeriodicInterval(hours: Int) {
        settingsRepository.setPeriodicIntervalHours(hours)
        val updated = settingsRepository.currentSettings()
        if (updated.periodicEnabled) {
            schedulePeriodicWork(updated, announce = true)
        }
    }

    fun setPeriodicWifiOnly(wifiOnly: Boolean) {
        settingsRepository.setPeriodicWifiOnly(wifiOnly)
        val updated = settingsRepository.currentSettings()
        if (updated.periodicEnabled) {
            schedulePeriodicWork(updated, announce = true)
        }
    }

    fun setPeriodicRequiresCharging(requiresCharging: Boolean) {
        settingsRepository.setPeriodicRequiresCharging(requiresCharging)
        val updated = settingsRepository.currentSettings()
        if (updated.periodicEnabled) {
            schedulePeriodicWork(updated, announce = true)
        }
    }

    fun setPeriodicRequiresBatteryNotLow(requiresBatteryNotLow: Boolean) {
        settingsRepository.setPeriodicRequiresBatteryNotLow(requiresBatteryNotLow)
        val updated = settingsRepository.currentSettings()
        if (updated.periodicEnabled) {
            schedulePeriodicWork(updated, announce = true)
        }
    }

    private fun schedulePeriodicWork(config: SyncSettings, announce: Boolean) {
        val networkType = if (config.periodicWifiOnly) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .setRequiresCharging(config.periodicRequiresCharging)
            .setRequiresBatteryNotLow(config.periodicRequiresBatteryNotLow)
            .build()

        val request = PeriodicWorkRequestBuilder<SyncWorker>(
            config.periodicIntervalHours.toLong(),
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            SyncWorker.WORK_NAME_PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )

        if (announce) {
            val interval = FormatUtils.formatIntervalLabel(config.periodicIntervalHours)
            val net = if (config.periodicWifiOnly) "Wi-Fi only" else "Any network"
            emitMessage("Periodic sync scheduled: $interval ($net)")
        }
    }

    private fun disablePeriodicSync(showToast: Boolean) {
        workManager.cancelUniqueWork(SyncWorker.WORK_NAME_PERIODIC_SYNC)
        settingsRepository.setPeriodicEnabled(false)
        if (showToast) {
            emitMessage("Periodic background sync disabled")
        }
    }

    // ═══════ Global Settings ═══════

    fun setThemeMode(mode: ThemeMode) {
        settingsRepository.setThemeMode(mode)
    }

    fun setParallelUploads(count: Int) {
        settingsRepository.setParallelUploads(count)
    }

    fun setDefaultSyncMode(mode: SyncMode) {
        settingsRepository.setDefaultSyncMode(mode)
        emitMessage("Default sync type set to ${mode.title}")
    }

    fun setPauseOnTwoWayConflict(pause: Boolean) {
        settingsRepository.setPauseOnTwoWayConflict(pause)
        emitMessage(
            if (pause) {
                "Two-way conflicts will notify and pause for manual review"
            } else {
                "Two-way conflicts will auto-apply Newest-Wins while still notifying"
            }
        )
    }

    fun addCustomExcludedDir(rawDir: String) {
        if (settingsRepository.addCustomExcludedDir(rawDir)) {
            emitMessage("Added excluded folder rule")
        } else {
            emitMessage("Enter a valid folder name or path segment")
        }
    }

    fun removeCustomExcludedDir(dir: String) {
        settingsRepository.removeCustomExcludedDir(dir)
    }

    fun addCustomExcludedExtension(rawExt: String) {
        if (settingsRepository.addCustomExcludedExtension(rawExt)) {
            emitMessage("Added excluded file extension")
        } else {
            emitMessage("Enter a valid file extension")
        }
    }

    fun removeCustomExcludedExtension(ext: String) {
        settingsRepository.removeCustomExcludedExtension(ext)
    }

    fun resetCustomExclusions() {
        settingsRepository.resetCustomExclusions()
        emitMessage("Custom exclusion rules reset")
    }

    fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }
}
