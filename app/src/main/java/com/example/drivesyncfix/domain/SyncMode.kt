package com.example.drivesyncfix.domain

/**
 * Sync strategy configured per folder pair (with a configurable global default in Settings).
 */
enum class SyncMode(
    val title: String,
    val shortLabel: String,
    val description: String,
    val isDestructiveMove: Boolean = false
) {
    TWO_WAY(
        title = "Two-Way Sync",
        shortLabel = "Two-Way",
        description = "Keep files in both device and Drive; newer modified file wins conflicts."
    ),
    UPLOAD_ONLY(
        title = "Upload Only",
        shortLabel = "Device → Drive",
        description = "Copy new and updated local files to Drive while keeping local copies."
    ),
    DOWNLOAD_ONLY(
        title = "Download Only",
        shortLabel = "Drive → Device",
        description = "Copy new and updated Drive files to local storage while keeping Drive copies."
    ),
    MOVE_TO_DRIVE(
        title = "Move to Drive",
        shortLabel = "Move → Drive",
        description = "Upload local files to Drive, then delete local copies after verified upload.",
        isDestructiveMove = true
    ),
    MOVE_TO_LOCAL(
        title = "Move to Device",
        shortLabel = "Move → Device",
        description = "Download Drive files to local storage, then move Drive copies to Trash after verification.",
        isDestructiveMove = true
    );

    val needsRemoteListing: Boolean
        get() = true

    val downloadsFromDrive: Boolean
        get() = this == TWO_WAY || this == DOWNLOAD_ONLY || this == MOVE_TO_LOCAL

    val uploadsToDrive: Boolean
        get() = this == TWO_WAY || this == UPLOAD_ONLY || this == MOVE_TO_DRIVE

    companion object {
        fun fromStorageValue(raw: String?): SyncMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UPLOAD_ONLY
        }
    }
}

data class LocalFileSnapshot(
    val size: Long,
    val lastModifiedMs: Long
)

data class RemoteFileSnapshot(
    val driveFileId: String,
    val size: Long,
    val modifiedTimeMs: Long
)

enum class SyncActionDecision {
    SKIP,
    UPLOAD_NEW,
    UPLOAD_UPDATE,
    UPLOAD_AND_DELETE_LOCAL,
    DOWNLOAD_NEW,
    DOWNLOAD_UPDATE,
    DOWNLOAD_AND_TRASH_REMOTE,
    DELETE_LOCAL_ALREADY_ON_DRIVE,
    TRASH_REMOTE_ALREADY_ON_LOCAL
}

/**
 * Pure conflict & direction decision engine for all 5 [SyncMode] variants.
 * Uses a 2-second timestamp tolerance window to handle filesystem/Drive timestamp rounding.
 */
object SyncConflictResolver {

    const val TIMESTAMP_TOLERANCE_MS = 2_000L

    fun decide(
        mode: SyncMode,
        local: LocalFileSnapshot?,
        remote: RemoteFileSnapshot?,
        forceSync: Boolean = false
    ): SyncActionDecision {
        if (local == null && remote == null) return SyncActionDecision.SKIP

        return when (mode) {
            SyncMode.UPLOAD_ONLY -> when {
                local == null -> SyncActionDecision.SKIP
                remote == null -> SyncActionDecision.UPLOAD_NEW
                forceSync -> SyncActionDecision.UPLOAD_UPDATE
                isSameFile(local, remote) -> SyncActionDecision.SKIP
                local.lastModifiedMs > remote.modifiedTimeMs + TIMESTAMP_TOLERANCE_MS ->
                    SyncActionDecision.UPLOAD_UPDATE
                local.size != remote.size -> SyncActionDecision.UPLOAD_UPDATE
                else -> SyncActionDecision.SKIP
            }

            SyncMode.DOWNLOAD_ONLY -> when {
                remote == null -> SyncActionDecision.SKIP
                local == null -> SyncActionDecision.DOWNLOAD_NEW
                forceSync -> SyncActionDecision.DOWNLOAD_UPDATE
                isSameFile(local, remote) -> SyncActionDecision.SKIP
                remote.modifiedTimeMs > local.lastModifiedMs + TIMESTAMP_TOLERANCE_MS ->
                    SyncActionDecision.DOWNLOAD_UPDATE
                local.size != remote.size -> SyncActionDecision.DOWNLOAD_UPDATE
                else -> SyncActionDecision.SKIP
            }

            SyncMode.TWO_WAY -> when {
                local != null && remote == null -> SyncActionDecision.UPLOAD_NEW
                local == null && remote != null -> SyncActionDecision.DOWNLOAD_NEW
                local != null && remote != null -> {
                    if (forceSync) {
                        if (remote.modifiedTimeMs > local.lastModifiedMs + TIMESTAMP_TOLERANCE_MS) {
                            SyncActionDecision.DOWNLOAD_UPDATE
                        } else {
                            SyncActionDecision.UPLOAD_UPDATE
                        }
                    } else if (isSameFile(local, remote)) {
                        SyncActionDecision.SKIP
                    } else {
                        // Newest modified file wins
                        when {
                            local.lastModifiedMs > remote.modifiedTimeMs + TIMESTAMP_TOLERANCE_MS ->
                                SyncActionDecision.UPLOAD_UPDATE
                            remote.modifiedTimeMs > local.lastModifiedMs + TIMESTAMP_TOLERANCE_MS ->
                                SyncActionDecision.DOWNLOAD_UPDATE
                            local.size != remote.size -> {
                                // Tie within tolerance window: prefer whichever timestamp is >=
                                if (local.lastModifiedMs >= remote.modifiedTimeMs) {
                                    SyncActionDecision.UPLOAD_UPDATE
                                } else {
                                    SyncActionDecision.DOWNLOAD_UPDATE
                                }
                            }
                            else -> SyncActionDecision.SKIP
                        }
                    }
                }
                else -> SyncActionDecision.SKIP
            }

            SyncMode.MOVE_TO_DRIVE -> when {
                local == null -> SyncActionDecision.SKIP
                remote == null -> SyncActionDecision.UPLOAD_AND_DELETE_LOCAL
                forceSync -> SyncActionDecision.UPLOAD_AND_DELETE_LOCAL
                isSameFile(local, remote) -> SyncActionDecision.DELETE_LOCAL_ALREADY_ON_DRIVE
                else -> SyncActionDecision.UPLOAD_AND_DELETE_LOCAL
            }

            SyncMode.MOVE_TO_LOCAL -> when {
                remote == null -> SyncActionDecision.SKIP
                local == null -> SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE
                forceSync -> SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE
                isSameFile(local, remote) -> SyncActionDecision.TRASH_REMOTE_ALREADY_ON_LOCAL
                else -> SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE
            }
        }
    }

    private fun isSameFile(local: LocalFileSnapshot, remote: RemoteFileSnapshot): Boolean {
        if (local.size != remote.size) return false
        if (remote.modifiedTimeMs <= 0L || local.lastModifiedMs <= 0L) return true
        return kotlin.math.abs(local.lastModifiedMs - remote.modifiedTimeMs) <= TIMESTAMP_TOLERANCE_MS
    }
}
