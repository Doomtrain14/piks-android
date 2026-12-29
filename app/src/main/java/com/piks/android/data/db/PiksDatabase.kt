package com.piks.android.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object UploadTaskStatus {
    const val QUEUED = "QUEUED"
    const val HASHING = "HASHING"
    const val COMPRESSING = "COMPRESSING"
    const val ENCRYPTING = "ENCRYPTING"
    const val UPLOADING = "UPLOADING"
    const val PAUSED_VAULT_LOCKED = "PAUSED_VAULT_LOCKED"
    const val DONE = "DONE"
    const val DUPLICATE = "DUPLICATE"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"

    fun isFinished(status: String): Boolean =
        status == DONE || status == DUPLICATE || status == CANCELLED
}

/**
 * Pure upload queue display ordering:
 * keeps uploading, queued, paused, and failed tasks in their existing order at the top,
 * while moving finished items (DONE / DUPLICATE / CANCELLED) to the bottom.
 */
object UploadQueueOrdering {
    fun sortForDisplay(tasks: List<UploadTaskEntity>): List<UploadTaskEntity> {
        val activeOrPending = ArrayList<UploadTaskEntity>(tasks.size)
        val finished = ArrayList<UploadTaskEntity>()
        for (task in tasks) {
            if (UploadTaskStatus.isFinished(task.status)) {
                finished.add(task)
            } else {
                activeOrPending.add(task)
            }
        }
        return activeOrPending + finished
    }
}

object UploadOrigin {
    const val MANUAL = "MANUAL"
    const val AUTO_BACKUP = "AUTO_BACKUP"
    const val SHARE = "SHARE"
}

@Entity(tableName = "upload_queue")
data class UploadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: String, // "photo" | "video"
    val fileSize: Long,
    val mediaStoreId: Long? = null,
    val dateModifiedSec: Long = 0L,
    val encrypt: Boolean = false,
    val compress: Boolean = false,
    val albumId: String? = null,
    val origin: String = UploadOrigin.MANUAL,
    val status: String = UploadTaskStatus.QUEUED,
    val progress: Int = 0,
    val serverUploadId: String? = null,
    val uploadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val contentHash: String? = null,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val isLocalCacheCopy: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "backed_up_media")
data class BackedUpMediaEntity(
    @PrimaryKey val mediaStoreId: Long,
    val contentHash: String,
    val serverMediaId: String? = null,
    val fileSize: Long,
    val dateModifiedSec: Long,
    val backedUpAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "backup_folders")
data class BackupFolderEntity(
    @PrimaryKey val bucketId: String,
    val displayName: String,
    val relativePath: String,
    val enabled: Boolean = true,
)

@Entity(tableName = "media_upload_meta")
data class MediaUploadMetaEntity(
    @PrimaryKey val serverMediaId: String,
    val uploadQuality: String, // "original" | "storage_saver"
    val originalSizeBytes: Long,
    val uploadedSizeBytes: Long,
    val recordedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_favorites")
data class LocalFavoriteEntity(
    @PrimaryKey val mediaStoreId: Long,
    val addedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "search_index")
data class LocalSearchIndexEntity(
    @PrimaryKey val mediaId: String,
    val modelId: String,
    val embeddingInt8: ByteArray? = null,
    val ocrText: String = "",
    val updatedAt: String = "",
    val syncedToServer: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LocalSearchIndexEntity) return false
        return mediaId == other.mediaId &&
            modelId == other.modelId &&
            embeddingInt8.contentEquals(other.embeddingInt8) &&
            ocrText == other.ocrText &&
            updatedAt == other.updatedAt &&
            syncedToServer == other.syncedToServer
    }

    override fun hashCode(): Int {
        var r = mediaId.hashCode()
        r = 31 * r + modelId.hashCode()
        r = 31 * r + (embeddingInt8?.contentHashCode() ?: 0)
        r = 31 * r + ocrText.hashCode()
        r = 31 * r + updatedAt.hashCode()
        r = 31 * r + syncedToServer.hashCode()
        return r
    }
}

@Dao
interface UploadQueueDao {
    @Query(
        """
        SELECT * FROM upload_queue
        ORDER BY
            CASE WHEN status IN ('DONE', 'DUPLICATE', 'CANCELLED') THEN 1 ELSE 0 END ASC,
            CASE WHEN status IN ('DONE', 'DUPLICATE', 'CANCELLED') THEN updatedAtMs ELSE createdAtMs END DESC,
            id ASC
        LIMIT 200
        """,
    )
    fun observeAll(): Flow<List<UploadTaskEntity>>

