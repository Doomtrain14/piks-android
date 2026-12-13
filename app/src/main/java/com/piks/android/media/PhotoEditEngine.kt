package com.piks.android.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    THREE_TWO("3:2", 3f / 2f),
    TWO_THREE("2:3", 2f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f),
}

enum class PhotoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    NOIR("Noir"),
    MONO("Mono"),
    SEPIA("Sepia"),
    FADE("Fade"),
    CINEMA("Cinema"),
    GOLDEN("Golden"),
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
    val straightenDegrees: Float = 0f, // -45f .. +45f
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val exposure: Float = 0f,     // -100f .. +100f (-1.0 .. +1.0 EV)
    val brightness: Float = 0f,   // -50f .. +50f
    val contrast: Float = 1f,     // 0.5f .. 1.5f
    val saturation: Float = 1f,   // 0f .. 2f
    val warmth: Float = 0f,       // -50f .. +50f
    val tint: Float = 0f,         // -50f .. +50f (green <-> magenta)
    val fade: Float = 0f,         // 0f .. 100f (matte lifted blacks)
    val vignette: Float = 0f,     // 0f .. 100f
    val sharpen: Float = 0f,      // 0f .. 100f
    val filter: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val filterIntensity: Float = 1f, // 0f .. 1f
    val crop: NormalizedCropRect = NormalizedCropRect(),
) {
    val hasColorChanges: Boolean
        get() = exposure != 0f ||
            brightness != 0f ||
            contrast != 1f ||
            saturation != 1f ||
            warmth != 0f ||
            tint != 0f ||
            fade != 0f ||
            (filter != PhotoFilterPreset.ORIGINAL && filterIntensity > 0.001f)

    val hasChanges: Boolean
        get() = (rotationDegrees % 360) != 0 ||
            abs(straightenDegrees) > 0.05f ||
            flipHorizontal ||
            flipVertical ||
            hasColorChanges ||
            vignette > 0.05f ||
            sharpen > 0.05f ||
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

    fun toggledFlipVertical(): PhotoEditParams = copy(
        flipVertical = !flipVertical,
        crop = NormalizedCropRect(
            left = crop.left,
            top = 1f - crop.bottom,
            right = crop.right,
            bottom = 1f - crop.top,
        ),
    )

    fun autoEnhanced(): PhotoEditParams = copy(
        exposure = 12f,
        brightness = 6f,
        contrast = 1.12f,
        saturation = 1.16f,
        warmth = 5f,
        sharpen = 20f,
    )
}

/**
 * Pure ColorMatrix & Bitmap editing engine shared between live Compose previews
 * and non-destructive JPEG save/share export.
 */
object PhotoEditEngine {

    private val IDENTITY_4X5 = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** Minimum zoom factor to keep the straightened frame completely free of corner gaps. */
    fun straightenAutoScale(angleDegrees: Float, width: Float, height: Float): Float {
        if (abs(angleDegrees) < 0.05f || width <= 0f || height <= 0f) return 1f
        val rad = Math.toRadians(abs(angleDegrees).toDouble())
        val c = abs(cos(rad)).toFloat()
        val s = abs(sin(rad)).toFloat()
        val aspect = width / height
        val scaleW = c + s / aspect
        val scaleH = c + s * aspect
        return maxOf(1f, scaleW, scaleH)
    }

