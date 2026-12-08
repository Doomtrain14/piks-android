package com.piks.android.data.upload

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class CompressedMediaResult(
    val file: File,
    val mimeType: String,
    val displayName: String,
    val width: Int?,
    val height: Int?,
    val savedBytes: Long,
)

/**
 * Pure sizing/threshold rules for Storage Saver mode, separated for deterministic unit testing.
 */
object StorageSaverPolicy {
    const val MAX_PHOTO_PIXELS = 16_000_000L // 16 MP cap (similar to Google Photos Storage Saver)
    const val MAX_PHOTO_LONG_EDGE = 4096
    const val PHOTO_JPEG_QUALITY = 82
    const val MIN_SAVED_RATIO = 0.05 // Keep original if savings < 5%

    const val VIDEO_MAX_SHORT_SIDE = 1080
    const val VIDEO_SKIP_BITRATE_BPS = 6_500_000L // Skip transcoding if already <= 1080p & <= 6.5 Mbps
    const val VIDEO_SKIP_SIZE_BYTES = 12L * 1024L * 1024L

    fun computeTargetPhotoDimensions(
        width: Int,
        height: Int,
        maxPixels: Long = MAX_PHOTO_PIXELS,
        maxLongEdge: Int = MAX_PHOTO_LONG_EDGE,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return width to height
        var scale = 1.0
        val pixels = width.toLong() * height.toLong()
        if (pixels > maxPixels) {
            scale = minOf(scale, sqrt(maxPixels.toDouble() / pixels.toDouble()))
        }
        val longest = maxOf(width, height)
        if (longest > maxLongEdge) {
            scale = minOf(scale, maxLongEdge.toDouble() / longest.toDouble())
        }
        if (scale >= 0.999) return width to height
        val targetW = maxOf(1, (width * scale).roundToInt())
        val targetH = maxOf(1, (height * scale).roundToInt())
        return targetW to targetH
    }

    fun shouldTranscodeVideo(
        width: Int?,
        height: Int?,
        durationSec: Double?,
        fileSizeBytes: Long,
    ): Boolean {
        val shortSide = if (width != null && height != null) minOf(width, height) else 0
        if (shortSide > VIDEO_MAX_SHORT_SIDE) return true
        if (durationSec != null && durationSec > 0.5) {
            val avgBitrateBps = ((fileSizeBytes * 8.0) / durationSec).toLong()
            if (avgBitrateBps > VIDEO_SKIP_BITRATE_BPS) return true
        }
        return fileSizeBytes > VIDEO_SKIP_SIZE_BYTES && shortSide == 0
    }

    fun replaceExtension(filename: String, newExt: String): String {
        val cleanExt = newExt.trimStart('.')
        val dot = filename.lastIndexOf('.')
        return if (dot > 0) "${filename.substring(0, dot)}.$cleanExt" else "$filename.$cleanExt"
    }
}

/**
 * On-device Storage Saver compressor supporting both photos (16MP JPEG q82 with EXIF preservation)
 * and videos (Media3 Transformer hardware-accelerated 1080p H.264/AAC).
 * Always falls back cleanly to original if compressed output is not smaller.
 */
class MediaCompressor(private val context: Context) {

    private val workDir: File
        get() = File(context.cacheDir, "piks_compress").apply { mkdirs() }

    suspend fun compress(
        uri: Uri,
        mediaType: String,
        displayName: String,
        mimeType: String,
        originalSize: Long,
        onProgress: suspend (Int) -> Unit,
    ): CompressedMediaResult? {
        return if (mediaType == "video") {
            compressVideo(uri, displayName, originalSize, onProgress)
        } else {
            compressPhoto(uri, displayName, mimeType, originalSize, onProgress)
        }
    }

