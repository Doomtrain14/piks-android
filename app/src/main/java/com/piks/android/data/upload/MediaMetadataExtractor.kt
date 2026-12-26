package com.piks.android.data.upload

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.piks.android.data.api.MediaExifInfo
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ExtractedMediaInfo(
    val width: Int? = null,
    val height: Int? = null,
    val durationSec: Double? = null,
    val takenAtIso: String? = null,
    val exif: MediaExifInfo? = null,
    val thumbnailBytes: ByteArray? = null,
)

data class ResolvedUriMeta(
    val displayName: String,
    val mimeType: String,
    val mediaType: String, // "photo" | "video"
    val fileSize: Long,
)

object MediaMetadataExtractor {
    private val exifDateFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    fun resolveUriMeta(context: Context, uri: Uri): ResolvedUriMeta? {
        val resolver = context.contentResolver
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "upload_${System.currentTimeMillis()}"
        var fileSize = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) fileSize = c.getLong(sizeIdx)
            }
        }

        if (fileSize <= 0L) {
            try {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) fileSize = afd.length
                }
            } catch (_: Exception) {
                // Fall through
            }
        }

        val mimeType = resolveMediaMimeType(resolver.getType(uri), displayName)
        val mediaType = when {
            mimeType.startsWith("video/") -> "video"
            mimeType.startsWith("image/") -> "photo"
            else -> return null
        }
        return ResolvedUriMeta(
            displayName = displayName,
            mimeType = mimeType,
            mediaType = mediaType,
            fileSize = maxOf(0L, fileSize),
        )
    }

    /**
     * Resolves an image/video MIME type, falling back to filename extension when a share provider
     * returns null, wildcard mime types, or generic application/octet-stream.
     */
    fun resolveMediaMimeType(rawMime: String?, displayName: String): String {
        val normalized = rawMime?.trim()?.lowercase().orEmpty()
        if ((normalized.startsWith("image/") || normalized.startsWith("video/")) &&
            !normalized.endsWith("/*")
        ) {
            return normalized
        }
        val guessed = guessMimeFromName(displayName)
        if (guessed.startsWith("image/") || guessed.startsWith("video/")) {
            return guessed
        }
        return normalized.ifBlank { guessed }
    }

    fun extract(
        context: Context,
        uri: Uri,
        mediaType: String,
        generateThumbnail: Boolean,
        fallbackTimestampMs: Long = System.currentTimeMillis(),
    ): ExtractedMediaInfo {
        return if (mediaType == "video") {
            extractVideoInfo(context, uri, generateThumbnail, fallbackTimestampMs)
        } else {
            extractPhotoInfo(context, uri, generateThumbnail, fallbackTimestampMs)
        }
    }

    private fun extractPhotoInfo(
        context: Context,
        uri: Uri,
        generateThumbnail: Boolean,
        fallbackTimestampMs: Long,
    ): ExtractedMediaInfo {
        val resolver = context.contentResolver
        var width: Int? = null
        var height: Int? = null
        var orientation = ExifInterface.ORIENTATION_NORMAL
        var takenAtIso: String? = null
        var exifInfo: MediaExifInfo? = null

        try {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
                val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                if (w > 0 && h > 0) {
                    width = w
                    height = h
                }
                val dateOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                takenAtIso = parseExifDate(dateOriginal)

                val latLong = exif.latLong
                val isoStr = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                val info = MediaExifInfo(
                    cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim(),
                    cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim(),
                    lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim(),
                    focalLength = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                        .takeIf { it > 0 }?.let { "${"%.1f".format(it)}mm" },
                    aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                        .takeIf { it > 0 }?.let { "f/${"%.1f".format(it)}" },
                    iso = isoStr?.toIntOrNull(),
                    exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.trim(),
                    latitude = latLong?.getOrNull(0),
                    longitude = latLong?.getOrNull(1),
                    orientation = orientation,
                )
                if (info.cameraMake != null || info.cameraModel != null || info.iso != null || info.latitude != null) {
                    exifInfo = info
                }
            }
        } catch (_: Exception) {
            // EXIF optional
        }

        // Probe exact bounds via BitmapFactory
        try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    orientation == ExifInterface.ORIENTATION_TRANSVERSE
                width = if (rotated) opts.outHeight else opts.outWidth
                height = if (rotated) opts.outWidth else opts.outHeight
            }
        } catch (_: Exception) {
            // Ignore
        }

        val thumbBytes = if (generateThumbnail) {
            generatePhotoThumbnail(resolver, uri, orientation)
        } else {
            null
        }

        return ExtractedMediaInfo(
            width = width,
            height = height,
            takenAtIso = takenAtIso ?: Instant.ofEpochMilli(fallbackTimestampMs).toString(),
            exif = exifInfo,
            thumbnailBytes = thumbBytes,
        )
    }

    private fun generatePhotoThumbnail(
        resolver: ContentResolver,
        uri: Uri,
        orientation: Int,
        maxDimension: Int = 480,
    ): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / (sampleSize * 2) >= maxDimension) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val oriented = applyExifOrientation(decoded, orientation)
            val scaled = scaleDownBitmap(oriented, maxDimension)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            if (scaled !== oriented) scaled.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun extractVideoInfo(
        context: Context,
        uri: Uri,
        generateThumbnail: Boolean,
        fallbackTimestampMs: Long,
    ): ExtractedMediaInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val dateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)

            val finalW = if (rotation == 90 || rotation == 270) h else w
            val finalH = if (rotation == 90 || rotation == 270) w else h

            val thumbBytes = if (generateThumbnail) {
                val frame: Bitmap? = run {
                    var bmp: Bitmap? = null
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        bmp = try {
                            retriever.getScaledFrameAtTime(
                                1_000_000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                480,
                                480,
                            ) ?: retriever.getScaledFrameAtTime(
                                0L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                480,
                                480,
                            )
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    if (bmp == null) {
                        bmp = try {
                            retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.getFrameAtTime(0L)
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    if (bmp == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        bmp = try {
                            context.contentResolver.loadThumbnail(uri, Size(480, 480), null)
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    bmp
                }
                frame?.let {
                    val scaled = scaleDownBitmap(it, 480)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                    if (scaled !== it) scaled.recycle()
                    it.recycle()
                    baos.toByteArray()
                }
            } else {
                null
            }

            ExtractedMediaInfo(
                width = finalW,
                height = finalH,
                durationSec = durationMs?.let { it / 1000.0 },
                takenAtIso = parseVideoDate(dateStr) ?: Instant.ofEpochMilli(fallbackTimestampMs).toString(),
                thumbnailBytes = thumbBytes,
            )
        } catch (_: Exception) {
            ExtractedMediaInfo(
                takenAtIso = Instant.ofEpochMilli(fallbackTimestampMs).toString(),
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest.toFloat()
        val targetW = maxOf(1, (bitmap.width * ratio).toInt())
        val targetH = maxOf(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun parseExifDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val ldt = LocalDateTime.parse(raw.trim().take(19), exifDateFormatter)
            ldt.atZone(ZoneId.systemDefault()).toInstant().toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseVideoDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            Instant.parse(raw.trim()).toString()
        } catch (_: Exception) {
            // Android video metadata often uses yyyyMMdd'T'HHmmss.SSS'Z'
            try {
                val clean = raw.trim().replace(" ", "T")
                val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
                LocalDateTime.parse(clean.take(15), fmt).atZone(ZoneId.of("UTC")).toInstant().toString()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun guessMimeFromName(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "gif" -> "image/gif"
            "avif" -> "image/avif"
            "dng" -> "image/x-adobe-dng"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "3gp" -> "video/3gpp"
            else -> "application/octet-stream"
        }
    }
}
