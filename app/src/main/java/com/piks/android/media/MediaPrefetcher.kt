package com.piks.android.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

data class DecodedPhotoResult(
    val bitmap: Bitmap,
    val fromInstantCache: Boolean,
)

/**
 * Single-flight Lightbox media prefetcher & decoder:
 * - Deduplicates concurrent fetches for the same photo (so swiping onto a neighbor mid-prefetch
 *   attaches to the in-flight download with live progress instead of double-fetching)
 * - Warms ±1 neighbor photos (network + decrypt + oriented bitmap decode into hdBitmapCache)
 * - Warms +1 video start (header + chunk 0 for encrypted videos, block 0 for standard videos)
 * - Persists to PiksMediaCache via non-blocking putAsync so flash I/O never stalls display
 */
class MediaPrefetcher(
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val mediaCache: PiksMediaCache,
    private val hdBitmapCache: LruCache<String, Bitmap>,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(3))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val videoWarmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(2))

    private class InFlightPhoto(
        val deferred: CompletableDeferred<Bitmap>,
        val listeners: CopyOnWriteArraySet<(stage: String, percent: Int?) -> Unit> = CopyOnWriteArraySet(),
        @Volatile var lastStage: String = "Loading HD",
        @Volatile var lastPercent: Int? = 0,
    ) {
        fun report(stage: String, percent: Int?) {
            lastStage = stage
            lastPercent = percent
            listeners.forEach { it(stage, percent) }
        }
    }

    private val inflightPhotos = ConcurrentHashMap<String, InFlightPhoto>()
    private val inflightVideoWarms = ConcurrentHashMap.newKeySet<String>()

    /**
     * Loads a full-resolution photo, checking RAM bitmap cache, disk cache, and any already-running
     * prefetch job before issuing a network request.
     */
    suspend fun loadOrJoinPhoto(
        item: MediaItem,
        skipRamCache: Boolean = false,
        onProgress: (stage: String, percent: Int?) -> Unit = { _, _ -> },
    ): DecodedPhotoResult {
        if (!skipRamCache) {
            hdBitmapCache.get(item.id)?.let { ramHit ->
                return DecodedPhotoResult(ramHit, fromInstantCache = true)
            }
        }

        // Fast disk cache hit — decode without reporting network progress
        val cacheKey = PiksMediaCache.photoKey(item.id)
        val cachedBytes = withContext(Dispatchers.IO) {
            mediaCache.get(cacheKey, vault = item.isEncrypted)
        }
        if (cachedBytes != null) {
            val decoded = withContext(Dispatchers.Default) {
                decodeFullResOrientedBitmap(cachedBytes, maxDimension = MAX_LIGHTBOX_DIMENSION)
            }
            if (decoded != null) {
                hdBitmapCache.put(item.id, decoded)
                return DecodedPhotoResult(decoded, fromInstantCache = true)
            }
        }

        // Attach to an existing single-flight download/decrypt or start a new one
        val existing = inflightPhotos[item.id]
        if (existing != null) {
            existing.listeners.add(onProgress)
            onProgress(existing.lastStage, existing.lastPercent)
            return try {
                val bmp = existing.deferred.await()
                DecodedPhotoResult(bmp, fromInstantCache = false)
            } finally {
                existing.listeners.remove(onProgress)
            }
        }

        val created = InFlightPhoto(CompletableDeferred())
        val raced = inflightPhotos.putIfAbsent(item.id, created)
        if (raced != null) {
            raced.listeners.add(onProgress)
            onProgress(raced.lastStage, raced.lastPercent)
            return try {
                val bmp = raced.deferred.await()
                DecodedPhotoResult(bmp, fromInstantCache = false)
            } finally {
                raced.listeners.remove(onProgress)
            }
        }

        created.listeners.add(onProgress)
        created.report("Loading HD", 0)
        return try {
            val bmp = fetchDecryptAndDecode(item, created)
            created.deferred.complete(bmp)
            DecodedPhotoResult(bmp, fromInstantCache = false)
        } catch (t: Throwable) {
            created.deferred.completeExceptionally(t)
            throw t
        } finally {
            created.listeners.remove(onProgress)
            inflightPhotos.remove(item.id, created)
        }
    }

    /**
     * Silently prefetches a neighbor photo (network + parallel decrypt + decode) into RAM & disk cache.
     */
    fun prefetchPhoto(item: MediaItem) {
        if (item.isVideo) return
        if (item.isEncrypted && !vaultManager.isUnlocked()) return
        if (hdBitmapCache.get(item.id) != null) return
        if (inflightPhotos.containsKey(item.id)) return

        prefetchScope.launch {
            try {
                // Disk-only fast path first
                val cacheKey = PiksMediaCache.photoKey(item.id)
                val diskBytes = mediaCache.get(cacheKey, vault = item.isEncrypted)
                if (diskBytes != null) {
                    val bmp = withContext(Dispatchers.Default) {
                        decodeFullResOrientedBitmap(diskBytes, maxDimension = MAX_LIGHTBOX_DIMENSION)
                    }
                    if (bmp != null) {
                        hdBitmapCache.put(item.id, bmp)
                        return@launch
                    }
                }

                val created = InFlightPhoto(CompletableDeferred())
                if (inflightPhotos.putIfAbsent(item.id, created) != null) return@launch
                try {
                    val bmp = fetchDecryptAndDecode(item, created)
                    created.deferred.complete(bmp)
                } catch (t: Throwable) {
                    created.deferred.completeExceptionally(t)
                } finally {
                    inflightPhotos.remove(item.id, created)
                }
            } catch (_: Throwable) {
                // Best-effort neighbor prefetch
            }
        }
    }

    /**
     * Silently warms the initial bytes of an upcoming video (32B header + decrypted chunk 0 for
     * encrypted videos, or first 1 MiB block for standard videos) into PiksMediaCache.
     */
    fun prefetchVideoStart(item: MediaItem) {
        if (!item.isVideo) return
        if (item.isEncrypted && !vaultManager.isUnlocked()) return
        if (!inflightVideoWarms.add(item.id)) return

        videoWarmScope.launch {
            try {
                val url = api.mediaBlobUrl(item.id)
                if (item.isEncrypted) {
                    val fileKey = vaultManager.unwrapItemFileKey(item) ?: return@launch
                    try {
                        PiksEncryptedDataSource.prefetchVideoStart(
                            api = api,
                            mediaId = item.id,
                            mediaUrl = url,
                            fileKey = fileKey,
                            encryptedSizeBytes = item.encryptedSizeBytes,
                            cache = mediaCache,
                        )
                    } finally {
                        fileKey.fill(0)
                    }
                } else if (item.sizeBytes > 0L) {
                    PiksCachedHttpDataSource.prefetchVideoStart(
                        api = api,
                        mediaId = item.id,
                        mediaUrl = url,
                        totalSizeBytes = item.sizeBytes,
                        cache = mediaCache,
                    )
                }
            } catch (_: Throwable) {
                // Best-effort video warm
            } finally {
                inflightVideoWarms.remove(item.id)
            }
        }
    }

    private suspend fun fetchDecryptAndDecode(
        item: MediaItem,
        tracker: InFlightPhoto,
    ): Bitmap {
        val expectedBytes = if (item.isEncrypted) {
            item.encryptedSizeBytes ?: item.sizeBytes
        } else {
            item.sizeBytes
        }
        val rawBytes = api.fetchBytesWithProgressDirect(
            mediaId = item.id,
            fallbackUrl = api.mediaBlobUrl(item.id),
            expectedTotalBytes = expectedBytes,
        ) { read, total ->
            val pct = if (total > 0L) ((read * 100L) / total).toInt().coerceIn(0, 100) else null
            tracker.report("Loading HD", pct)
        }

        val imageBytes = if (item.isEncrypted) {
            tracker.report("Decrypting…", null)
            withContext(Dispatchers.Default) {
                val fileKey = vaultManager.unwrapItemFileKey(item)
                    ?: throw IllegalStateException("Vault locked")
                try {
                    PiksCryptoEngine.decryptBufferPiks1(rawBytes, fileKey)
                } finally {
                    fileKey.fill(0)
                }
            }
        } else {
            rawBytes
        }

        // Write to disk cache asynchronously so decoding & displaying never stall on flash I/O
        mediaCache.putAsync(PiksMediaCache.photoKey(item.id), imageBytes, vault = item.isEncrypted)

        val decoded = withContext(Dispatchers.Default) {
            decodeFullResOrientedBitmap(imageBytes, maxDimension = MAX_LIGHTBOX_DIMENSION)
        } ?: throw IllegalStateException("Unsupported image format")

        hdBitmapCache.put(item.id, decoded)
        return decoded
    }

    companion object {
        const val MAX_LIGHTBOX_DIMENSION = 3072

        /**
         * Decodes an image buffer with EXIF orientation applied and bounded to `maxDimension`.
         * Uses Android 9+ single-pass `ImageDecoder` (avoiding duplicate rotated Bitmap allocation),
         * with a `BitmapFactory` + `ExifInterface` fallback on API 26–27.
         */
        fun decodeFullResOrientedBitmap(bytes: ByteArray, maxDimension: Int = MAX_LIGHTBOX_DIMENSION): Bitmap? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val longest = maxOf(w, h)
                        if (longest > maxDimension && w > 0 && h > 0) {
                            val ratio = maxDimension.toFloat() / longest.toFloat()
                            decoder.setTargetSize(
                                maxOf(1, (w * ratio).toInt()),
                                maxOf(1, (h * ratio).toInt()),
                            )
                        }
                    }
                } catch (_: Throwable) {
                    // Fall back to BitmapFactory below if ImageDecoder rejects an unusual container
                }
            }

            var orientation = ExifInterface.ORIENTATION_NORMAL
            try {
                orientation = ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } catch (_: Exception) {
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / (sampleSize * 2) >= maxDimension) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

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
                else -> return decoded
            }

            return try {
                val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (oriented !== decoded) decoded.recycle()
                oriented
            } catch (_: Exception) {
                decoded
            }
        }
    }
}
