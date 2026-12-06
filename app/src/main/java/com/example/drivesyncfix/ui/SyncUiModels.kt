package com.example.drivesyncfix.ui

import com.example.drivesyncfix.DriveFolderItem
import com.example.drivesyncfix.domain.ActiveTransferSlot

enum class SyncLogFilter(val label: String) {
    ALL("All"),
    SUCCESS("Success"),
    ERRORS("Errors");

    fun matches(action: String): Boolean = when (this) {
        ALL -> true
        SUCCESS -> action == "uploaded" ||
            action == "downloaded" ||
            action == "moved_to_drive" ||
            action == "moved_to_local" ||
            action == "skipped"
        ERRORS -> action == "failed"
    }
}

data class SyncLogFilterCounts(
    val all: Int = 0,
    val success: Int = 0,
    val errors: Int = 0
)

enum class SyncPhase {
    IDLE,
    STARTING,
    SCANNING,
    SYNCING,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

data class SyncWorkUiState(
    val phase: SyncPhase = SyncPhase.IDLE,
    val statusLabel: String = "Ready to Sync",
    val progressSubtitle: String = "",
    val currentFile: String = "",
    val done: Int = 0,
    val total: Int = 0,
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val moved: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val activeSlots: List<ActiveTransferSlot> = emptyList(),
    val errorMessage: String? = null
) {
    val isSyncing: Boolean
        get() = phase == SyncPhase.STARTING || phase == SyncPhase.SCANNING || phase == SyncPhase.SYNCING

    val transferredCount: Int
        get() = uploaded + downloaded + moved

    val progressFraction: Float
        get() = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = if (total > 0) ((done * 100) / total).coerceIn(0, 100) else 0
}

data class DriveBrowserUiState(
    val currentFolder: DriveFolderItem = DriveFolderItem("root", "My Drive"),
    val breadcrumbs: List<DriveFolderItem> = listOf(DriveFolderItem("root", "My Drive")),
    val subfolders: List<DriveFolderItem> = emptyList(),
    val isLoading: Boolean = false,
    val isCreatingFolder: Boolean = false,
    val errorMessage: String? = null
) {
    val breadcrumbPath: String
        get() = breadcrumbs.joinToString(" › ") { it.name }

    val canGoUp: Boolean
        get() = breadcrumbs.size > 1
}
