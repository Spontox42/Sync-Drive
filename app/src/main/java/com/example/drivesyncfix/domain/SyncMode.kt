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
 * Manual override options for Two-Way Sync conflicts.
 */
enum class ConflictResolutionChoice(
    val label: String,
    val description: String
) {
    KEEP_NEWER_DEFAULT(
        label = "Keep Newer (Default)",
        description = "Apply the newest-modified-wins default rule."
    ),
    KEEP_LOCAL(
        label = "Keep Device Copy",
        description = "Upload device file to overwrite the Google Drive copy."
    ),
    KEEP_REMOTE(
        label = "Keep Drive Copy",
        description = "Download Google Drive file to overwrite the device copy."
    ),
    KEEP_BOTH(
        label = "Keep Both Files",
        description = "Preserve both versions by saving the Drive copy with a conflict suffix."
    );

    companion object {
        fun fromStorageValue(raw: String?): ConflictResolutionChoice {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: KEEP_NEWER_DEFAULT
        }
    }
}

/**
 * Pure helper for detecting Two-Way Sync conflicts and computing the newest-wins default choice.
 */
object SyncConflictEvaluator {

    fun isTwoWayConflict(
        local: LocalFileSnapshot?,
        remote: RemoteFileSnapshot?
    ): Boolean {
        if (local == null || remote == null) return false
        return !SyncConflictResolver.isSameFile(local, remote)
    }

    fun recommendedDefaultChoice(
        local: LocalFileSnapshot,
        remote: RemoteFileSnapshot
    ): ConflictResolutionChoice {
        return when {
            local.lastModifiedMs > remote.modifiedTimeMs + SyncConflictResolver.TIMESTAMP_TOLERANCE_MS ->
                ConflictResolutionChoice.KEEP_LOCAL
            remote.modifiedTimeMs > local.lastModifiedMs + SyncConflictResolver.TIMESTAMP_TOLERANCE_MS ->
                ConflictResolutionChoice.KEEP_REMOTE
            local.lastModifiedMs >= remote.modifiedTimeMs ->
                ConflictResolutionChoice.KEEP_LOCAL
            else -> ConflictResolutionChoice.KEEP_REMOTE
        }
    }

    fun conflictCopyFileName(originalName: String, suffixTag: String = "conflict"): String {
        val dotIdx = originalName.lastIndexOf('.')
        return if (dotIdx > 0 && dotIdx < originalName.length - 1) {
            val base = originalName.substring(0, dotIdx)
            val ext = originalName.substring(dotIdx)
            "$base ($suffixTag)$ext"
        } else {
            "$originalName ($suffixTag)"
        }
    }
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
                        when (SyncConflictEvaluator.recommendedDefaultChoice(local, remote)) {
                            ConflictResolutionChoice.KEEP_REMOTE -> SyncActionDecision.DOWNLOAD_UPDATE
                            else -> SyncActionDecision.UPLOAD_UPDATE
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

    internal fun isSameFile(local: LocalFileSnapshot, remote: RemoteFileSnapshot): Boolean {
        if (local.size != remote.size) return false
        if (remote.modifiedTimeMs <= 0L || local.lastModifiedMs <= 0L) return true
        return kotlin.math.abs(local.lastModifiedMs - remote.modifiedTimeMs) <= TIMESTAMP_TOLERANCE_MS
    }
}
