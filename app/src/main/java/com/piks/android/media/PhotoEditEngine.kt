package com.piks.android.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f),
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(MIN_CROP_SPAN)
    val height: Float get() = (bottom - top).coerceAtLeast(MIN_CROP_SPAN)
    val isFullFrame: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f

    companion object {
        const val MIN_CROP_SPAN = 0.12f

        fun forAspectRatio(imageAspect: Float, targetAspect: Float?): NormalizedCropRect {
            if (targetAspect == null || !imageAspect.isFinite() || imageAspect <= 0f) {
                return NormalizedCropRect()
            }
            return if (imageAspect > targetAspect) {
                val fracW = (targetAspect / imageAspect).coerceIn(MIN_CROP_SPAN, 1f)
                val padX = (1f - fracW) / 2f
                NormalizedCropRect(left = padX, top = 0f, right = 1f - padX, bottom = 1f)
            } else {
                val fracH = (imageAspect / targetAspect).coerceIn(MIN_CROP_SPAN, 1f)
                val padY = (1f - fracH) / 2f
                NormalizedCropRect(left = 0f, top = padY, right = 1f, bottom = 1f - padY)
            }
        }
    }
}

data class PhotoEditParams(
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val brightness: Float = 0f,   // -50f .. +50f
    val contrast: Float = 1f,     // 0.5f .. 1.5f
    val saturation: Float = 1f,   // 0f .. 2f
    val warmth: Float = 0f,       // -50f .. +50f
    val crop: NormalizedCropRect = NormalizedCropRect(),
) {
    val hasChanges: Boolean
        get() = (rotationDegrees % 360) != 0 ||
            flipHorizontal ||
            brightness != 0f ||
            contrast != 1f ||
            saturation != 1f ||
            warmth != 0f ||
            !crop.isFullFrame

    fun rotatedRight(): PhotoEditParams = copy(
        rotationDegrees = (rotationDegrees + 90) % 360,
        crop = NormalizedCropRect(),
    )

    fun rotatedLeft(): PhotoEditParams = copy(
        rotationDegrees = (rotationDegrees + 270) % 360,
        crop = NormalizedCropRect(),
    )

    fun toggledFlip(): PhotoEditParams = copy(
        flipHorizontal = !flipHorizontal,
        crop = NormalizedCropRect(
            left = 1f - crop.right,
            top = crop.top,
            right = 1f - crop.left,
            bottom = crop.bottom,
        ),
    )
}

/**
 * Pure ColorMatrix & Bitmap editing engine shared between live Compose previews
 * and non-destructive JPEG save/share export.
 */
object PhotoEditEngine {

    /**
     * Builds a 4x5 RGBA color matrix (20 floats) combining contrast, brightness,
     * saturation, and color temperature (warmth) for both Compose ColorFilter and Canvas Paint.
     */
    fun buildColorMatrixValues(params: PhotoEditParams): FloatArray {
        val c = params.contrast.coerceIn(0.5f, 1.5f)
        val b = (params.brightness.coerceIn(-50f, 50f) / 50f) * 70f
        val s = params.saturation.coerceIn(0f, 2f)
        val w = params.warmth.coerceIn(-50f, 50f) / 50f // -1..+1

        // 1. Saturation matrix (ITU-R BT.709 luma weights)
        val invS = 1f - s
        val lr = 0.2126f * invS
        val lg = 0.7152f * invS
        val lb = 0.0722f * invS
        val satM = floatArrayOf(
            lr + s, lg, lb, 0f, 0f,
            lr, lg + s, lb, 0f, 0f,
            lr, lg, lb + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )

        // 2. Contrast + Brightness + Warmth (R/B balance)
        val warmR = (1f + w * 0.14f).coerceIn(0.82f, 1.18f)
        val warmB = (1f - w * 0.14f).coerceIn(0.82f, 1.18f)
        val contrastOffset = 128f * (1f - c) + b
        val toneM = floatArrayOf(
            c * warmR, 0f, 0f, 0f, contrastOffset,
            0f, c, 0f, 0f, contrastOffset,
            0f, 0f, c * warmB, 0f, contrastOffset,
            0f, 0f, 0f, 1f, 0f,
        )

        return multiply4x5(toneM, satM)
    }

