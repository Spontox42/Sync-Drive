package com.example.drivesyncfix

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncDatabaseTest {

    private lateinit var database: SyncDatabase
    private lateinit var pairDao: SyncPairDao
    private lateinit var syncedFileDao: SyncedFileDao
    private lateinit var logDao: SyncLogDao
    private lateinit var conflictDao: SyncConflictDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        pairDao = database.syncPairDao()
        syncedFileDao = database.syncedFileDao()
        logDao = database.syncLogDao()
        conflictDao = database.syncConflictDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ═══════ SyncPairDao ═══════

    @Test
    fun `inserts observes finds and deletes sync pairs`() = runTest {
        val id1 = pairDao.insert(
            SyncPair(
                localPath = "/storage/emulated/0/DCIM",
                localDisplayName = "/storage/emulated/0/DCIM",
                driveFolderId = "drive_folder_1",
                driveFolderName = "drive_folder_1"
            )
        )
        val id2 = pairDao.insert(
            SyncPair(
                localPath = "/storage/emulated/0/Documents",
                localDisplayName = "/storage/emulated/0/Documents",
                driveFolderId = "drive_folder_2",
                driveFolderName = "drive_folder_2"
            )
        )

        val all = pairDao.getAll()
        assertEquals(2, all.size)
        assertEquals(id1, all[0].id)
        assertEquals(id2, all[1].id)

        val observed = pairDao.observeAll().first()
        assertEquals(2, observed.size)

        val found = pairDao.findById(id2)
        assertNotNull(found)
        assertEquals("drive_folder_2", found!!.driveFolderId)

        pairDao.delete(id1)
        assertEquals(1, pairDao.getAll().size)
        assertNull(pairDao.findById(id1))
    }

    // ═══════ SyncedFileDao ═══════

    @Test
    fun `upserts replaces batch inserts and deletes synced files`() {
        val initial = SyncedFile(
            localPath = "/storage/emulated/0/DCIM/a.jpg",
            driveFileId = "file_v1",
            driveFolderId = "folder_1",
            size = 1000L,
            lastModified = 100L,
            syncedAt = 200L
        )
        syncedFileDao.upsert(initial)
        assertEquals("file_v1", syncedFileDao.findByPath(initial.localPath)?.driveFileId)

        val updated = initial.copy(driveFileId = "file_v2", size = 1500L)
        syncedFileDao.upsert(updated)
        val fetched = syncedFileDao.findByPath(initial.localPath)
        assertNotNull(fetched)
        assertEquals("file_v2", fetched!!.driveFileId)
        assertEquals(1500L, fetched.size)

        syncedFileDao.upsertAll(
            listOf(
                SyncedFile("/storage/emulated/0/DCIM/b.jpg", "id_b", "folder_1", 2000L, 101L, 201L),
                SyncedFile("/storage/emulated/0/DCIM/c.jpg", "id_c", "folder_1", 3000L, 102L, 202L)
            )
        )
        assertEquals(3, syncedFileDao.getAll().size)

        syncedFileDao.delete(initial.localPath)
        assertNull(syncedFileDao.findByPath(initial.localPath))
        assertEquals(2, syncedFileDao.getAll().size)
    }

    // ═══════ SyncLogDao ═══════

    @Test
    fun `tracks recent logs filters by action deduplicates failures and cleans old entries`() = runTest {
        logDao.insert(
            SyncLog(
                timestamp = 1000L,
                fileName = "old.jpg",
                filePath = "/storage/old.jpg",
                action = "uploaded",
                fileSize = 500L
            )
        )
        logDao.insert(
            SyncLog(
                timestamp = 2000L,
                fileName = "broken.mp4",
                filePath = "/storage/broken.mp4",
                action = "failed",
                fileSize = 4096L,
                errorMessage = "Network timeout"
            )
        )
        // Duplicate failure for same file path should count as 1 distinct failed file
        logDao.insert(
            SyncLog(
                timestamp = 3000L,
                fileName = "broken.mp4",
                filePath = "/storage/broken.mp4",
                action = "failed",
                fileSize = 4096L,
                errorMessage = "HTTP 503"
            )
        )
        logDao.insert(
            SyncLog(
                timestamp = 4000L,
                fileName = "same.pdf",
                filePath = "/storage/same.pdf",
                action = "skipped",
                fileSize = 1024L
            )
        )

        val recent = logDao.getRecent(10)
        assertEquals(4, recent.size)
        assertEquals("same.pdf", recent.first().fileName)

        assertEquals(1, logDao.getByAction("uploaded").size)
        assertEquals(1, logDao.getByAction("skipped").size)
        assertEquals(1, logDao.countFailedFiles())
        assertEquals(1, logDao.observeFailedCount().first())
        assertEquals(1, logDao.getFailedFiles().size)

        logDao.removeFailed("/storage/broken.mp4")
        assertEquals(0, logDao.countFailedFiles())

        logDao.deleteOlderThan(2500L)
        val remaining = logDao.observeRecent(10).first()
        assertEquals(1, remaining.size)
        assertEquals("same.pdf", remaining.first().fileName)

        logDao.clearAll()
        assertEquals(0, logDao.getRecent(10).size)
    }

    @Test
    fun `persists and updates per-pair sync mode in Room v5`() {
        val pairId = pairDao.insert(
            SyncPair(
                localPath = "/storage/emulated/0/Downloads",
                localDisplayName = "/storage/emulated/0/Downloads",
                driveFolderId = "drive_dl",
                driveFolderName = "drive_dl",
                syncMode = com.example.drivesyncfix.domain.SyncMode.TWO_WAY.name
            )
        )

        val inserted = pairDao.findById(pairId)
        assertNotNull(inserted)
        assertEquals(com.example.drivesyncfix.domain.SyncMode.TWO_WAY, inserted!!.resolvedSyncMode())

        pairDao.updateSyncMode(pairId, com.example.drivesyncfix.domain.SyncMode.MOVE_TO_DRIVE.name)
        val updated = pairDao.findById(pairId)
        assertEquals(com.example.drivesyncfix.domain.SyncMode.MOVE_TO_DRIVE, updated!!.resolvedSyncMode())
    }

    @Test
    fun `stores and queries downloaded and moved sync logs`() {
        logDao.insert(
            SyncLog(
                timestamp = 5000L,
                fileName = "report.pdf",
                filePath = "/storage/emulated/0/Docs/report.pdf",
                action = "downloaded",
                fileSize = 2048L,
                syncPairName = "Docs"
            )
        )
        logDao.insert(
            SyncLog(
                timestamp = 6000L,
                fileName = "clip.mp4",
                filePath = "/storage/emulated/0/DCIM/clip.mp4",
                action = "moved_to_drive",
                fileSize = 8192L,
                syncPairName = "DCIM"
            )
        )
        logDao.insert(
            SyncLog(
                timestamp = 7000L,
                fileName = "archive.zip",
                filePath = "/storage/emulated/0/Downloads/archive.zip",
                action = "moved_to_local",
                fileSize = 4096L,
                syncPairName = "Downloads"
            )
        )

        assertEquals(1, logDao.getByAction("downloaded").size)
        assertEquals(1, logDao.getByAction("moved_to_drive").size)
        assertEquals(1, logDao.getByAction("moved_to_local").size)
        assertEquals(3, logDao.getRecent(10).size)
    }

    // ═══════ SyncConflictDao (Room v6) ═══════

    @Test
    fun `inserts updates and resolves pending two-way sync conflicts`() = runTest {
        val conflictId = conflictDao.insert(
            SyncConflict(
                pairId = 1L,
                pairName = "Documents",
                fileName = "budget.xlsx",
                relativePath = "2026/budget.xlsx",
                localPath = "/storage/emulated/0/Documents/2026/budget.xlsx",
                driveFileId = "drive_file_1",
                driveFolderId = "drive_folder_1",
                localSize = 2048L,
                localModifiedMs = 10_000L,
                remoteSize = 3072L,
                remoteModifiedMs = 20_000L,
                defaultChoice = "KEEP_REMOTE",
                detectedAt = 25_000L
            )
        )

        assertEquals(1, conflictDao.getPending().size)
        assertEquals(1, conflictDao.observePendingCount().first())
        val pending = conflictDao.findPendingByLocalPath("/storage/emulated/0/Documents/2026/budget.xlsx")
        assertNotNull(pending)
        assertEquals("KEEP_REMOTE", pending!!.defaultChoice)

        conflictDao.updatePendingSnapshot(
            id = conflictId,
            localSize = 4096L,
            localModifiedMs = 30_000L,
            remoteSize = 3072L,
            remoteModifiedMs = 20_000L,
            driveFileId = "drive_file_1",
            defaultChoice = "KEEP_LOCAL",
            detectedAt = 35_000L
        )
        assertEquals("KEEP_LOCAL", conflictDao.findById(conflictId)?.defaultChoice)

        conflictDao.markResolved(conflictId, "KEEP_BOTH", 40_000L)
        assertEquals(0, conflictDao.getPending().size)
        assertEquals(0, conflictDao.observePendingCount().first())
        assertEquals("RESOLVED", conflictDao.findById(conflictId)?.status)
        assertEquals("KEEP_BOTH", conflictDao.findById(conflictId)?.resolvedChoice)
    }
}