    @Query("SELECT COUNT(*) FROM upload_queue WHERE status IN ('QUEUED', 'HASHING', 'COMPRESSING', 'ENCRYPTING', 'UPLOADING')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM upload_queue WHERE status IN ('QUEUED', 'HASHING', 'COMPRESSING', 'ENCRYPTING', 'UPLOADING') ORDER BY CASE WHEN origin = 'MANUAL' OR origin = 'SHARE' THEN 0 ELSE 1 END, createdAtMs ASC")
    suspend fun getRunnableTasks(): List<UploadTaskEntity>

    @Query("SELECT * FROM upload_queue WHERE id = :id")
    suspend fun getById(id: Long): UploadTaskEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM upload_queue WHERE mediaStoreId = :mediaStoreId AND status IN ('QUEUED', 'HASHING', 'COMPRESSING', 'ENCRYPTING', 'UPLOADING', 'PAUSED_VAULT_LOCKED'))")
    suspend fun isMediaStoreIdQueued(mediaStoreId: Long): Boolean

    @Query("SELECT DISTINCT mediaStoreId FROM upload_queue WHERE mediaStoreId IS NOT NULL AND status IN ('QUEUED', 'HASHING', 'COMPRESSING', 'ENCRYPTING', 'UPLOADING', 'PAUSED_VAULT_LOCKED')")
    fun observeActiveMediaStoreIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: UploadTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<UploadTaskEntity>)

    @Query(
        """
        UPDATE upload_queue
        SET status = :status,
            progress = :progress,
            uploadedBytes = :uploadedBytes,
            totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END,
            serverUploadId = COALESCE(:serverUploadId, serverUploadId),
            contentHash = COALESCE(:contentHash, contentHash),
            errorMessage = :errorMessage,
            updatedAtMs = :updatedAtMs
        WHERE id = :id
        """,
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        progress: Int,
        uploadedBytes: Long = 0L,
        totalBytes: Long = 0L,
        serverUploadId: String? = null,
        contentHash: String? = null,
        errorMessage: String? = null,
        updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE upload_queue SET status = 'QUEUED', errorMessage = NULL, retryCount = retryCount + 1, updatedAtMs = :now WHERE status IN ('FAILED', 'PAUSED_VAULT_LOCKED')")
    suspend fun requeueFailedAndPaused(now: Long = System.currentTimeMillis()): Int

    @Query("UPDATE upload_queue SET status = 'QUEUED', errorMessage = NULL, retryCount = retryCount + 1, updatedAtMs = :now WHERE id = :id")
    suspend fun retryTask(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE upload_queue SET status = 'QUEUED', errorMessage = NULL, updatedAtMs = :now WHERE status = 'PAUSED_VAULT_LOCKED'")
    suspend fun resumeVaultPaused(now: Long = System.currentTimeMillis()): Int

    @Query("UPDATE upload_queue SET status = 'CANCELLED', updatedAtMs = :now WHERE id = :id")
    suspend fun cancelTask(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM upload_queue WHERE status IN ('DONE', 'DUPLICATE', 'CANCELLED')")
    suspend fun clearCompleted()

    @Query("DELETE FROM upload_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM upload_queue")
    suspend fun clearAll()
}

@Dao
interface BackedUpMediaDao {
    @Query("SELECT mediaStoreId FROM backed_up_media")
    suspend fun getAllBackedUpIds(): List<Long>

    @Query("SELECT mediaStoreId FROM backed_up_media")
    fun observeAllBackedUpIds(): Flow<List<Long>>

    @Query("SELECT * FROM backed_up_media")
    suspend fun getAllEntries(): List<BackedUpMediaEntity>

    @Query("SELECT COUNT(*) FROM backed_up_media")
    fun observeBackedUpCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: BackedUpMediaEntity)

    @Query("DELETE FROM backed_up_media WHERE serverMediaId IN (:serverMediaIds)")
    suspend fun deleteByServerMediaIds(serverMediaIds: List<String>)

    @Query("DELETE FROM backed_up_media WHERE mediaStoreId IN (:mediaStoreIds)")
    suspend fun deleteByMediaStoreIds(mediaStoreIds: List<Long>)

    @Query("DELETE FROM backed_up_media")
    suspend fun clearAll()
}

@Dao
interface BackupFolderDao {
    @Query("SELECT * FROM backup_folders ORDER BY displayName ASC")
    fun observeAll(): Flow<List<BackupFolderEntity>>

    @Query("SELECT bucketId FROM backup_folders WHERE enabled = 1")
    suspend fun getEnabledBucketIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: BackupFolderEntity)

    @Query("DELETE FROM backup_folders WHERE bucketId = :bucketId")
    suspend fun delete(bucketId: String)

    @Query("DELETE FROM backup_folders")
    suspend fun clearAll()
}

