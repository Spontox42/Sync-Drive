package com.example.drivesyncfix.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.drivesyncfix.FileScanner
import com.example.drivesyncfix.SyncDriveApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class BackupStatusFilter(val label: String) {
    ALL("All"),
    BACKED_UP("Backed Up"),
    PENDING("Pending")
}

data class FileBackupStatusItem(
    val fileName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isBackedUp: Boolean,
    val syncedAt: Long? = null
)

data class FolderDetailUiState(
    val localPath: String = "",
    val driveFolderId: String = "",
    val isScanning: Boolean = true,
    val scanStatusText: String = "Scanning files…",
    val folderNotFound: Boolean = false,
    val totalFiles: Int = 0,
    val backedUpCount: Int = 0,
    val pendingCount: Int = 0,
    val totalBytes: Long = 0L,
    val backedUpBytes: Long = 0L,
    val searchQuery: String = "",
    val filter: BackupStatusFilter = BackupStatusFilter.ALL,
    val allItems: List<FileBackupStatusItem> = emptyList(),
    val filteredItems: List<FileBackupStatusItem> = emptyList()
) {
    val backedUpPercent: Int
        get() = if (totalFiles > 0) ((backedUpCount * 100) / totalFiles).coerceIn(0, 100) else 0

    val backedUpFraction: Float
        get() = if (totalFiles > 0) (backedUpCount.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f) else 0f
}

class FolderDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SyncDriveApp
    private val syncRepository = app.syncRepository
    private val settingsRepository = app.settingsRepository

    private val _uiState = MutableStateFlow(FolderDetailUiState())
    val uiState: StateFlow<FolderDetailUiState> = _uiState.asStateFlow()

    private var loadedPath: String? = null

    fun loadFolder(localPath: String, driveFolderId: String, forceReload: Boolean = false) {
        if (!forceReload && loadedPath == localPath && !_uiState.value.isScanning) return
        loadedPath = localPath

        _uiState.update {
            it.copy(
                localPath = localPath,
                driveFolderId = driveFolderId,
                isScanning = true,
                folderNotFound = false,
                scanStatusText = "Scanning files…"
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val root = File(localPath)
            if (!root.exists()) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        folderNotFound = true,
                        scanStatusText = "Folder not found on device",
                        allItems = emptyList(),
                        filteredItems = emptyList()
                    )
                }
                return@launch
            }

            val currentSettings = settingsRepository.currentSettings()
            val scanner = FileScanner(
                excludedDirNames = settingsRepository.effectiveExcludedDirs(currentSettings),
                excludedExtensions = settingsRepository.effectiveExcludedExtensions(currentSettings)
            )
            val scannedFiles = scanner.scan(root)

            _uiState.update {
                it.copy(scanStatusText = "Checking backup status… (${scannedFiles.size} files found)")
            }

            val syncedMap = syncRepository.getAllSyncedFilesByPath()
            val statusList = ArrayList<FileBackupStatusItem>(scannedFiles.size)
            var backedUpCount = 0
            var pendingCount = 0
            var totalBytes = 0L
            var backedUpBytes = 0L

            for ((index, scanned) in scannedFiles.withIndex()) {
                val file = scanned.file
                val fileLen = file.length()
                val fileMod = file.lastModified()
                val synced = syncedMap[file.path]
                val isBackedUp = synced != null &&
                    synced.size == fileLen &&
                    synced.lastModified == fileMod

                statusList.add(
                    FileBackupStatusItem(
                        fileName = file.name,
                        relativePath = scanned.relativePath,
                        sizeBytes = fileLen,
                        lastModified = fileMod,
                        isBackedUp = isBackedUp,
                        syncedAt = synced?.syncedAt
                    )
                )

                totalBytes += fileLen
                if (isBackedUp) {
                    backedUpCount++
                    backedUpBytes += fileLen
                } else {
                    pendingCount++
                }

                if (index > 0 && index % 500 == 0) {
                    _uiState.update {
                        it.copy(scanStatusText = "Checking backup status… ($index / ${scannedFiles.size})")
                    }
                }
            }

            val sorted = statusList.sortedWith(
                compareBy<FileBackupStatusItem> { it.isBackedUp }
                    .thenByDescending { it.lastModified }
            )

            _uiState.update { current ->
                val filtered = applyFilters(sorted, current.filter, current.searchQuery)
                current.copy(
                    isScanning = false,
                    totalFiles = sorted.size,
                    backedUpCount = backedUpCount,
                    pendingCount = pendingCount,
                    totalBytes = totalBytes,
                    backedUpBytes = backedUpBytes,
                    allItems = sorted,
                    filteredItems = filtered
                )
            }
        }
    }

    fun setFilter(filter: BackupStatusFilter) {
        _uiState.update { current ->
            current.copy(
                filter = filter,
                filteredItems = applyFilters(current.allItems, filter, current.searchQuery)
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                filteredItems = applyFilters(current.allItems, current.filter, query)
            )
        }
    }

    private fun applyFilters(
        items: List<FileBackupStatusItem>,
        filter: BackupStatusFilter,
        query: String
    ): List<FileBackupStatusItem> {
        val trimmed = query.trim()
        return items.filter { item ->
            val matchesFilter = when (filter) {
                BackupStatusFilter.ALL -> true
                BackupStatusFilter.BACKED_UP -> item.isBackedUp
                BackupStatusFilter.PENDING -> !item.isBackedUp
            }
            val matchesQuery = trimmed.isEmpty() ||
                item.fileName.contains(trimmed, ignoreCase = true) ||
                item.relativePath.contains(trimmed, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }
}