    /**
     * Multiplies two 4x5 Android ColorMatrix arrays: result = a * b (applies b first, then a).
     */
    fun multiply4x5(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val r = row * 5
            for (col in 0 until 4) {
                out[r + col] =
                    a[r + 0] * b[0 * 5 + col] +
                    a[r + 1] * b[1 * 5 + col] +
                    a[r + 2] * b[2 * 5 + col] +
                    a[r + 3] * b[3 * 5 + col]
            }
            out[r + 4] =
                a[r + 0] * b[4] +
                a[r + 1] * b[9] +
                a[r + 2] * b[14] +
                a[r + 3] * b[19] +
                a[r + 4]
        }
        return out
    }

    /**
     * Computes pixel crop rectangle on an already-rotated/flipped bitmap.
     */
    fun computePixelCrop(width: Int, height: Int, crop: NormalizedCropRect): IntArray {
        val left = (crop.left.coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, (width - 1).coerceAtLeast(0))
        val top = (crop.top.coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, (height - 1).coerceAtLeast(0))
        val right = (crop.right.coerceIn(0f, 1f) * width).roundToInt().coerceIn(left + 1, width)
        val bottom = (crop.bottom.coerceIn(0f, 1f) * height).roundToInt().coerceIn(top + 1, height)
        return intArrayOf(left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))
    }

    /**
     * Renders rotation, horizontal flip, crop, and color adjustments into a fresh Bitmap.
     */
    fun renderEditedBitmap(source: Bitmap, params: PhotoEditParams): Bitmap {
        // Step 1: Rotate & flip
        val transformed = if ((params.rotationDegrees % 360) != 0 || params.flipHorizontal) {
            val m = Matrix()
            if (params.rotationDegrees % 360 != 0) {
                m.postRotate((params.rotationDegrees % 360).toFloat())
            }
            if (params.flipHorizontal) {
                m.postScale(-1f, 1f)
            }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        } else {
            source
        }

        // Step 2: Crop
        val cropRect = computePixelCrop(transformed.width, transformed.height, params.crop)
        val cropW = cropRect[2]
        val cropH = cropRect[3]

        // Step 3: Draw cropped region with ColorMatrix adjustments
        val output = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val hasColorAdj = params.brightness != 0f || params.contrast != 1f || params.saturation != 1f || params.warmth != 0f
        if (hasColorAdj) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(buildColorMatrixValues(params)))
        }
        val srcRect = android.graphics.Rect(
            cropRect[0],
            cropRect[1],
            cropRect[0] + cropW,
            cropRect[1] + cropH,
        )
        val dstRect = android.graphics.Rect(0, 0, cropW, cropH)
        canvas.drawBitmap(transformed, srcRect, dstRect, paint)

        if (transformed !== source) {
            transformed.recycle()
        }
        return output
    }

    /**
     * Renders edits to a high-quality JPEG file and preserves key EXIF date/camera/GPS tags.
     */
    fun exportEditedJpeg(
        source: Bitmap,
        params: PhotoEditParams,
        originalBytesForExif: ByteArray?,
        destFile: File,
        quality: Int = 92,
    ): File {
        val rendered = renderEditedBitmap(source, params)
        try {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { fos ->
                rendered.compress(Bitmap.CompressFormat.JPEG, quality, fos)
                fos.flush()
            }
        } finally {
            rendered.recycle()
        }

        // Preserve non-orientation EXIF metadata (capture time, camera, GPS) on the edited copy
        if (originalBytesForExif != null) {
            try {
                val srcExif = ExifInterface(ByteArrayInputStream(originalBytesForExif))
                val dstExif = ExifInterface(destFile)
                val tagsToCopy = listOf(
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME_DIGITIZED,
                    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE,
                    ExifInterface.TAG_GPS_ALTITUDE_REF,
                )
                for (tag in tagsToCopy) {
                    srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
                }
                dstExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                dstExif.saveAttributes()
            } catch (_: Exception) {
                // Best-effort EXIF preservation
            }
        }
        return destFile
    }
}