@Dao
interface MediaUploadMetaDao {
    @Query("SELECT * FROM media_upload_meta WHERE serverMediaId = :serverMediaId LIMIT 1")
    suspend fun getByServerMediaId(serverMediaId: String): MediaUploadMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: MediaUploadMetaEntity)

    @Query("DELETE FROM media_upload_meta")
    suspend fun clearAll()
}

@Dao
interface LocalFavoriteDao {
    @Query("SELECT mediaStoreId FROM local_favorites")
    fun observeAllIds(): Flow<List<Long>>

    @Query("SELECT mediaStoreId FROM local_favorites")
    suspend fun getAllIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalFavoriteEntity)

    @Query("DELETE FROM local_favorites WHERE mediaStoreId = :mediaStoreId")
    suspend fun delete(mediaStoreId: Long)

    @Query("DELETE FROM local_favorites")
    suspend fun clearAll()
}

@Dao
interface SearchIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LocalSearchIndexEntity)

    @Query("SELECT * FROM search_index")
    suspend fun getAll(): List<LocalSearchIndexEntity>

    @Query("SELECT mediaId FROM search_index WHERE modelId = :modelId AND embeddingInt8 IS NOT NULL")
    suspend fun getIndexedMediaIdsForModel(modelId: String): List<String>

    @Query("SELECT COUNT(*) FROM search_index")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM search_index WHERE modelId = :modelId AND embeddingInt8 IS NOT NULL")
    suspend fun countWithEmbeddings(modelId: String): Int

    @Query(
        """
        SELECT COALESCE(SUM(
            LENGTH(CAST(mediaId AS BLOB)) +
            LENGTH(CAST(modelId AS BLOB)) +
            COALESCE(LENGTH(embeddingInt8), 0) +
            LENGTH(CAST(ocrText AS BLOB)) +
            LENGTH(CAST(updatedAt AS BLOB)) +
            64
        ), 0) FROM search_index
        """,
    )
    suspend fun estimatedSizeBytes(): Long

    @Query("DELETE FROM search_index WHERE mediaId IN (SELECT mediaId FROM search_index ORDER BY updatedAt ASC LIMIT :limit)")
    suspend fun deleteOldest(limit: Int = 50): Int

    @Query("SELECT COUNT(*) FROM search_index")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM search_index WHERE syncedToServer = 0 LIMIT :limit")
    suspend fun getUnsynced(limit: Int = 50): List<LocalSearchIndexEntity>

    @Query("UPDATE search_index SET syncedToServer = 1 WHERE mediaId IN (:mediaIds)")
    suspend fun markSynced(mediaIds: List<String>)

    @Query("DELETE FROM search_index WHERE mediaId IN (:mediaIds)")
    suspend fun deleteByMediaIds(mediaIds: List<String>)

    @Query("DELETE FROM search_index")
    suspend fun clearAll()
}

@Database(
    entities = [
        UploadTaskEntity::class,
        BackedUpMediaEntity::class,
        BackupFolderEntity::class,
        MediaUploadMetaEntity::class,
        LocalFavoriteEntity::class,
        LocalSearchIndexEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class PiksDatabase : RoomDatabase() {
    abstract fun uploadQueueDao(): UploadQueueDao
    abstract fun backedUpMediaDao(): BackedUpMediaDao
    abstract fun backupFolderDao(): BackupFolderDao
    abstract fun mediaUploadMetaDao(): MediaUploadMetaDao
    abstract fun localFavoriteDao(): LocalFavoriteDao
    abstract fun searchIndexDao(): SearchIndexDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE upload_queue ADD COLUMN compress INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS media_upload_meta (
                        serverMediaId TEXT NOT NULL PRIMARY KEY,
                        uploadQuality TEXT NOT NULL,
                        originalSizeBytes INTEGER NOT NULL,
                        uploadedSizeBytes INTEGER NOT NULL,
                        recordedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_favorites (
                        mediaStoreId INTEGER NOT NULL PRIMARY KEY,
                        addedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS search_index (
                        mediaId TEXT NOT NULL PRIMARY KEY,
                        modelId TEXT NOT NULL,
                        embeddingInt8 BLOB,
                        ocrText TEXT NOT NULL DEFAULT '',
                        updatedAt TEXT NOT NULL DEFAULT '',
                        syncedToServer INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent(),
                )
            }
        }

        fun build(context: Context): PiksDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                PiksDatabase::class.java,
                "piks_android.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .fallbackToDestructiveMigration()
                .build()
    }
}
