package com.example.drivesyncfix

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.drivesyncfix.domain.SyncMode

@Entity(tableName = "synced_files", primaryKeys = ["localPath"])
data class SyncedFile(
    val localPath: String,
    val driveFileId: String,
    val driveFolderId: String,
    val size: Long,
    val lastModified: Long,
    val syncedAt: Long
)

@Dao
interface SyncedFileDao {
    @Query("SELECT * FROM synced_files WHERE localPath = :path LIMIT 1")
    fun findByPath(path: String): SyncedFile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(record: SyncedFile)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertAll(records: List<SyncedFile>)

    @Query("SELECT * FROM synced_files")
    fun getAll(): List<SyncedFile>

    @Query("DELETE FROM synced_files WHERE localPath = :path")
    fun delete(path: String)
}

/** One "sync this device folder with this Drive folder" mapping with configurable [syncMode]. */
@Entity(tableName = "sync_pairs")
data class SyncPair(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localPath: String,
    val localDisplayName: String,
    val driveFolderId: String,
    val driveFolderName: String,
    val syncMode: String = SyncMode.UPLOAD_ONLY.name
) {
    fun resolvedSyncMode(): SyncMode = SyncMode.fromStorageValue(syncMode)
}

@Dao
interface SyncPairDao {
    @Query("SELECT * FROM sync_pairs ORDER BY id")
    fun getAll(): List<SyncPair>

    @Query("SELECT * FROM sync_pairs ORDER BY id")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<SyncPair>>

    @Query("SELECT * FROM sync_pairs WHERE id = :id LIMIT 1")
    fun findById(id: Long): SyncPair?

    @Insert
    fun insert(pair: SyncPair): Long

    @Query("UPDATE sync_pairs SET syncMode = :syncMode WHERE id = :id")
    fun updateSyncMode(id: Long, syncMode: String)

    @Query("DELETE FROM sync_pairs WHERE id = :id")
    fun delete(id: Long)
}

@Database(
    entities = [SyncedFile::class, SyncPair::class, SyncLog::class, SyncConflict::class],
    version = 6,
    exportSchema = false
)
abstract class SyncDatabase : RoomDatabase() {
    abstract fun syncedFileDao(): SyncedFileDao
    abstract fun syncPairDao(): SyncPairDao
    abstract fun syncLogDao(): SyncLogDao
    abstract fun syncConflictDao(): SyncConflictDao

    companion object {
        @Volatile private var INSTANCE: SyncDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sync_pairs ADD COLUMN syncMode TEXT NOT NULL DEFAULT '${SyncMode.UPLOAD_ONLY.name}'"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_conflicts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `pairId` INTEGER NOT NULL,
                        `pairName` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `relativePath` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `driveFolderId` TEXT NOT NULL,
                        `localSize` INTEGER NOT NULL,
                        `localModifiedMs` INTEGER NOT NULL,
                        `remoteSize` INTEGER NOT NULL,
                        `remoteModifiedMs` INTEGER NOT NULL,
                        `defaultChoice` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `resolvedChoice` TEXT,
                        `detectedAt` INTEGER NOT NULL,
                        `resolvedAt` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: android.content.Context): SyncDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyncDatabase::class.java,
                    "drivesyncfix.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build().also { INSTANCE = it }
            }
    }
}
