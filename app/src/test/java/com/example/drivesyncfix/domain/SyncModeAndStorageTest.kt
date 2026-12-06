package com.example.drivesyncfix.domain

import com.example.drivesyncfix.ui.SyncLogFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncModeAndStorageTest {

    // ═══════ SyncMode enum ═══════

    @Test
    fun `fromStorageValue parses all modes case-insensitively and falls back safely`() {
        assertEquals(SyncMode.TWO_WAY, SyncMode.fromStorageValue("two_way"))
        assertEquals(SyncMode.UPLOAD_ONLY, SyncMode.fromStorageValue("UPLOAD_ONLY"))
        assertEquals(SyncMode.DOWNLOAD_ONLY, SyncMode.fromStorageValue("DOWNLOAD_ONLY"))
        assertEquals(SyncMode.MOVE_TO_DRIVE, SyncMode.fromStorageValue("MOVE_TO_DRIVE"))
        assertEquals(SyncMode.MOVE_TO_LOCAL, SyncMode.fromStorageValue("MOVE_TO_LOCAL"))
        assertEquals(SyncMode.UPLOAD_ONLY, SyncMode.fromStorageValue("UNKNOWN_MODE"))
        assertEquals(SyncMode.UPLOAD_ONLY, SyncMode.fromStorageValue(null))
    }

    @Test
    fun `sync mode direction and destructive flags match specification`() {
        assertTrue(SyncMode.TWO_WAY.uploadsToDrive && SyncMode.TWO_WAY.downloadsFromDrive)
        assertFalse(SyncMode.TWO_WAY.isDestructiveMove)

        assertTrue(SyncMode.UPLOAD_ONLY.uploadsToDrive && !SyncMode.UPLOAD_ONLY.downloadsFromDrive)
        assertTrue(SyncMode.DOWNLOAD_ONLY.downloadsFromDrive && !SyncMode.DOWNLOAD_ONLY.uploadsToDrive)

        assertTrue(SyncMode.MOVE_TO_DRIVE.isDestructiveMove && SyncMode.MOVE_TO_DRIVE.uploadsToDrive)
        assertTrue(SyncMode.MOVE_TO_LOCAL.isDestructiveMove && SyncMode.MOVE_TO_LOCAL.downloadsFromDrive)
    }

    // ═══════ SyncConflictResolver — TWO_WAY (Newest Modified Wins) ═══════

    @Test
    fun `two-way sync uploads local-only and downloads remote-only files`() {
        val local = LocalFileSnapshot(size = 2048L, lastModifiedMs = 10_000L)
        val remote = RemoteFileSnapshot(driveFileId = "d1", size = 4096L, modifiedTimeMs = 20_000L)

        assertEquals(
            SyncActionDecision.UPLOAD_NEW,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = local, remote = null)
        )
        assertEquals(
            SyncActionDecision.DOWNLOAD_NEW,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = null, remote = remote)
        )
    }

    @Test
    fun `two-way sync skips identical files within 2-second timestamp tolerance`() {
        val local = LocalFileSnapshot(size = 1024L, lastModifiedMs = 100_000L)
        val remote = RemoteFileSnapshot(driveFileId = "d1", size = 1024L, modifiedTimeMs = 101_500L)

        assertEquals(
            SyncActionDecision.SKIP,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = local, remote = remote)
        )
    }

    @Test
    fun `two-way sync keeps newer file on conflict`() {
        val olderLocal = LocalFileSnapshot(size = 1024L, lastModifiedMs = 100_000L)
        val newerRemote = RemoteFileSnapshot(driveFileId = "d1", size = 2048L, modifiedTimeMs = 105_000L)

        assertEquals(
            SyncActionDecision.DOWNLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = olderLocal, remote = newerRemote)
        )

        val newerLocal = LocalFileSnapshot(size = 3072L, lastModifiedMs = 110_000L)
        assertEquals(
            SyncActionDecision.UPLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = newerLocal, remote = newerRemote)
        )
    }

    @Test
    fun `two-way sync breaks tie by preferring newer exact timestamp when sizes differ within tolerance`() {
        val local = LocalFileSnapshot(size = 500L, lastModifiedMs = 100_500L)
        val remote = RemoteFileSnapshot(driveFileId = "d1", size = 600L, modifiedTimeMs = 100_000L)

        assertEquals(
            SyncActionDecision.UPLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = local, remote = remote)
        )

        val remoteSlightlyNewer = remote.copy(modifiedTimeMs = 101_000L)
        assertEquals(
            SyncActionDecision.DOWNLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.TWO_WAY, local = local, remote = remoteSlightlyNewer)
        )
    }

    // ═══════ UPLOAD_ONLY & DOWNLOAD_ONLY ═══════

    @Test
    fun `upload-only ignores remote-only files and updates only when local is newer or forced`() {
        val local = LocalFileSnapshot(size = 500L, lastModifiedMs = 100_000L)
        val remote = RemoteFileSnapshot(driveFileId = "d1", size = 500L, modifiedTimeMs = 100_000L)

        assertEquals(
            SyncActionDecision.SKIP,
            SyncConflictResolver.decide(SyncMode.UPLOAD_ONLY, local = null, remote = remote)
        )
        assertEquals(
            SyncActionDecision.SKIP,
            SyncConflictResolver.decide(SyncMode.UPLOAD_ONLY, local = local, remote = remote)
        )
        assertEquals(
            SyncActionDecision.UPLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.UPLOAD_ONLY, local = local, remote = remote, forceSync = true)
        )
    }

    @Test
    fun `download-only ignores local-only files and downloads new or newer remote files`() {
        val local = LocalFileSnapshot(size = 500L, lastModifiedMs = 100_000L)
        val newerRemote = RemoteFileSnapshot(driveFileId = "d1", size = 650L, modifiedTimeMs = 108_000L)

        assertEquals(
            SyncActionDecision.SKIP,
            SyncConflictResolver.decide(SyncMode.DOWNLOAD_ONLY, local = local, remote = null)
        )
        assertEquals(
            SyncActionDecision.DOWNLOAD_NEW,
            SyncConflictResolver.decide(SyncMode.DOWNLOAD_ONLY, local = null, remote = newerRemote)
        )
        assertEquals(
            SyncActionDecision.DOWNLOAD_UPDATE,
            SyncConflictResolver.decide(SyncMode.DOWNLOAD_ONLY, local = local, remote = newerRemote)
        )
    }

    // ═══════ MOVE_TO_DRIVE & MOVE_TO_LOCAL ═══════

    @Test
    fun `move-to-drive uploads and deletes local or cleans up already-backed-up local copy`() {
        val local = LocalFileSnapshot(size = 1024L, lastModifiedMs = 50_000L)
        val sameRemote = RemoteFileSnapshot(driveFileId = "d1", size = 1024L, modifiedTimeMs = 50_500L)
        val diffRemote = RemoteFileSnapshot(driveFileId = "d1", size = 2048L, modifiedTimeMs = 40_000L)

        assertEquals(
            SyncActionDecision.UPLOAD_AND_DELETE_LOCAL,
            SyncConflictResolver.decide(SyncMode.MOVE_TO_DRIVE, local = local, remote = null)
        )
        assertEquals(
            SyncActionDecision.DELETE_LOCAL_ALREADY_ON_DRIVE,
            SyncConflictResolver.decide(SyncMode.MOVE_TO_DRIVE, local = local, remote = sameRemote)
        )
        assertEquals(
            SyncActionDecision.UPLOAD_AND_DELETE_LOCAL,
            SyncConflictResolver.decide(SyncMode.MOVE_TO_DRIVE, local = local, remote = diffRemote)
        )
    }

    @Test
    fun `move-to-local downloads and trashes remote or trashes duplicate already on device`() {
        val local = LocalFileSnapshot(size = 1024L, lastModifiedMs = 50_000L)
        val sameRemote = RemoteFileSnapshot(driveFileId = "d1", size = 1024L, modifiedTimeMs = 50_500L)

        assertEquals(
            SyncActionDecision.DOWNLOAD_AND_TRASH_REMOTE,
            SyncConflictResolver.decide(SyncMode.MOVE_TO_LOCAL, local = null, remote = sameRemote)
        )
        assertEquals(
            SyncActionDecision.TRASH_REMOTE_ALREADY_ON_LOCAL,
            SyncConflictResolver.decide(SyncMode.MOVE_TO_LOCAL, local = local, remote = sameRemote)
        )
    }

    // ═══════ StorageUsageMetrics ═══════

    @Test
    fun `storage metrics compute fractions percentages free space and severity thresholds`() {
        val normal = StorageUsageMetrics(usedBytes = 50L, totalBytes = 100L)
        assertEquals(50, normal.usedPercent)
        assertEquals(50L, normal.freeBytes)
        assertEquals(StorageUsageSeverity.NORMAL, normal.severity)

        val warning = StorageUsageMetrics(usedBytes = 85L, totalBytes = 100L)
        assertEquals(85, warning.usedPercent)
        assertEquals(StorageUsageSeverity.WARNING, warning.severity)

        val critical = StorageUsageMetrics(usedBytes = 96L, totalBytes = 100L)
        assertEquals(96, critical.usedPercent)
        assertEquals(StorageUsageSeverity.CRITICAL, critical.severity)

        val clamped = StorageUsageMetrics(usedBytes = 150L, totalBytes = 100L)
        assertEquals(100, clamped.usedPercent)
        assertEquals(0L, clamped.freeBytes)
        assertEquals(1f, clamped.usedFraction, 0.0001f)

        val zeroTotal = StorageUsageMetrics(usedBytes = 500L, totalBytes = 0L)
        assertEquals(0, zeroTotal.usedPercent)
        assertEquals(0L, zeroTotal.freeBytes)
        assertEquals(StorageUsageSeverity.NORMAL, zeroTotal.severity)
    }

    // ═══════ SyncLogFilter (All, Success, Errors) ═══════

    @Test
    fun `sync log filter toggles between all logs, success operations, and errors`() {
        assertTrue(SyncLogFilter.ALL.matches("uploaded"))
        assertTrue(SyncLogFilter.ALL.matches("failed"))
        assertTrue(SyncLogFilter.ALL.matches("conflict"))

        assertTrue(SyncLogFilter.SUCCESS.matches("uploaded"))
        assertTrue(SyncLogFilter.SUCCESS.matches("downloaded"))
        assertTrue(SyncLogFilter.SUCCESS.matches("moved_to_drive"))
        assertTrue(SyncLogFilter.SUCCESS.matches("moved_to_local"))
        assertTrue(SyncLogFilter.SUCCESS.matches("skipped"))
        assertFalse(SyncLogFilter.SUCCESS.matches("failed"))
        assertFalse(SyncLogFilter.SUCCESS.matches("conflict"))

        assertTrue(SyncLogFilter.ERRORS.matches("failed"))
        assertFalse(SyncLogFilter.ERRORS.matches("uploaded"))
        assertFalse(SyncLogFilter.ERRORS.matches("downloaded"))
    }

    // ═══════ SyncConflictEvaluator ═══════

    @Test
    fun `conflict evaluator detects divergent snapshots and recommends newest-wins default`() {
        val localOlder = LocalFileSnapshot(size = 1000L, lastModifiedMs = 10_000L)
        val remoteNewer = RemoteFileSnapshot(driveFileId = "r1", size = 1500L, modifiedTimeMs = 18_000L)
        val localSame = LocalFileSnapshot(size = 1500L, lastModifiedMs = 18_500L)

        assertTrue(SyncConflictEvaluator.isTwoWayConflict(localOlder, remoteNewer))
        assertFalse(SyncConflictEvaluator.isTwoWayConflict(localSame, remoteNewer))
        assertFalse(SyncConflictEvaluator.isTwoWayConflict(localOlder, null))
        assertFalse(SyncConflictEvaluator.isTwoWayConflict(null, remoteNewer))

        assertEquals(
            ConflictResolutionChoice.KEEP_REMOTE,
            SyncConflictEvaluator.recommendedDefaultChoice(localOlder, remoteNewer)
        )

        val localNewer = LocalFileSnapshot(size = 2000L, lastModifiedMs = 25_000L)
        assertEquals(
            ConflictResolutionChoice.KEEP_LOCAL,
            SyncConflictEvaluator.recommendedDefaultChoice(localNewer, remoteNewer)
        )
    }

    @Test
    fun `conflictCopyFileName preserves extension cleanly`() {
        assertEquals(
            "notes (conflict).txt",
            SyncConflictEvaluator.conflictCopyFileName("notes.txt")
        )
        assertEquals(
            "archive.tar (conflict).gz",
            SyncConflictEvaluator.conflictCopyFileName("archive.tar.gz")
        )
        assertEquals(
            "README (conflict)",
            SyncConflictEvaluator.conflictCopyFileName("README")
        )
    }
}
