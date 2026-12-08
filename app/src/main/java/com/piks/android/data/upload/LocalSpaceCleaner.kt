package com.piks.android.data.upload

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.piks.android.data.db.BackedUpMediaEntity
import com.piks.android.data.db.PiksDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ReclaimableLocalItem(
    val mediaStoreId: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val isVideo: Boolean,
)

data class LocalCleanupSummary(
    val photosDeleted: Int,
    val videosDeleted: Int,
    val bytesFreed: Long,
) {
    val totalDeleted: Int get() = photosDeleted + videosDeleted
}

data class LocalCleanupProgress(
    val processed: Int,
    val total: Int,
    val stage: String,
)

data class LocalCleanupScanResult(
    val items: List<ReclaimableLocalItem> = emptyList(),
    val photoCount: Int = 0,
    val videoCount: Int = 0,
    val totalBytes: Long = 0L,
)

/**
 * Scans MediaStore against Piks's backed_up_media ledger to find local device photos & videos
 * that are already safely uploaded to Piks and can be deleted from the phone to free up space.
 */
class LocalSpaceCleaner(
    private val context: Context,
    private val db: PiksDatabase,
) {
    suspend fun scanReclaimableMedia(): LocalCleanupScanResult = withContext(Dispatchers.IO) {
        val backedUp = db.backedUpMediaDao().getAllEntries()
        if (backedUp.isEmpty()) return@withContext LocalCleanupScanResult()

        val backedUpById = backedUp.associateBy { it.mediaStoreId }
        val found = mutableListOf<ReclaimableLocalItem>()

        scanCollection(
            contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            backedUpById = backedUpById,
            out = found,
        )
        scanCollection(
            contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            backedUpById = backedUpById,
            out = found,
        )

        val photos = found.count { !it.isVideo }
        val videos = found.count { it.isVideo }
        val bytes = found.sumOf { it.sizeBytes }
        LocalCleanupScanResult(
            items = found,
            photoCount = photos,
            videoCount = videos,
            totalBytes = bytes,
        )
    }

    /**
     * Direct delete fallback for Android 8–10 (API 26–29) with per-item progress reporting.
     * On Android 11+ (API 30+), callers use MediaStore.createDeleteRequest() via Activity Result launcher.
     */
    suspend fun deleteLegacy(
        items: List<ReclaimableLocalItem>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): LocalCleanupSummary = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return@withContext LocalCleanupSummary(0, 0, 0L)
        }
        var photosDeleted = 0
        var videosDeleted = 0
        var bytesFreed = 0L
        val resolver = context.contentResolver
        items.forEachIndexed { idx, item ->
            try {
                if (resolver.delete(item.uri, null, null) > 0) {
                    if (item.isVideo) videosDeleted += 1 else photosDeleted += 1
                    bytesFreed += item.sizeBytes
                }
            } catch (_: SecurityException) {
            }
            onProgress(idx + 1, items.size)
        }
        LocalCleanupSummary(
            photosDeleted = photosDeleted,
            videosDeleted = videosDeleted,
            bytesFreed = bytesFreed,
        )
    }

    private fun scanCollection(
        contentUri: Uri,
        isVideo: Boolean,
        backedUpById: Map<Long, BackedUpMediaEntity>,
        out: MutableList<ReclaimableLocalItem>,
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        try {
            context.contentResolver.query(
                contentUri,
                projection,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val record = backedUpById[id] ?: continue
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else record.fileSize
                    if (size <= 0L) continue
                    val dateModified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                    // Never delete a local file if it was modified in-place after its last recorded backup
                    if (record.fileSize > 0L && size != record.fileSize) continue
                    if (record.dateModifiedSec > 0L && dateModified > 0L && dateModified != record.dateModifiedSec) continue
                    val name = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else "media_$id"
                    out += ReclaimableLocalItem(
                        mediaStoreId = id,
                        uri = ContentUris.withAppendedId(contentUri, id),
                        displayName = name,
                        sizeBytes = size,
                        isVideo = isVideo,
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }
}
