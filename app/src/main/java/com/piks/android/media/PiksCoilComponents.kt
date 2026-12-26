package com.piks.android.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.runtime.Immutable
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.EventListener
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import com.piks.android.data.DiagnosticLogger
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import coil3.request.allowHardware
import coil3.request.crossfade
import com.piks.android.crypto.Piks1Format
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class PiksImageRequest(
    val item: MediaItem,
    val fullSize: Boolean = false,
    val vaultUnlocked: Boolean = false,
    val shareKeyVersion: Long = 0L,
)

@Immutable
data class PiksAlbumCoverRequest(
    val coverMediaId: String,
    val isEncrypted: Boolean,
    val vaultUnlocked: Boolean,
    val shareKeyVersion: Long = 0L,
)

@OptIn(ExperimentalCoroutinesApi::class)
private val decryptDispatcher = Dispatchers.Default.limitedParallelism(
    Runtime.getRuntime().availableProcessors().coerceIn(3, 6),
)

@OptIn(ExperimentalCoroutinesApi::class)
private val coilFetchDispatcher = Dispatchers.IO.limitedParallelism(8)

@OptIn(ExperimentalCoroutinesApi::class)
private val coilDecodeDispatcher = Dispatchers.Default.limitedParallelism(
    Runtime.getRuntime().availableProcessors().coerceIn(3, 6),
)

@OptIn(ExperimentalCoroutinesApi::class)
private val videoThumbRepairDispatcher = Dispatchers.IO.limitedParallelism(2)

private val thumbUploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Streaming MediaDataSource backed by PIKS1 HTTP 206 byte ranges so MediaMetadataRetriever
 * can extract a poster frame from an encrypted video without downloading the entire file.
 */
private class PiksEncryptedMediaDataSource(
    private val api: PiksApiClient,
    private val mediaId: String,
    private val mediaUrl: String,
    fileKey: ByteArray,
    private val cache: PiksMediaCache,
) : MediaDataSource() {

    private val fileKeyCopy = fileKey.copyOf()
    private val header: Piks1Format.Header by lazy {
        val headerKey = PiksMediaCache.videoHeaderKey(mediaId)
        val headerBytes = cache.get(headerKey, vault = true) ?: run {
            val fetched = api.fetchByteRangeBlocking(mediaUrl, 0L, (Piks1Format.HEADER_SIZE - 1).toLong())
            cache.put(headerKey, fetched, vault = true)
            fetched
        }
        Piks1Format.decodeHeader(headerBytes)
    }

    private var cachedChunkIndex = -1
    private var cachedChunkPlain: ByteArray? = null

    override fun getSize(): Long = header.plaintextSize

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0) return 0
        val hdr = header
        if (position < 0L || position >= hdr.plaintextSize) return -1

        val chunkIndex = (position / hdr.chunkSize.toLong()).toInt()
        val chunkPlain = loadOrGetChunk(hdr, chunkIndex)
        val offsetInChunk = (position - chunkIndex.toLong() * hdr.chunkSize.toLong()).toInt()
        val available = chunkPlain.size - offsetInChunk
        if (available <= 0) return -1

        val toCopy = minOf(size.toLong(), available.toLong(), hdr.plaintextSize - position).toInt()
        System.arraycopy(chunkPlain, offsetInChunk, buffer, offset, toCopy)
        return toCopy
    }

    private fun loadOrGetChunk(hdr: Piks1Format.Header, chunkIndex: Int): ByteArray {
        val existing = cachedChunkPlain
        if (cachedChunkIndex == chunkIndex && existing != null) return existing

        val chunkCacheKey = PiksMediaCache.videoChunkKey(mediaId, chunkIndex)
        cache.get(chunkCacheKey, vault = true)?.let { hit ->
            cachedChunkPlain?.fill(0)
            cachedChunkIndex = chunkIndex
            cachedChunkPlain = hit
            return hit
        }

        val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
        val plainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, chunkIndex)
        val encStart = Piks1Format.getChunkEncryptedOffset(chunkIndex, hdr.chunkSize)
        val encEnd = encStart + plainLen + Piks1Format.AUTH_TAG_SIZE - 1L
        val cipherChunk = api.fetchByteRangeBlocking(mediaUrl, encStart, encEnd)
        val nonce = Piks1Format.buildChunkNonce(hdr.noncePrefix, chunkIndex)
        val aad = Piks1Format.buildChunkAad(hdr.cipherId, chunkIndex, chunkIndex == totalChunks - 1)
        val plain = PiksCryptoEngine.aesGcmDecrypt(fileKeyCopy, nonce, cipherChunk, aad)
        cache.put(chunkCacheKey, plain, vault = true)
        cachedChunkPlain?.fill(0)
        cachedChunkIndex = chunkIndex
        cachedChunkPlain = plain
        return plain
    }

    override fun close() {
        cachedChunkPlain?.fill(0)
        cachedChunkPlain = null
        cachedChunkIndex = -1
        fileKeyCopy.fill(0)
    }
}

