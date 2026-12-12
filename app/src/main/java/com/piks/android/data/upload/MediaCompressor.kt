package com.piks.android.data.upload

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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
    const val VIDEO_TARGET_BITRATE_1080P_BPS = 5_500_000 // ~5.5 Mbps H.264 — sharp 1080p & 4x faster to stream
    const val VIDEO_TARGET_BITRATE_720P_BPS = 3_500_000
    const val VIDEO_TARGET_BITRATE_SD_BPS = 2_000_000
    const val VIDEO_STALL_TIMEOUT_MS = 30_000L // Cancel & fall back to original if codec stalls for 30s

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

    fun computeTargetVideoDimensions(rawWidth: Int, rawHeight: Int): Pair<Int, Int> {
        if (rawWidth <= 0 || rawHeight <= 0) return rawWidth to rawHeight
        val shortSide = minOf(rawWidth, rawHeight)
        if (shortSide <= VIDEO_MAX_SHORT_SIDE) return rawWidth to rawHeight
        val scale = VIDEO_MAX_SHORT_SIDE.toDouble() / shortSide.toDouble()
        val targetW = maxOf(2, ((rawWidth * scale).roundToInt() / 2) * 2)
        val targetH = maxOf(2, ((rawHeight * scale).roundToInt() / 2) * 2)
        return targetW to targetH
    }

    fun computeTargetVideoBitrateBps(width: Int?, height: Int?): Int {
        val effectiveShortSide = if (width != null && height != null && width > 0 && height > 0) {
            minOf(minOf(width, height), VIDEO_MAX_SHORT_SIDE)
        } else {
            VIDEO_MAX_SHORT_SIDE
        }
        return when {
            effectiveShortSide >= 900 -> VIDEO_TARGET_BITRATE_1080P_BPS
            effectiveShortSide >= 600 -> VIDEO_TARGET_BITRATE_720P_BPS
            else -> VIDEO_TARGET_BITRATE_SD_BPS
        }
    }

    fun computeVideoMaxTimeoutMs(durationSec: Double?): Long {
        val dur = (durationSec ?: 60.0).coerceAtLeast(10.0)
        return (dur * 3_500.0).toLong().coerceIn(90_000L, 10 * 60_000L)
    }

    fun replaceExtension(filename: String, newExt: String): String {
        val cleanExt = newExt.trimStart('.')
        val dot = filename.lastIndexOf('.')
        return if (dot > 0) "${filename.substring(0, dot)}.$cleanExt" else "$filename.$cleanExt"
    }
}

/**
 * On-device Storage Saver compressor:
 * - Photos: Single-pass Android 9+ ImageDecoder (16MP JPEG q82 with EXIF preservation, 1/3 peak RAM)
 * - Videos: Hardware-accelerated Media3 Transformer on a dedicated background HandlerThread (never Main),
 *   correct portrait/landscape short-side scaling (1080p), explicit ~5.5 Mbps H.264 bitrate cap,
 *   safe HDR-to-SDR tone mapping, free-space guard, and 30s progress-stall watchdog.
 * Always falls back cleanly to original on error, OOM, stall, or <5% savings.
 */
class MediaCompressor(private val context: Context) {

    private val workDir: File
        get() = File(context.cacheDir, "piks_compress").apply { mkdirs() }