    private suspend fun compressPhoto(
        uri: Uri,
        displayName: String,
        mimeType: String,
        originalSize: Long,
        onProgress: suspend (Int) -> Unit,
    ): CompressedMediaResult? = withContext(Dispatchers.IO) {
        // Keep animated GIFs intact
        if (mimeType.equals("image/gif", ignoreCase = true) ||
            displayName.endsWith(".gif", ignoreCase = true)
        ) {
            return@withContext null
        }

        val resolver = context.contentResolver
        onProgress(10)

        var orientation = ExifInterface.ORIENTATION_NORMAL
        val exifSnapshot = HashMap<String, String>()
        try {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
                for (tag in PRESERVED_EXIF_TAGS) {
                    exif.getAttribute(tag)?.let { exifSnapshot[tag] = it }
                }
            }
        } catch (_: Exception) {
            // Optional EXIF
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val logicalW = if (rotated) bounds.outHeight else bounds.outWidth
        val logicalH = if (rotated) bounds.outWidth else bounds.outHeight
        val (targetW, targetH) = StorageSaverPolicy.computeTargetPhotoDimensions(logicalW, logicalH)

        var sampleSize = 1
        val decodeTargetLong = maxOf(targetW, targetH)
        val rawLong = maxOf(bounds.outWidth, bounds.outHeight)
        while (rawLong / (sampleSize * 2) >= decodeTargetLong) {
            sampleSize *= 2
        }

        onProgress(35)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return@withContext null

        var oriented: Bitmap? = null
        var scaled: Bitmap? = null
        val outFile = File(workDir, "${UUID.randomUUID()}.jpg")
        try {
            oriented = applyOrientation(decoded, orientation)
            onProgress(60)
            scaled = if (oriented.width > targetW || oriented.height > targetH) {
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
            } else {
                oriented
            }
            val finalW = scaled.width
            val finalH = scaled.height

            outFile.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, StorageSaverPolicy.PHOTO_JPEG_QUALITY, out)) {
                    outFile.delete()
                    return@withContext null
                }
            }
            onProgress(85)

            // Restore original EXIF tags onto the compressed JPEG (orientation is already baked upright)
            if (exifSnapshot.isNotEmpty()) {
                try {
                    val outExif = ExifInterface(outFile.absolutePath)
                    for ((tag, value) in exifSnapshot) {
                        outExif.setAttribute(tag, value)
                    }
                    outExif.setAttribute(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL.toString(),
                    )
                    outExif.saveAttributes()
                } catch (_: Exception) {
                }
            }

            val compressedSize = outFile.length()
            val savedBytes = originalSize - compressedSize
            if (compressedSize <= 0L ||
                savedBytes <= 0L ||
                savedBytes.toDouble() / originalSize.toDouble() < StorageSaverPolicy.MIN_SAVED_RATIO
            ) {
                outFile.delete()
                return@withContext null
            }

            onProgress(100)
            CompressedMediaResult(
                file = outFile,
                mimeType = "image/jpeg",
                displayName = StorageSaverPolicy.replaceExtension(displayName, "jpg"),
                width = finalW,
                height = finalH,
                savedBytes = savedBytes,
            )
        } catch (_: Exception) {
            outFile.delete()
            null
        } finally {
            if (scaled != null && scaled !== oriented) scaled.recycle()
            if (oriented != null && oriented !== decoded) oriented.recycle()
            decoded.recycle()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun compressVideo(
        uri: Uri,
        displayName: String,
        originalSize: Long,
        onProgress: suspend (Int) -> Unit,
    ): CompressedMediaResult? {
        var srcW: Int? = null
        var srcH: Int? = null
        var durationSec: Double? = null
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                srcW = if (rot == 90 || rot == 270) h else w
                srcH = if (rot == 90 || rot == 270) w else h
                durationSec = durMs?.let { it / 1000.0 }
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

        if (!StorageSaverPolicy.shouldTranscodeVideo(srcW, srcH, durationSec, originalSize)) {
            return null
        }

        val outFile = File(workDir, "${UUID.randomUUID()}.mp4")
        val completion = CompletableDeferred<Boolean>()

        // Media3 Transformer must be created, started, and polled on a Looper thread (Main)
        val resultOk = withContext(Dispatchers.Main) {
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            completion.complete(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            completion.complete(false)
                        }
                    },
                )
                .build()

            val videoEffects: List<Effect> = if (srcW != null && srcH != null && minOf(srcW!!, srcH!!) > StorageSaverPolicy.VIDEO_MAX_SHORT_SIDE) {
                val w = srcW!!
                val h = srcH!!
                val scale = StorageSaverPolicy.VIDEO_MAX_SHORT_SIDE.toDouble() / minOf(w, h).toDouble()
                // Round to even height as required by H.264 encoders
                val targetHeight = maxOf(2, ((h * scale).roundToInt() / 2) * 2)
                listOf(Presentation.createForHeight(targetHeight))
            } else {
                emptyList()
            }

            val editedItem = EditedMediaItem.Builder(ExoMediaItem.fromUri(uri))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val pollJob = launch {
                val holder = ProgressHolder()
                while (!completion.isCompleted) {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                    delay(400L)
                }
            }

            try {
                transformer.start(editedItem, outFile.absolutePath)
                completion.await()
            } catch (_: Exception) {
                try {
                    transformer.cancel()
                } catch (_: Exception) {
                }
                false
            } finally {
                pollJob.cancel()
            }
        }

        if (!resultOk || !outFile.exists()) {
            outFile.delete()
            return null
        }

        val compressedSize = outFile.length()
        val savedBytes = originalSize - compressedSize
        if (compressedSize <= 0L ||
            savedBytes <= 0L ||
            savedBytes.toDouble() / originalSize.toDouble() < StorageSaverPolicy.MIN_SAVED_RATIO
        ) {
            outFile.delete()
            return null
        }

        // Probe final compressed dimensions
        var finalW: Int? = srcW
        var finalH: Int? = srcH
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(outFile.absolutePath)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                finalW = if (rot == 90 || rot == 270) h else w
                finalH = if (rot == 90 || rot == 270) w else h
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }

        onProgress(100)
        return CompressedMediaResult(
            file = outFile,
            mimeType = "video/mp4",
            displayName = StorageSaverPolicy.replaceExtension(displayName, "mp4"),
            width = finalW,
            height = finalH,
            savedBytes = savedBytes,
        )
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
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

    companion object {
        private val PRESERVED_EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_LENS_MAKE,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
        )
    }
}
