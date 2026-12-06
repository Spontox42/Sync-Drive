package com.example.drivesyncfix.data

import com.example.drivesyncfix.SyncConflict
import com.example.drivesyncfix.SyncDatabase
import com.example.drivesyncfix.SyncLog
import com.example.drivesyncfix.SyncPair
import com.example.drivesyncfix.SyncedFile
import com.example.drivesyncfix.domain.SyncMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository wrapping SyncDatabase DAOs with reactive Flows and IO-dispatched mutations.
 */
class SyncRepository(private val database: SyncDatabase) {

    fun observePairs(): Flow<List<SyncPair>> = database.syncPairDao().observeAll()

    fun observeRecentLogs(limit: Int = 500): Flow<List<SyncLog>> =
        database.syncLogDao().observeRecent(limit)

    fun observeFailedCount(): Flow<Int> = database.syncLogDao().observeFailedCount()

    fun observePendingConflicts(): Flow<List<SyncConflict>> =
        database.syncConflictDao().observePending()

    fun observePendingConflictCount(): Flow<Int> =
        database.syncConflictDao().observePendingCount()

    suspend fun getAllPairs(): List<SyncPair> = withContext(Dispatchers.IO) {
        database.syncPairDao().getAll()
    }

    suspend fun getPairById(pairId: Long): SyncPair? = withContext(Dispatchers.IO) {
        database.syncPairDao().findById(pairId)
    }

    suspend fun addPair(
        localPath: String,
        driveFolderId: String,
        driveFolderName: String = driveFolderId,
        syncMode: SyncMode = SyncMode.TWO_WAY
    ): Long =
        withContext(Dispatchers.IO) {
            database.syncPairDao().insert(
                SyncPair(
                    localPath = localPath,
                    localDisplayName = localPath,
                    driveFolderId = driveFolderId,
                    driveFolderName = driveFolderName.ifBlank { driveFolderId },
                    syncMode = syncMode.name
                )
            )
        }

    suspend fun updatePairSyncMode(
        pairId: Long,
        syncMode: SyncMode
    ) = withContext(Dispatchers.IO) {
        database.syncPairDao().updateSyncMode(pairId, syncMode.name)
    }

    suspend fun removePair(pairId: Long) = withContext(Dispatchers.IO) {
        database.syncConflictDao().deleteForPair(pairId)
        database.syncPairDao().delete(pairId)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        database.syncLogDao().clearAll()
    }

    suspend fun getAllSyncedFilesByPath(): Map<String, SyncedFile> = withContext(Dispatchers.IO) {
        database.syncedFileDao().getAll().associateBy { it.localPath }
    }
}