    /** 4x5 RGBA color matrix for a named filter preset at 100% intensity. */
    fun presetMatrixValues(preset: PhotoFilterPreset): FloatArray = when (preset) {
        PhotoFilterPreset.ORIGINAL -> IDENTITY_4X5.copyOf()
        PhotoFilterPreset.VIVID -> floatArrayOf(
            1.22f, -0.06f, -0.04f, 0f, -6f,
            -0.04f, 1.20f, -0.04f, 0f, -6f,
            -0.04f, -0.06f, 1.24f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.WARM -> floatArrayOf(
            1.14f, 0.04f, 0f, 0f, 6f,
            0f, 1.04f, 0f, 0f, 2f,
            0f, 0f, 0.86f, 0f, -4f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.COOL -> floatArrayOf(
            0.88f, 0f, 0.03f, 0f, -3f,
            0f, 1.02f, 0.04f, 0f, 2f,
            0.02f, 0.05f, 1.16f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.NOIR -> floatArrayOf(
            0.30f, 0.88f, 0.12f, 0f, -34f,
            0.30f, 0.88f, 0.12f, 0f, -34f,
            0.30f, 0.88f, 0.12f, 0f, -34f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.MONO -> floatArrayOf(
            0.26f, 0.72f, 0.10f, 0f, -8f,
            0.26f, 0.72f, 0.10f, 0f, -8f,
            0.26f, 0.72f, 0.10f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.SEPIA -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.FADE -> floatArrayOf(
            0.90f, 0.04f, 0.02f, 0f, 22f,
            0.02f, 0.90f, 0.04f, 0f, 20f,
            0.04f, 0.02f, 0.88f, 0f, 24f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.CINEMA -> floatArrayOf(
            1.14f, 0.03f, -0.05f, 0f, -10f,
            -0.02f, 1.06f, 0.04f, 0f, -4f,
            -0.04f, 0.08f, 1.10f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f,
        )
        PhotoFilterPreset.GOLDEN -> floatArrayOf(
            1.18f, 0.08f, -0.02f, 0f, 10f,
            0.03f, 1.06f, -0.02f, 0f, 4f,
            -0.04f, -0.02f, 0.82f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /**
     * Builds a 4x5 RGBA color matrix (20 floats) combining filter preset, exposure, contrast,
     * brightness, saturation, warmth, tint, and matte fade.
     */
    fun buildColorMatrixValues(params: PhotoEditParams): FloatArray {
        val c = params.contrast.coerceIn(0.5f, 1.5f)
        val b = (params.brightness.coerceIn(-50f, 50f) / 50f) * 70f
        val s = params.saturation.coerceIn(0f, 2f)
        val w = params.warmth.coerceIn(-50f, 50f) / 50f // -1..+1
        val t = params.tint.coerceIn(-50f, 50f) / 50f   // -1 (green) .. +1 (magenta)
        val expGain = 2.0.pow((params.exposure.coerceIn(-100f, 100f) / 100.0)).toFloat()
        val fadeNorm = params.fade.coerceIn(0f, 100f) / 100f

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

        // 2. Exposure + Contrast + Brightness + Warmth + Tint + Fade
        val warmR = (1f + w * 0.14f + t * 0.08f).coerceIn(0.75f, 1.28f)
        val tintG = (1f - t * 0.12f).coerceIn(0.80f, 1.20f)
        val warmB = (1f - w * 0.14f + t * 0.08f).coerceIn(0.75f, 1.28f)
        val fadeScale = 1f - fadeNorm * 0.22f
        val fadeLift = fadeNorm * 36f
        val gain = c * expGain * fadeScale
        val offset = (128f * (1f - c) + b) * fadeScale + fadeLift
        val toneM = floatArrayOf(
            gain * warmR, 0f, 0f, 0f, offset,
            0f, gain * tintG, 0f, 0f, offset,
            0f, 0f, gain * warmB, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )

        val adjusted = multiply4x5(toneM, satM)

        // 3. Optional curated filter preset blended by filterIntensity
        val intensity = params.filterIntensity.coerceIn(0f, 1f)
        if (params.filter != PhotoFilterPreset.ORIGINAL && intensity > 0.001f) {
            val preset = presetMatrixValues(params.filter)
            val blended = FloatArray(20) { i ->
                IDENTITY_4X5[i] + (preset[i] - IDENTITY_4X5[i]) * intensity
            }
            return multiply4x5(blended, adjusted)
        }
        return adjusted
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
     * Renders rotation, flips, fine straighten, crop, color adjustments, vignette, and sharpen into a fresh Bitmap.
     */
    fun renderEditedBitmap(source: Bitmap, params: PhotoEditParams): Bitmap {
        // Step 1: Rotate (90° increments) & flip H/V
        val rot90 = ((params.rotationDegrees % 360) + 360) % 360
        val oriented = if (rot90 != 0 || params.flipHorizontal || params.flipVertical) {
            val m = Matrix()
            if (rot90 != 0) m.postRotate(rot90.toFloat())
            val sx = if (params.flipHorizontal) -1f else 1f
            val sy = if (params.flipVertical) -1f else 1f
            if (sx != 1f || sy != 1f) m.postScale(sx, sy)
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        } else {
            source
        }

        // Step 1b: Optional fine straighten (-45°..+45°) with auto-zoom to avoid empty corners
        val straightened = if (abs(params.straightenDegrees) > 0.05f) {
            val out = Bitmap.createBitmap(oriented.width, oriented.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val cx = oriented.width / 2f
            val cy = oriented.height / 2f
            val zoom = straightenAutoScale(params.straightenDegrees, oriented.width.toFloat(), oriented.height.toFloat())
            c.save()
            c.translate(cx, cy)
            c.rotate(params.straightenDegrees)
            c.scale(zoom, zoom)
            c.translate(-cx, -cy)
            c.drawBitmap(oriented, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            c.restore()
            if (oriented !== source) oriented.recycle()
            out
        } else {
            oriented
        }

        // Step 2: Crop
        val cropRect = computePixelCrop(straightened.width, straightened.height, params.crop)
        val cropW = cropRect[2]
        val cropH = cropRect[3]

        // Step 3: Draw cropped region with ColorMatrix adjustments + optional Vignette
        val output = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (params.hasColorChanges) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(buildColorMatrixValues(params)))
        }
        val srcRect = android.graphics.Rect(
            cropRect[0],
            cropRect[1],
            cropRect[0] + cropW,
            cropRect[1] + cropH,
        )
        val dstRect = android.graphics.Rect(0, 0, cropW, cropH)
        canvas.drawBitmap(straightened, srcRect, dstRect, paint)

        if (straightened !== source) {
            straightened.recycle()
        }

        // Step 4: Vignette (smooth radial darkening at edges)
        val vig = params.vignette.coerceIn(0f, 100f) / 100f
        if (vig > 0.01f && cropW > 1 && cropH > 1) {
            val cx = cropW / 2f
            val cy = cropH / 2f
            val radius = maxOf(cx, cy) * 1.32f
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((vig * 70f).roundToInt().coerceIn(0, 255), 0, 0, 0),
                        Color.argb((vig * 215f).roundToInt().coerceIn(0, 255), 0, 0, 0),
                    ),
                    floatArrayOf(0.42f, 0.78f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, cropW.toFloat(), cropH.toFloat(), vigPaint)
        }

        // Step 5: Optional 3x3 Unsharp Mask Sharpen
        val sharpAmt = (params.sharpen.coerceIn(0f, 100f) / 100f) * 1.1f
        if (sharpAmt > 0.02f && cropW >= 3 && cropH >= 3) {
            applySharpenInPlace(output, sharpAmt)
        }

        return output
    }

    private fun applySharpenInPlace(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()
        val k = amount
        for (y in 1 until h - 1) {
            val row = y * w
            val up = row - w
            val dn = row + w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val n = src[up + x]
                val s = src[dn + x]
                val l = src[idx - 1]
                val r = src[idx + 1]

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((n shr 16) and 0xFF) + ((s shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) * 0.25f
                val avgG = (((n shr 8) and 0xFF) + ((s shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) * 0.25f
                val avgB = ((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (r and 0xFF)) * 0.25f

                val outR = (cr + (cr - avgR) * k).roundToInt().coerceIn(0, 255)
                val outG = (cg + (cg - avgG) * k).roundToInt().coerceIn(0, 255)
                val outB = (cb + (cb - avgB) * k).roundToInt().coerceIn(0, 255)
                dst[idx] = (c and 0xFF000000.toInt()) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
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