class PiksImageKeyer : Keyer<PiksImageRequest> {
    override fun key(data: PiksImageRequest, options: Options): String =
        if (data.item.isEncrypted && data.item.sharedEncryptedFileKeyB64 != null) {
            "piks:${data.item.id}:${if (data.fullSize) "full" else "thumb"}:true:${data.vaultUnlocked}:sk${data.shareKeyVersion}"
        } else {
            "piks:${data.item.id}:${if (data.fullSize) "full" else "thumb"}:${data.item.isEncrypted}:${data.vaultUnlocked}"
        }
}

class PiksAlbumCoverKeyer : Keyer<PiksAlbumCoverRequest> {
    override fun key(data: PiksAlbumCoverRequest, options: Options): String =
        if (data.isEncrypted) {
            "piks-cover:${data.coverMediaId}:true:${data.vaultUnlocked}:sk${data.shareKeyVersion}"
        } else {
            "piks-cover:${data.coverMediaId}:false:${data.vaultUnlocked}"
        }
}

class PiksImageFetcherFactory(
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val mediaCache: PiksMediaCache,
) : Fetcher.Factory<PiksImageRequest> {

    private val repairedVideoThumbs = ConcurrentHashMap.newKeySet<String>()

    override fun create(
        data: PiksImageRequest,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher = Fetcher {
        val item = data.item
        val useThumb = !data.fullSize && (item.hasThumb || item.isVideo)
        val url = if (useThumb) api.mediaThumbUrl(item.id) else api.mediaBlobUrl(item.id)
        val diskKey = if (useThumb) PiksMediaCache.thumbKey(item.id) else PiksMediaCache.photoKey(item.id)

        if (!item.isEncrypted) {
            if (item.isVideo && !item.hasThumb) {
                throw IOException("Video thumbnail unavailable")
            }
            val diskFile = mediaCache.fileForRead(diskKey, vault = false)
            if (diskFile != null) {
                return@Fetcher SourceFetchResult(
                    source = ImageSource(file = diskFile.toOkioPath(), fileSystem = FileSystem.SYSTEM),
                    mimeType = if (useThumb) "image/webp" else item.mimeType,
                    dataSource = DataSource.DISK,
                )
            }
            val bytes = api.fetchBytes(url)
            mediaCache.putAsync(diskKey, bytes, vault = false)
            return@Fetcher toSourceResult(bytes, if (useThumb) "image/webp" else item.mimeType, DataSource.NETWORK)
        }

        if (!vaultManager.isUnlocked()) {
            throw IllegalStateException("Vault is locked")
        }

        if (useThumb) {
            vaultManager.getCachedDecryptedThumb(item.id)?.let { cached ->
                return@Fetcher toSourceResult(cached, "image/jpeg", DataSource.MEMORY)
            }
        }
        val diskFile = mediaCache.fileForRead(diskKey, vault = true)
        if (diskFile != null) {
            return@Fetcher SourceFetchResult(
                source = ImageSource(file = diskFile.toOkioPath(), fileSystem = FileSystem.SYSTEM),
                mimeType = if (useThumb) "image/jpeg" else null,
                dataSource = DataSource.DISK,
            )
        }

        // Encrypted thumbnail ciphertext survives Vault lock — decrypt locally in <1 ms with zero network I/O
        if (useThumb) {
            val cachedCipher = mediaCache.getThumbCipher(item.id)
            if (cachedCipher != null) {
                val decrypted = withContext(decryptDispatcher) {
                    val fileKey = vaultManager.unwrapItemFileKey(item)
                        ?: throw IllegalStateException("Unable to unwrap file key")
                    try {
                        PiksCryptoEngine.decryptBufferPiks1(cachedCipher, fileKey)
                    } finally {
                        fileKey.fill(0)
                    }
                }
                vaultManager.putCachedDecryptedThumb(item.id, decrypted)
                mediaCache.putAsync(diskKey, decrypted, vault = true)
                return@Fetcher toSourceResult(decrypted, "image/jpeg", DataSource.DISK)
            }
        }

        // Encrypted video uploaded without a stored thumbnail: extract a poster frame via HTTP 206
        // byte-range streaming and upload the encrypted thumbnail back to the server so future loads are instant.
        if (item.isVideo && !data.fullSize && !item.hasThumb) {
            val generated = withContext(videoThumbRepairDispatcher) {
                extractAndPersistEncryptedVideoThumb(item)
            } ?: throw IOException("Unable to extract encrypted video thumbnail")
            return@Fetcher toSourceResult(generated, "image/jpeg", DataSource.NETWORK)
        }

        val encBytes = api.fetchBytes(url)
        if (useThumb) {
            mediaCache.putThumbCipherAsync(item.id, encBytes)
        }
        val decrypted = withContext(decryptDispatcher) {
            val fileKey = vaultManager.unwrapItemFileKey(item)
                ?: throw IllegalStateException("Unable to unwrap file key")
            try {
                PiksCryptoEngine.decryptBufferPiks1(encBytes, fileKey)
            } finally {
                fileKey.fill(0)
            }
        }

        if (useThumb) {
            vaultManager.putCachedDecryptedThumb(item.id, decrypted)
        }
        mediaCache.putAsync(diskKey, decrypted, vault = true)
        toSourceResult(decrypted, null, DataSource.NETWORK)
    }

    private fun extractAndPersistEncryptedVideoThumb(item: MediaItem): ByteArray? {
        val fileKey = vaultManager.unwrapItemFileKey(item) ?: return null
        val retriever = MediaMetadataRetriever()
        val dataSource = PiksEncryptedMediaDataSource(
            api = api,
            mediaId = item.id,
            mediaUrl = api.mediaBlobUrl(item.id),
            fileKey = fileKey,
            cache = mediaCache,
        )
        return try {
            retriever.setDataSource(dataSource)
            var frame: Bitmap? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                frame = try {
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
            if (frame == null) {
                frame = try {
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                } catch (_: Throwable) {
                    null
                }
            }
            val bmp = frame ?: return null
            val longest = maxOf(bmp.width, bmp.height)
            val scaled = if (longest > 480) {
                val ratio = 480f / longest.toFloat()
                Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * ratio).toInt()), maxOf(1, (bmp.height * ratio).toInt()), true)
            } else {
                bmp
            }
            val jpegBytes = ByteArrayOutputStream().use { baos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                baos.toByteArray()
            }
            if (jpegBytes.isEmpty()) return null

            vaultManager.putCachedDecryptedThumb(item.id, jpegBytes)
            mediaCache.put(PiksMediaCache.thumbKey(item.id), jpegBytes, vault = true)

            if (repairedVideoThumbs.add(item.id)) {
                val uploadKey = fileKey.copyOf()
                thumbUploadScope.launch {
                    try {
                        val encThumb = PiksCryptoEngine.encryptBufferPiks1(jpegBytes, uploadKey)
                        mediaCache.putThumbCipherAsync(item.id, encThumb)
                        api.updateEncryptedThumb(item.id, encThumb)
                    } catch (_: Throwable) {
                    } finally {
                        uploadKey.fill(0)
                    }
                }
            }
            jpegBytes
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
            try {
                dataSource.close()
            } catch (_: Throwable) {
            }
            fileKey.fill(0)
        }
    }

    private fun toSourceResult(
        bytes: ByteArray,
        mimeType: String?,
        dataSource: DataSource,
    ): FetchResult {
        val buffer = Buffer().write(bytes)
        return SourceFetchResult(
            source = ImageSource(source = buffer, fileSystem = FileSystem.SYSTEM),
            mimeType = mimeType,
            dataSource = dataSource,
        )
    }
}

