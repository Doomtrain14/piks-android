package com.piks.android.data.upload

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class DeviceMediaFolder(
    val bucketId: String,
    val displayName: String,
    val relativePath: String,
    val itemCount: Int,
    val latestThumbUri: Uri?,
)

data class DeviceMediaEntry(
    val mediaStoreId: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val mediaType: String, // "photo" | "video"
    val fileSize: Long,
    val dateModifiedSec: Long,
    val bucketId: String,
)

class DeviceMediaScanner(private val context: Context) {

    fun listDeviceFolders(): List<DeviceMediaFolder> {
        val map = LinkedHashMap<String, MutableFolderAcc>()

        scanFoldersFromUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, map)
        scanFoldersFromUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, map)

        return map.values
            .map {
                DeviceMediaFolder(
                    bucketId = it.bucketId,
                    displayName = it.displayName,
                    relativePath = it.relativePath,
                    itemCount = it.count,
                    latestThumbUri = it.latestUri,
                )
            }
            .sortedWith(
                compareByDescending<DeviceMediaFolder> {
                    it.displayName.equals("Camera", ignoreCase = true)
                }.thenByDescending { it.itemCount },
            )
    }

    fun scanEnabledFolders(
        enabledBucketIds: Set<String>,
        includeVideos: Boolean,
        minDateAddedSec: Long? = null,
    ): List<DeviceMediaEntry> {
        if (enabledBucketIds.isEmpty()) return emptyList()
        val results = mutableListOf<DeviceMediaEntry>()
        results += queryEntries(
            contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = "photo",
            enabledBucketIds = enabledBucketIds,
            minDateAddedSec = minDateAddedSec,
        )
        if (includeVideos) {
            results += queryEntries(
                contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                mediaType = "video",
                enabledBucketIds = enabledBucketIds,
                minDateAddedSec = minDateAddedSec,
            )
        }
        return results.sortedByDescending { it.dateModifiedSec }
    }

    private fun scanFoldersFromUri(contentUri: Uri, acc: MutableMap<String, MutableFolderAcc>) {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.BUCKET_ID)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        try {
            context.contentResolver.query(
                contentUri,
                projection,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val bucketId = if (bucketCol >= 0 && !cursor.isNull(bucketCol)) {
                        cursor.getString(bucketCol)
                    } else {
                        continue
                    }
                    val displayName = if (nameCol >= 0 && !cursor.isNull(nameCol)) {
                        cursor.getString(nameCol)
                    } else {
                        "Unknown"
                    }
                    val relPath = if (relCol >= 0 && !cursor.isNull(relCol)) {
                        cursor.getString(relCol).trimEnd('/')
                    } else {
                        displayName
                    }
                    val entry = acc.getOrPut(bucketId) {
                        val thumbUri = if (idCol >= 0) {
                            ContentUris.withAppendedId(contentUri, cursor.getLong(idCol))
                        } else {
                            null
                        }
                        MutableFolderAcc(bucketId, displayName, relPath, 0, thumbUri)
                    }
                    entry.count += 1
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        }
    }

    private fun queryEntries(
        contentUri: Uri,
        mediaType: String,
        enabledBucketIds: Set<String>,
        minDateAddedSec: Long? = null,
    ): List<DeviceMediaEntry> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.BUCKET_ID,
        )
        val placeholders = enabledBucketIds.joinToString(",") { "?" }
        val pendingClause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            " AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            ""
        }
        val baseSelection = "${MediaStore.MediaColumns.BUCKET_ID} IN ($placeholders) AND ${MediaStore.MediaColumns.SIZE} > 0$pendingClause"
        val argsList = enabledBucketIds.toMutableList()
        val selection = if (minDateAddedSec != null && minDateAddedSec > 0L) {
            argsList.add(minDateAddedSec.toString())
            argsList.add(minDateAddedSec.toString())
            "$baseSelection AND (${MediaStore.MediaColumns.DATE_ADDED} >= ? OR ${MediaStore.MediaColumns.DATE_MODIFIED} >= ?)"
        } else {
            baseSelection
        }
        val args = argsList.toTypedArray()

        val list = mutableListOf<DeviceMediaEntry>()
        try {
            context.contentResolver.query(
                contentUri,
                projection,
                selection,
                args,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0 && !cursor.isNull(nameCol)) {
                        cursor.getString(nameCol)
                    } else {
                        "media_$id"
                    }
                    val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) {
                        cursor.getString(mimeCol)
                    } else {
                        MediaMetadataExtractor.guessMimeFromName(displayName)
                    }
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modSec = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    val bucketId = if (bucketCol >= 0 && !cursor.isNull(bucketCol)) cursor.getString(bucketCol) else ""
                    if (size <= 0L) continue

                    list += DeviceMediaEntry(
                        mediaStoreId = id,
                        uri = ContentUris.withAppendedId(contentUri, id),
                        displayName = displayName,
                        mimeType = mime,
                        mediaType = mediaType,
                        fileSize = size,
                        dateModifiedSec = modSec,
                        bucketId = bucketId,
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted
        }
        return list
    }

    private data class MutableFolderAcc(
        val bucketId: String,
        val displayName: String,
        val relativePath: String,
        var count: Int,
        val latestUri: Uri?,
    )
}