    private fun pruneStaleTempFiles() {
        try {
            val cutoff = System.currentTimeMillis() - 2 * 60 * 60_000L
            workDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun compress(
        uri: Uri,
        mediaType: String,
        displayName: String,
        mimeType: String,
        originalSize: Long,
        onProgress: suspend (Int) -> Unit,
    ): CompressedMediaResult? {
        pruneStaleTempFiles()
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
        } catch (_: Throwable) {
            // Optional EXIF
        }

        val outFile = File(workDir, "${UUID.randomUUID()}.jpg")
        var finalBitmap: Bitmap? = null
        try {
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
            onProgress(35)

            // Android 9+ single-pass ImageDecoder: decodes, EXIF-orients, and scales in ONE allocation
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                finalBitmap = try {
                    val source = ImageDecoder.createSource(resolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val (tw, th) = StorageSaverPolicy.computeTargetPhotoDimensions(
                            info.size.width,
                            info.size.height,
                        )
                        if (tw < info.size.width || th < info.size.height) {
                            decoder.setTargetSize(tw, th)
                        }
                    }
                } catch (_: Throwable) {
                    null
                }
            }

            // API 26–27 / fallback path
            if (finalBitmap == null) {
                var sampleSize = 1
                val decodeTargetLong = maxOf(targetW, targetH)
                val rawLong = maxOf(bounds.outWidth, bounds.outHeight)
                while (rawLong / (sampleSize * 2) >= decodeTargetLong) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext null

                var oriented: Bitmap? = null
                try {
                    oriented = applyOrientation(decoded, orientation)
                    val scaled = if (oriented.width > targetW || oriented.height > targetH) {
                        Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                    } else {
                        oriented
                    }
                    if (oriented !== decoded && scaled !== oriented) oriented.recycle()
                    if (scaled !== decoded) decoded.recycle()
                    finalBitmap = scaled
                } catch (t: Throwable) {
                    if (oriented != null && oriented !== decoded) oriented.recycle()
                    decoded.recycle()
                    throw t
                }
            }

            val bmp = finalBitmap ?: return@withContext null
            onProgress(65)
            val finalW = bmp.width
            val finalH = bmp.height

            outFile.outputStream().use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, StorageSaverPolicy.PHOTO_JPEG_QUALITY, out)) {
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
                } catch (_: Throwable) {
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
        } catch (e: CancellationException) {
            outFile.delete()
            throw e
        } catch (_: Throwable) {
            outFile.delete()
            null
        } finally {
            try {
                finalBitmap?.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun compressVideo(
        uri: Uri,
        displayName: String,
        originalSize: Long,
        onProgress: suspend (Int) -> Unit,
    ): CompressedMediaResult? {
        // Pre-flight disk space guard so transcoding never fills cache partition or crashes mid-write
        val neededSpace = minOf(originalSize, 1024L * 1024L * 1024L) + 128L * 1024L * 1024L
        if (workDir.usableSpace < neededSpace) {
            return null
        }

        var rawW: Int? = null
        var rawH: Int? = null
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
                rawW = w
                rawH = h
                srcW = if (rot == 90 || rot == 270) h else w
                srcH = if (rot == 90 || rot == 270) w else h
                durationSec = durMs?.let { it / 1000.0 }
            } catch (_: Throwable) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Throwable) {
                }
            }
        }

        if (!StorageSaverPolicy.shouldTranscodeVideo(srcW, srcH, durationSec, originalSize)) {
            return null
        }

        val outFile = File(workDir, "${UUID.randomUUID()}.mp4")
        val targetBitrateBps = StorageSaverPolicy.computeTargetVideoBitrateBps(srcW, srcH)
        val maxTotalTimeoutMs = StorageSaverPolicy.computeVideoMaxTimeoutMs(durationSec)

        // Dedicated background HandlerThread so Media3 Transformer NEVER blocks the UI Main thread
        val thread = HandlerThread("piks-video-transformer").apply { start() }
        val handler = Handler(thread.looper)
        val completion = CompletableDeferred<Boolean>()
        val lastProgressPct = AtomicInteger(-1)
        val lastProgressElapsedMs = AtomicLong(SystemClock.elapsedRealtime())
        val startElapsedMs = SystemClock.elapsedRealtime()
        var transformerRef: Transformer? = null

        val resultOk = try {
            val started = CompletableDeferred<Boolean>()
            handler.post {
                try {
                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder()
                                .setBitrate(targetBitrateBps)
                                .build(),
                        )
                        .setEnableFallback(true)
                        .build()

                    val transformer = Transformer.Builder(context)
                        .setLooper(thread.looper)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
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
                    transformerRef = transformer

                    // Scale using raw (pre-rotation) coded dimensions so both landscape & portrait 4K
                    // (e.g., 3840x2160 with 90° rotation) encode cleanly at 1920x1080 instead of 3413x1920.
                    val rw = rawW
                    val rh = rawH
                    val videoEffects: List<Effect> =
                        if (rw != null && rh != null && minOf(rw, rh) > StorageSaverPolicy.VIDEO_MAX_SHORT_SIDE) {
                            val (tw, th) = StorageSaverPolicy.computeTargetVideoDimensions(rw, rh)
                            listOf(
                                Presentation.createForWidthAndHeight(
                                    tw,
                                    th,
                                    Presentation.LAYOUT_SCALE_TO_FIT,
                                ),
                            )
                        } else {
                            emptyList()
                        }

                    val editedItem = EditedMediaItem.Builder(ExoMediaItem.fromUri(uri))
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()

                    // Tone-map 10-bit HDR10+/HLG camera recordings safely to 8-bit SDR H.264
                    val composition = Composition.Builder(EditedMediaItemSequence(editedItem))
                        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                        .build()

                    transformer.start(composition, outFile.absolutePath)
                    started.complete(true)
                } catch (_: Throwable) {
                    started.complete(false)
                    completion.complete(false)
                }
            }

            if (!started.await()) {
                false
            } else {
                withContext(Dispatchers.IO) {
                    val watchdogJob = launch {
                        val holder = ProgressHolder()
                        while (!completion.isCompleted) {
                            val pollResult = CompletableDeferred<Int>()
                            val posted = handler.post {
                                try {
                                    val t = transformerRef
                                    val pct = if (t != null && t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                                        holder.progress.coerceIn(0, 99)
                                    } else {
                                        -1
                                    }
                                    pollResult.complete(pct)
                                } catch (_: Throwable) {
                                    pollResult.complete(-1)
                                }
                            }
                            if (!posted) break

                            val pct = pollResult.await()
                            val now = SystemClock.elapsedRealtime()
                            if (pct >= 0) {
                                if (pct > lastProgressPct.get()) {
                                    lastProgressPct.set(pct)
                                    lastProgressElapsedMs.set(now)
                                }
                                onProgress(pct)
                            }

                            val stalledTooLong = now - lastProgressElapsedMs.get() >= StorageSaverPolicy.VIDEO_STALL_TIMEOUT_MS
                            val exceededMaxTime = now - startElapsedMs >= maxTotalTimeoutMs
                            if (stalledTooLong || exceededMaxTime) {
                                handler.post {
                                    try {
                                        transformerRef?.cancel()
                                    } catch (_: Throwable) {
                                    }
                                }
                                completion.complete(false)
                                break
                            }
                            delay(500L)
                        }
                    }

                    try {
                        completion.await()
                    } catch (e: CancellationException) {
                        handler.post {
                            try {
                                transformerRef?.cancel()
                            } catch (_: Throwable) {
                            }
                        }
                        throw e
                    } finally {
                        watchdogJob.cancel()
                    }
                }
            }
        } catch (e: CancellationException) {
            outFile.delete()
            throw e
        } catch (_: Throwable) {
            false
        } finally {
            try {
                thread.quitSafely()
            } catch (_: Throwable) {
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
            } catch (_: Throwable) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Throwable) {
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
