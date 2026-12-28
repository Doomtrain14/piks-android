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
    val durationSec: Double? = null,
)

class DeviceMediaScanner(private val context: Context) {

    fun listDeviceFolders(extraFavoriteIds: Set<Long> = emptySet()): List<DeviceMediaFolder> {
        val map = LinkedHashMap<String, MutableFolderAcc>()

        scanFoldersFromUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, map)
        scanFoldersFromUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, map)

        val folders = map.values
            .map {
                DeviceMediaFolder(
                    bucketId = it.bucketId,
                    displayName = it.displayName,
                    relativePath = it.relativePath,
                    itemCount = it.count,
                    latestThumbUri = it.latestUri,
                )
            }
            .toMutableList()

        // Virtual Favorites album combining:
        // 1) Piks in-app local device favorites (works on every Android phone regardless of OEM/Google Gallery)
        // 2) Any device folder named "Favorites" (e.g., Google Gallery Copy/Move to Favorites folder)
        // 3) Android 11+ MediaStore IS_FAVORITE = 1 (for OEM galleries that write system favorites)
        val fav = queryFavoritesFolderSummary(extraFavoriteIds)
        folders.add(fav)

        return folders.sortedWith(
            compareByDescending<DeviceMediaFolder> {
                it.displayName.equals("Camera", ignoreCase = true)
            }.thenByDescending {
                it.bucketId == FAVORITES_BUCKET_ID
            }.thenByDescending { it.itemCount },
        )
    }

    fun listMediaInFolder(
        bucketId: String,
        includeVideos: Boolean = true,
        extraFavoriteIds: Set<Long> = emptySet(),
    ): List<DeviceMediaEntry> {
        return scanEnabledFolders(
            enabledBucketIds = setOf(bucketId),
            includeVideos = includeVideos,
            minDateAddedSec = null,
            extraFavoriteIds = extraFavoriteIds,
        )
    }

    fun listMediaStoreIdsByFolder(extraFavoriteIds: Set<Long> = emptySet()): Map<String, Set<Long>> {
        val result = HashMap<String, MutableSet<Long>>()
        collectIdsByBucket(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, result)
        collectIdsByBucket(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, result)
        val favIds = HashSet<Long>(extraFavoriteIds)
        collectNamedFavoritesFolderIds(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, favIds)
        collectNamedFavoritesFolderIds(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, favIds)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            collectFavoriteIds(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, favIds)
            collectFavoriteIds(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, favIds)
        }
        result[FAVORITES_BUCKET_ID] = favIds
        return result
    }

    fun scanEnabledFolders(
        enabledBucketIds: Set<String>,
        includeVideos: Boolean,
        minDateAddedSec: Long? = null,
        extraFavoriteIds: Set<Long> = emptySet(),
    ): List<DeviceMediaEntry> {
        if (enabledBucketIds.isEmpty()) return emptyList()
        val includeFavorites = FAVORITES_BUCKET_ID in enabledBucketIds
        val regularBuckets = enabledBucketIds.filterTo(LinkedHashSet()) { it != FAVORITES_BUCKET_ID }

        val dedup = LinkedHashMap<Long, DeviceMediaEntry>()
        if (regularBuckets.isNotEmpty()) {
            for (entry in queryEntries(
                contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaType = "photo",
                enabledBucketIds = regularBuckets,
                minDateAddedSec = minDateAddedSec,
            )) {
                dedup.putIfAbsent(entry.mediaStoreId, entry)
            }
            if (includeVideos) {
                for (entry in queryEntries(
                    contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    mediaType = "video",
                    enabledBucketIds = regularBuckets,
                    minDateAddedSec = minDateAddedSec,
                )) {
                    dedup.putIfAbsent(entry.mediaStoreId, entry)
                }
            }
        }

        if (includeFavorites) {
            // Source 1: Piks in-app local device favorites (universal across all Android phones)
            if (extraFavoriteIds.isNotEmpty()) {
                for (entry in queryEntriesByIds(
                    contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaType = "photo",
                    ids = extraFavoriteIds,
                )) {
                    dedup.putIfAbsent(entry.mediaStoreId, entry)
                }
                if (includeVideos) {
                    for (entry in queryEntriesByIds(
                        contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaType = "video",
                        ids = extraFavoriteIds,
                    )) {
                        dedup.putIfAbsent(entry.mediaStoreId, entry)
                    }
                }
            }
            // Source 2: Any physical folder named "Favorites" / "Starred" (never restricted by minDateAddedSec)
            for (entry in queryNamedFavoritesFolderEntries(
                contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaType = "photo",
            )) {
                dedup.putIfAbsent(entry.mediaStoreId, entry)
            }
            if (includeVideos) {
                for (entry in queryNamedFavoritesFolderEntries(
                    contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    mediaType = "video",
                )) {
                    dedup.putIfAbsent(entry.mediaStoreId, entry)
                }
            }
            // Source 3: Android 11+ MediaStore IS_FAVORITE != 0 across Images, Video & unified Files tables
            // Never filtered by minDateAddedSec because starring an existing older photo does NOT change DATE_ADDED / DATE_MODIFIED!
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                for (entry in queryFavoriteEntries(
                    contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaType = "photo",
                )) {
                    dedup.putIfAbsent(entry.mediaStoreId, entry)
                }
                if (includeVideos) {
                    for (entry in queryFavoriteEntries(
                        contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaType = "video",
                    )) {
                        dedup.putIfAbsent(entry.mediaStoreId, entry)
                    }
                }
                for (entry in queryUnifiedFilesFavoriteEntries(includeVideos = includeVideos)) {
                    dedup.putIfAbsent(entry.mediaStoreId, entry)
                }
            }
        }

        return dedup.values.sortedByDescending { it.dateModifiedSec }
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
        return executeEntryQuery(contentUri, mediaType, selection, argsList.toTypedArray(), overrideBucketId = null)
    }

    private fun queryFavoriteEntries(
        contentUri: Uri,
        mediaType: String,
    ): List<DeviceMediaEntry> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val selection = "${MediaStore.MediaColumns.IS_FAVORITE} != 0 AND ${MediaStore.MediaColumns.SIZE} > 0 AND (${MediaStore.MediaColumns.IS_PENDING} = 0 OR ${MediaStore.MediaColumns.IS_PENDING} IS NULL) AND (${MediaStore.MediaColumns.IS_TRASHED} = 0 OR ${MediaStore.MediaColumns.IS_TRASHED} IS NULL)"
        return executeEntryQuery(
            contentUri = contentUri,
            mediaType = mediaType,
            selection = selection,
            args = null,
            overrideBucketId = FAVORITES_BUCKET_ID,
        )
    }

    private fun queryUnifiedFilesFavoriteEntries(includeVideos: Boolean): List<DeviceMediaEntry> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val filesUri = MediaStore.Files.getContentUri("external")
        val mediaTypeClause = if (includeVideos) {
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        } else {
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"
        }
        val selection = "$mediaTypeClause AND ${MediaStore.MediaColumns.IS_FAVORITE} != 0 AND ${MediaStore.MediaColumns.SIZE} > 0 AND (${MediaStore.MediaColumns.IS_PENDING} = 0 OR ${MediaStore.MediaColumns.IS_PENDING} IS NULL) AND (${MediaStore.MediaColumns.IS_TRASHED} = 0 OR ${MediaStore.MediaColumns.IS_TRASHED} IS NULL)"
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val out = mutableListOf<DeviceMediaEntry>()
        try {
            context.contentResolver.query(
                filesUri,
                projection,
                selection,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val mtCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    if (idCol < 0 || mtCol < 0) continue
                    val id = cursor.getLong(idCol)
                    val mt = cursor.getInt(mtCol)
                    val isVideo = mt == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val contentUri = if (isVideo) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val displayName = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else "media_$id"
                    val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else MediaMetadataExtractor.guessMimeFromName(displayName)
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modSec = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    if (size <= 0L) continue
                    out += DeviceMediaEntry(
                        mediaStoreId = id,
                        uri = ContentUris.withAppendedId(contentUri, id),
                        displayName = displayName,
                        mimeType = mime,
                        mediaType = if (isVideo) "video" else "photo",
                        fileSize = size,
                        dateModifiedSec = modSec,
                        bucketId = FAVORITES_BUCKET_ID,
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        return out
    }

    private fun executeEntryQuery(
        contentUri: Uri,
        mediaType: String,
        selection: String,
        args: Array<String>?,
        overrideBucketId: String?,
    ): List<DeviceMediaEntry> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.BUCKET_ID)
            if (mediaType == "video") {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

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
                val durCol = if (mediaType == "video") cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1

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
                    val bucketId = overrideBucketId
                        ?: if (bucketCol >= 0 && !cursor.isNull(bucketCol)) cursor.getString(bucketCol) else ""
                    val durationSec = if (durCol >= 0 && !cursor.isNull(durCol)) {
                        cursor.getLong(durCol).takeIf { it > 0L }?.div(1000.0)
                    } else {
                        null
                    }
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
                        durationSec = durationSec,
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted
        }
        return list
    }

    private fun queryEntriesByIds(
        contentUri: Uri,
        mediaType: String,
        ids: Set<Long>,
    ): List<DeviceMediaEntry> {
        if (ids.isEmpty()) return emptyList()
        val pendingClause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            " AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            ""
        }
        val out = mutableListOf<DeviceMediaEntry>()
        ids.chunked(200).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val selection = "${MediaStore.MediaColumns._ID} IN ($placeholders) AND ${MediaStore.MediaColumns.SIZE} > 0$pendingClause"
            val args = chunk.map { it.toString() }.toTypedArray()
            out += executeEntryQuery(
                contentUri = contentUri,
                mediaType = mediaType,
                selection = selection,
                args = args,
                overrideBucketId = FAVORITES_BUCKET_ID,
            )
        }
        return out
    }

    private fun queryNamedFavoritesFolderEntries(
        contentUri: Uri,
        mediaType: String,
    ): List<DeviceMediaEntry> {
        val pendingClause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            " AND (${MediaStore.MediaColumns.IS_PENDING} = 0 OR ${MediaStore.MediaColumns.IS_PENDING} IS NULL)"
        } else {
            ""
        }
        val selection = "(LOWER(${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}) LIKE ? OR LOWER(${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}) LIKE ?) AND ${MediaStore.MediaColumns.SIZE} > 0$pendingClause"
        return executeEntryQuery(
            contentUri = contentUri,
            mediaType = mediaType,
            selection = selection,
            args = arrayOf("%favorite%", "%starred%"),
            overrideBucketId = FAVORITES_BUCKET_ID,
        )
    }

    private fun queryFavoritesFolderSummary(extraFavoriteIds: Set<Long>): DeviceMediaFolder {
        val allEntries = scanEnabledFolders(
            enabledBucketIds = setOf(FAVORITES_BUCKET_ID),
            includeVideos = true,
            minDateAddedSec = null,
            extraFavoriteIds = extraFavoriteIds,
        )
        return DeviceMediaFolder(
            bucketId = FAVORITES_BUCKET_ID,
            displayName = "Favorites",
            relativePath = "Starred in Piks · Device Favorites",
            itemCount = allEntries.size,
            latestThumbUri = allEntries.firstOrNull()?.uri,
        )
    }

    private fun collectNamedFavoritesFolderIds(contentUri: Uri, acc: MutableSet<Long>) {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "(LOWER(${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}) LIKE ? OR LOWER(${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}) LIKE ?) AND ${MediaStore.MediaColumns.SIZE} > 0"
        try {
            context.contentResolver.query(contentUri, projection, selection, arrayOf("%favorite%", "%starred%"), null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    if (idCol >= 0) acc.add(cursor.getLong(idCol))
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun collectIdsByBucket(contentUri: Uri, acc: MutableMap<String, MutableSet<Long>>) {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.BUCKET_ID)
        try {
            context.contentResolver.query(
                contentUri,
                projection,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                while (cursor.moveToNext()) {
                    if (idCol < 0 || bucketCol < 0 || cursor.isNull(bucketCol)) continue
                    val bId = cursor.getString(bucketCol)
                    acc.getOrPut(bId) { HashSet() }.add(cursor.getLong(idCol))
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun collectFavoriteIds(contentUri: Uri, acc: MutableSet<Long>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.IS_FAVORITE} != 0 AND ${MediaStore.MediaColumns.SIZE} > 0 AND (${MediaStore.MediaColumns.IS_PENDING} = 0 OR ${MediaStore.MediaColumns.IS_PENDING} IS NULL) AND (${MediaStore.MediaColumns.IS_TRASHED} = 0 OR ${MediaStore.MediaColumns.IS_TRASHED} IS NULL)"
        try {
            context.contentResolver.query(contentUri, projection, selection, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    if (idCol >= 0) acc.add(cursor.getLong(idCol))
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private data class MutableFolderAcc(
        val bucketId: String,
        val displayName: String,
        val relativePath: String,
        var count: Int,
        val latestUri: Uri?,
    )

    companion object {
        const val FAVORITES_BUCKET_ID = "__piks_favorites__"
    }
}