class PiksAlbumCoverFetcherFactory(
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val mediaCache: PiksMediaCache,
) : Fetcher.Factory<PiksAlbumCoverRequest> {

    override fun create(
        data: PiksAlbumCoverRequest,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher = Fetcher {
        val diskKey = PiksMediaCache.thumbKey(data.coverMediaId)
        if (!data.isEncrypted) {
            val diskHit = withContext(Dispatchers.IO) { mediaCache.get(diskKey, vault = false) }
            if (diskHit != null) {
                return@Fetcher SourceFetchResult(
                    source = ImageSource(Buffer().write(diskHit), FileSystem.SYSTEM),
                    mimeType = "image/webp",
                    dataSource = DataSource.DISK,
                )
            }
            val bytes = api.fetchBytes(api.mediaThumbUrl(data.coverMediaId))
            mediaCache.putAsync(diskKey, bytes, vault = false)
            return@Fetcher SourceFetchResult(
                source = ImageSource(Buffer().write(bytes), FileSystem.SYSTEM),
                mimeType = "image/webp",
                dataSource = DataSource.NETWORK,
            )
        }

        if (!vaultManager.isUnlocked()) {
            throw IllegalStateException("Vault is locked")
        }

        vaultManager.getCachedDecryptedThumb(data.coverMediaId)?.let { cached ->
            return@Fetcher SourceFetchResult(
                source = ImageSource(Buffer().write(cached), FileSystem.SYSTEM),
                mimeType = "image/jpeg",
                dataSource = DataSource.MEMORY,
            )
        }
        val diskHit = withContext(Dispatchers.IO) { mediaCache.get(diskKey, vault = true) }
        if (diskHit != null) {
            vaultManager.putCachedDecryptedThumb(data.coverMediaId, diskHit)
            return@Fetcher SourceFetchResult(
                source = ImageSource(Buffer().write(diskHit), FileSystem.SYSTEM),
                mimeType = "image/jpeg",
                dataSource = DataSource.DISK,
            )
        }

        val item = api.getMedia(data.coverMediaId)
        val cachedCipher = withContext(Dispatchers.IO) { mediaCache.getThumbCipher(item.id) }
        val encBytes = cachedCipher ?: run {
            val url = if (item.hasThumb) api.mediaThumbUrl(item.id) else api.mediaBlobUrl(item.id)
            val fetched = api.fetchBytes(url)
            if (item.hasThumb) {
                mediaCache.putThumbCipherAsync(item.id, fetched)
            }
            fetched
        }
        val decrypted = withContext(Dispatchers.Default) {
            val fileKey = vaultManager.unwrapItemFileKey(item)
                ?: throw IllegalStateException("Unable to unwrap file key")
            try {
                PiksCryptoEngine.decryptBufferPiks1(encBytes, fileKey)
            } finally {
                fileKey.fill(0)
            }
        }

        vaultManager.putCachedDecryptedThumb(data.coverMediaId, decrypted)
        mediaCache.putAsync(diskKey, decrypted, vault = true)
        SourceFetchResult(
            source = ImageSource(Buffer().write(decrypted), FileSystem.SYSTEM),
            mimeType = "image/jpeg",
            dataSource = if (cachedCipher != null) DataSource.DISK else DataSource.NETWORK,
        )
    }
}

fun buildPiksImageLoader(
    context: Context,
    api: PiksApiClient,
    vaultManager: VaultManager,
    mediaCache: PiksMediaCache,
    diagnostics: DiagnosticLogger? = null,
): ImageLoader {
    return ImageLoader.Builder(context)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, 0.30)
                .build()
        }
        .fetcherCoroutineContext(coilFetchDispatcher)
        .decoderCoroutineContext(coilDecodeDispatcher)
        .allowHardware(true)
        .crossfade(false)
        .eventListener(
            object : EventListener() {
                // Profile photos are plain authenticated URLs; record why one fails (HTTP status etc.)
                override fun onError(request: ImageRequest, result: ErrorResult) {
                    val url = request.data as? String ?: return
                    if ("/api/auth/avatar/" !in url) return
                    diagnostics?.log("avatar", "Profile photo failed: ${result.throwable.message ?: result.throwable::class.simpleName}")
                }
            },
        )
        .components {
            // Profile photos skip the disk cache: a stale or bad cached copy could otherwise stick to a
            // URL on one device even after the server is fine (they still stay in the memory cache)
            add(
                Interceptor { chain ->
                    val url = chain.request.data as? String
                    if (url != null && "/api/auth/avatar/" in url) {
                        chain.withRequest(
                            chain.request.newBuilder()
                                .diskCachePolicy(CachePolicy.DISABLED)
                                .build(),
                        ).proceed()
                    } else {
                        chain.proceed()
                    }
                },
            )
            add(PiksImageKeyer())
            add(PiksImageFetcherFactory(api, vaultManager, mediaCache))
            add(PiksAlbumCoverKeyer())
            add(PiksAlbumCoverFetcherFactory(api, vaultManager, mediaCache))
            add(OkHttpNetworkFetcherFactory(callFactory = { api.okHttpClient }))
        }
        .build()
}
