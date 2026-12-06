package com.example.drivesyncfix

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.drivesyncfix.domain.ConflictResolutionChoice
import kotlinx.coroutines.flow.Flow

/**
 * Tracks detected Two-Way Sync conflicts so users are notified and can manually override
 * the default newest-modified-wins resolution.
 */
@Entity(tableName = "sync_conflicts")
data class SyncConflict(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pairId: Long,
    val pairName: String,
    val fileName: String,
    val relativePath: String,
    val localPath: String,
    val driveFileId: String,
    val driveFolderId: String,
    val localSize: Long,
    val localModifiedMs: Long,
    val remoteSize: Long,
    val remoteModifiedMs: Long,
    val defaultChoice: String,      // "KEEP_LOCAL" or "KEEP_REMOTE"
    val status: String = STATUS_PENDING,
    val resolvedChoice: String? = null,
    val detectedAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
) {
    fun defaultResolutionChoice(): ConflictResolutionChoice =
        ConflictResolutionChoice.fromStorageValue(defaultChoice)

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_RESOLVED = "RESOLVED"
    }
}

@Dao
interface SyncConflictDao {

    @Query("SELECT * FROM sync_conflicts WHERE status = 'PENDING' ORDER BY detectedAt DESC")
    fun observePending(): Flow<List<SyncConflict>>

    @Query("SELECT COUNT(*) FROM sync_conflicts WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_conflicts WHERE status = 'PENDING' ORDER BY detectedAt DESC")
    fun getPending(): List<SyncConflict>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id LIMIT 1")
    fun findById(id: Long): SyncConflict?

    @Query("SELECT * FROM sync_conflicts WHERE localPath = :localPath AND status = 'PENDING' LIMIT 1")
    fun findPendingByLocalPath(localPath: String): SyncConflict?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(conflict: SyncConflict): Long

    @Query(
        "UPDATE sync_conflicts SET localSize = :localSize, localModifiedMs = :localModifiedMs, " +
            "remoteSize = :remoteSize, remoteModifiedMs = :remoteModifiedMs, " +
            "driveFileId = :driveFileId, defaultChoice = :defaultChoice, detectedAt = :detectedAt " +
            "WHERE id = :id"
    )
    fun updatePendingSnapshot(
        id: Long,
        localSize: Long,
        localModifiedMs: Long,
        remoteSize: Long,
        remoteModifiedMs: Long,
        driveFileId: String,
        defaultChoice: String,
        detectedAt: Long
    )

    @Query(
        "UPDATE sync_conflicts SET status = 'RESOLVED', resolvedChoice = :choice, resolvedAt = :resolvedAt " +
            "WHERE id = :id"
    )
    fun markResolved(id: Long, choice: String, resolvedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM sync_conflicts WHERE pairId = :pairId")
    fun deleteForPair(pairId: Long)

    @Query("DELETE FROM sync_conflicts WHERE status = 'RESOLVED'")
    fun clearResolved()
}
