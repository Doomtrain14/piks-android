package com.piks.android.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.piks.android.crypto.Piks1Format
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.data.api.PiksApiClient
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * High-speed Media3 ExoPlayer DataSource for zero-knowledge PIKS1 encrypted videos:
 * - Coalesces the 32-byte header + chunk 0 into a SINGLE initial HTTP 206 Range request (1 RTT)
 * - Shares an 8-chunk (8 MiB) in-RAM decrypted LRU cache across ExoPlayer re-opens/seeks
 * - Deduplicates in-flight chunk fetches and runs 3 MiB parallel background read-ahead
 * - Persists decrypted chunks to PiksMediaCache asynchronously so flash I/O never stalls reads
 */
@OptIn(UnstableApi::class)
class PiksEncryptedDataSource(
    private val session: EncryptedVideoSession,
) : BaseDataSource(/* isNetwork = */ true) {

    constructor(
        api: PiksApiClient,
        mediaId: String,
        mediaUrl: String,
        fileKey: ByteArray,
        cache: PiksMediaCache,
        encryptedSizeBytes: Long? = null,
    ) : this(
        EncryptedVideoSession(
            api = api,
            mediaId = mediaId,
            mediaUrl = mediaUrl,
            fileKey = fileKey,
            cache = cache,
            encryptedSizeBytes = encryptedSizeBytes,
        ),
    )

    private var currentUri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri

        val hdr = session.ensureHeaderLoaded()
        position = dataSpec.position
        if (position < 0L || position > hdr.plaintextSize) {
            throw IOException("Requested seek position $position out of bounds (${hdr.plaintextSize})")
        }

        val available = hdr.plaintextSize - position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, available)
        } else {
            available
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT

        val hdr = session.ensureHeaderLoaded()
        val chunkIndex = (position / hdr.chunkSize.toLong()).toInt()
        val chunkPlain = session.getChunk(hdr, chunkIndex)
        val offsetInChunk = (position - chunkIndex.toLong() * hdr.chunkSize.toLong()).toInt()
        val availableInChunk = chunkPlain.size - offsetInChunk
        if (availableInChunk <= 0) return C.RESULT_END_OF_INPUT

        val toCopy = minOf(length.toLong(), bytesRemaining, availableInChunk.toLong()).toInt()
        System.arraycopy(chunkPlain, offsetInChunk, buffer, offset, toCopy)
        position += toCopy.toLong()
        bytesRemaining -= toCopy.toLong()
        bytesTransferred(toCopy)
        return toCopy
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    fun releaseKey() {
        session.release()
    }

    /**
     * Per-video streaming coordinator shared across all DataSource instances created by a Factory
     * so ExoPlayer's open/seek/re-open cycles preserve the 8-chunk RAM LRU and read-ahead pipeline.
     */
    class EncryptedVideoSession(
        private val api: PiksApiClient,
        private val mediaId: String,
        private val mediaUrl: String,
        fileKey: ByteArray,
        private val cache: PiksMediaCache,
        private val encryptedSizeBytes: Long? = null,
    ) {
        private val fileKeyCopy = fileKey.copyOf()
        private val secretKey: SecretKeySpec = PiksCryptoEngine.newAesKeySpec(fileKeyCopy)
        private val released = AtomicBoolean(false)

        @Volatile
        private var header: Piks1Format.Header? = null
        private val headerLock = Any()

        private val ramLock = Any()
        private val ramChunks = object : LinkedHashMap<Int, ByteArray>(12, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean {
                if (size > MAX_RAM_CHUNKS) {
                    eldest?.value?.fill(0)
                    return true
                }
                return false
            }
        }

        private val inflight = ConcurrentHashMap<Int, CompletableFuture<ByteArray>>()
        private val prefetchEpoch = AtomicInteger(0)

        @Volatile
        private var lastRequestedChunk = -1

        fun ensureHeaderLoaded(): Piks1Format.Header {
            header?.let { return it }
            synchronized(headerLock) {
                header?.let { return it }
                val headerKey = PiksMediaCache.videoHeaderKey(mediaId)
                cache.get(headerKey, vault = true)?.let { cachedHeaderBytes ->
                    val decoded = Piks1Format.decodeHeader(cachedHeaderBytes)
                    header = decoded
                    return decoded
                }

                // Coalesced 1-RTT fetch: grab 32-byte PIKS1 header + default chunk 0 together
                val defaultEnd = Piks1Format.HEADER_SIZE.toLong() +
                    Piks1Format.DEFAULT_CHUNK_SIZE.toLong() +
                    Piks1Format.AUTH_TAG_SIZE.toLong() - 1L
                val probeEnd = if (encryptedSizeBytes != null && encryptedSizeBytes > 0L) {
                    minOf(encryptedSizeBytes - 1L, defaultEnd)
                } else {
                    defaultEnd
                }

                val probeBytes = api.fetchByteRangeBlocking(mediaUrl, 0L, probeEnd)
                if (probeBytes.size < Piks1Format.HEADER_SIZE) {
                    throw IOException("Truncated PIKS1 header: got ${probeBytes.size} bytes")
                }
                val hdrBytes = probeBytes.copyOfRange(0, Piks1Format.HEADER_SIZE)
                val decoded = Piks1Format.decodeHeader(hdrBytes)
                cache.putAsync(headerKey, hdrBytes, vault = true)
                header = decoded

                // Prime chunk 0 immediately from the same HTTP response if complete
                if (decoded.plaintextSize > 0L && !released.get()) {
                    val plain0 = Piks1Format.getChunkPlaintextLength(decoded.plaintextSize, decoded.chunkSize, 0)
                    val enc0Len = plain0 + Piks1Format.AUTH_TAG_SIZE
                    if (probeBytes.size >= Piks1Format.HEADER_SIZE + enc0Len) {
                        val totalChunks = Piks1Format.getTotalChunks(decoded.plaintextSize, decoded.chunkSize)
                        val nonce = Piks1Format.buildChunkNonce(decoded.noncePrefix, 0)
                        val aad = Piks1Format.buildChunkAad(decoded.cipherId, 0, totalChunks == 1)
                        val plainChunk0 = PiksCryptoEngine.aesGcmDecryptWithKey(
                            secretKey = secretKey,
                            nonce = nonce,
                            ciphertext = probeBytes,
                            offset = Piks1Format.HEADER_SIZE,
                            length = enc0Len,
                            aad = aad,
                        )
                        putRamChunk(0, plainChunk0)
                        cache.putAsync(PiksMediaCache.videoChunkKey(mediaId, 0), plainChunk0, vault = true)
                    }
                }

                return decoded
            }
        }

        fun getChunk(hdr: Piks1Format.Header, chunkIndex: Int): ByteArray {
            if (lastRequestedChunk >= 0 && abs(chunkIndex - lastRequestedChunk) > 4) {
                prefetchEpoch.incrementAndGet()
            }
            lastRequestedChunk = chunkIndex

            getRamChunk(chunkIndex)?.let { hit ->
                scheduleReadAhead(hdr, chunkIndex)
                return hit
            }

            val future = getOrStartChunkFuture(hdr, chunkIndex)
            scheduleReadAhead(hdr, chunkIndex)

            return try {
                future.get()
            } catch (e: ExecutionException) {
                val cause = e.cause
                if (cause is IOException) throw cause
                throw IOException(cause?.message ?: "Failed to decrypt chunk $chunkIndex", cause)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted while reading chunk $chunkIndex", e)
            }
        }

        private fun getOrStartChunkFuture(
            hdr: Piks1Format.Header,
            chunkIndex: Int,
        ): CompletableFuture<ByteArray> {
            inflight[chunkIndex]?.let { return it }

            val created = CompletableFuture<ByteArray>()
            val existing = inflight.putIfAbsent(chunkIndex, created)
            if (existing != null) return existing

            try {
                prefetchExecutor.execute {
                    try {
                        val plain = loadChunkBlocking(hdr, chunkIndex)
                        if (!released.get()) {
                            putRamChunk(chunkIndex, plain)
                        }
                        created.complete(plain)
                    } catch (t: Throwable) {
                        created.completeExceptionally(t)
                    } finally {
                        inflight.remove(chunkIndex, created)
                    }
                }
            } catch (t: Throwable) {
                inflight.remove(chunkIndex, created)
                created.completeExceptionally(t)
            }
            return created
        }

        private fun loadChunkBlocking(hdr: Piks1Format.Header, chunkIndex: Int): ByteArray {
            val chunkCacheKey = PiksMediaCache.videoChunkKey(mediaId, chunkIndex)
            cache.get(chunkCacheKey, vault = true)?.let { diskDecrypted ->
                return diskDecrypted
            }

            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            val plainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, chunkIndex)
            val encStart = Piks1Format.getChunkEncryptedOffset(chunkIndex, hdr.chunkSize)
            val encEnd = encStart + plainLen.toLong() + Piks1Format.AUTH_TAG_SIZE.toLong() - 1L
            val encBytes = api.fetchByteRangeBlocking(mediaUrl, encStart, encEnd)

            val isFinal = chunkIndex == totalChunks - 1
            val nonce = Piks1Format.buildChunkNonce(hdr.noncePrefix, chunkIndex)
            val aad = Piks1Format.buildChunkAad(hdr.cipherId, chunkIndex, isFinal)
            val decrypted = PiksCryptoEngine.aesGcmDecryptWithKey(
                secretKey = secretKey,
                nonce = nonce,
                ciphertext = encBytes,
                offset = 0,
                length = encBytes.size,
                aad = aad,
            )

            if (!released.get()) {
                cache.putAsync(chunkCacheKey, decrypted, vault = true)
            }
            return decrypted
        }

        private fun scheduleReadAhead(hdr: Piks1Format.Header, currentChunk: Int) {
            if (released.get()) return
            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            val epoch = prefetchEpoch.get()
            val lastPrefetch = minOf(totalChunks - 1, currentChunk + READAHEAD_CHUNKS)
            for (nextIdx in (currentChunk + 1)..lastPrefetch) {
                if (released.get() || prefetchEpoch.get() != epoch) return
                if (hasRamChunk(nextIdx) || inflight.containsKey(nextIdx)) continue
                getOrStartChunkFuture(hdr, nextIdx)
            }
        }

        private fun hasRamChunk(index: Int): Boolean = synchronized(ramLock) {
            ramChunks.containsKey(index)
        }

        private fun getRamChunk(index: Int): ByteArray? = synchronized(ramLock) {
            ramChunks[index]
        }

        private fun putRamChunk(index: Int, data: ByteArray) = synchronized(ramLock) {
            if (!released.get()) {
                ramChunks[index] = data
            }
        }

        fun release() {
            if (!released.compareAndSet(false, true)) return
            prefetchEpoch.incrementAndGet()
            inflight.clear()
            synchronized(ramLock) {
                ramChunks.values.forEach { it.fill(0) }
                ramChunks.clear()
            }
            fileKeyCopy.fill(0)
        }
    }

    class Factory(
        api: PiksApiClient,
        mediaId: String,
        mediaUrl: String,
        fileKey: ByteArray,
        cache: PiksMediaCache,
        encryptedSizeBytes: Long? = null,
    ) : DataSource.Factory {
        private val session = EncryptedVideoSession(
            api = api,
            mediaId = mediaId,
            mediaUrl = mediaUrl,
            fileKey = fileKey,
            cache = cache,
            encryptedSizeBytes = encryptedSizeBytes,
        )

        override fun createDataSource(): DataSource = PiksEncryptedDataSource(session)

        fun releaseKeys() {
            session.release()
        }
    }

    companion object {
        private const val MAX_RAM_CHUNKS = 8 // 8 MiB in-RAM LRU per active video
        private const val READAHEAD_CHUNKS = 3 // 3 MiB balanced read-ahead

        private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(
            3,
            object : ThreadFactory {
                private val idx = AtomicInteger(1)
                override fun newThread(r: Runnable): Thread =
                    Thread(r, "piks-vid-prefetch-${idx.getAndIncrement()}").apply { isDaemon = true }
            },
        )

        /**
         * Silently warms the 32-byte PIKS1 header and decrypted chunk 0 into PiksMediaCache
         * in a single 1-RTT Range request so swiping to the next video starts instantly.
         */
        fun prefetchVideoStart(
            api: PiksApiClient,
            mediaId: String,
            mediaUrl: String,
            fileKey: ByteArray,
            encryptedSizeBytes: Long?,
            cache: PiksMediaCache,
        ) {
            val headerKey = PiksMediaCache.videoHeaderKey(mediaId)
            val chunk0Key = PiksMediaCache.videoChunkKey(mediaId, 0)
            if (cache.contains(headerKey, vault = true) && cache.contains(chunk0Key, vault = true)) {
                return
            }
            val session = EncryptedVideoSession(
                api = api,
                mediaId = mediaId,
                mediaUrl = mediaUrl,
                fileKey = fileKey,
                cache = cache,
                encryptedSizeBytes = encryptedSizeBytes,
            )
            try {
                val hdr = session.ensureHeaderLoaded()
                if (hdr.plaintextSize > 0L && !cache.contains(chunk0Key, vault = true)) {
                    session.getChunk(hdr, 0)
                }
            } finally {
                session.release()
            }
        }
    }
}
