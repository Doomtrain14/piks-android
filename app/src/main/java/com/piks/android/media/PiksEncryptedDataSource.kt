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
import java.util.concurrent.Callable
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
 * - Streams directly from Cloudflare R2 / S3 presigned URLs over HTTP/2 (with automatic VPS /blob fallback)
 * - Coalesces the 32-byte header + chunk 0 into a SINGLE initial HTTP 206 Range request (1 RTT)
 * - Pre-fetches the EOF tail chunk in parallel so phone MP4 `moov` atoms resolve from RAM in 0ms
 * - Coalesces up to 4 contiguous uncached chunks (~4 MiB) into a single HTTP Range call and decrypts in parallel
 * - Shares a 12-chunk (12 MiB) RAM LRU across ExoPlayer seek/re-open cycles with 6 MiB background read-ahead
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
     * so ExoPlayer's open/seek/re-open cycles preserve the 12-chunk RAM LRU, EOF tail prefetch,
     * and 4 MiB coalesced read-ahead pipeline.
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
        private val tailPrefetchStarted = AtomicBoolean(false)

        @Volatile
        private var header: Piks1Format.Header? = null
        private val headerLock = Any()

        private val ramLock = Any()
        private val ramChunks = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {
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
                    scheduleTailPrefetch(decoded)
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

                val probeBytes = api.fetchByteRangeWithDirectFallbackBlocking(mediaId, mediaUrl, 0L, probeEnd)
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

                // Immediately pre-fetch the EOF tail chunk in parallel so MP4 moov parsing hits RAM in 0ms
                scheduleTailPrefetch(decoded)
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

            val future = getOrStartCoalescedBatch(hdr, chunkIndex, maxBatchChunks = COALESCE_CHUNKS)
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

        /**
         * Returns the future for `startChunk`, coalescing up to `maxBatchChunks` contiguous
         * uncached chunks into ONE HTTP 206 Range request (~4 MiB) + parallel multi-core AES-GCM decryption.
         */
        private fun getOrStartCoalescedBatch(
            hdr: Piks1Format.Header,
            startChunk: Int,
            maxBatchChunks: Int,
        ): CompletableFuture<ByteArray> {
            inflight[startChunk]?.let { return it }

            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            val batchFutures = LinkedHashMap<Int, CompletableFuture<ByteArray>>()

            // Reserve startChunk first
            val primaryFuture = CompletableFuture<ByteArray>()
            val existingPrimary = inflight.putIfAbsent(startChunk, primaryFuture)
            if (existingPrimary != null) return existingPrimary
            batchFutures[startChunk] = primaryFuture

            // Only expand into a coalesced multi-chunk batch if startChunk isn't already on disk
            val startOnDisk = cache.contains(PiksMediaCache.videoChunkKey(mediaId, startChunk), vault = true)
            if (!startOnDisk && maxBatchChunks > 1) {
                val batchMaxEnd = minOf(totalChunks - 1, startChunk + maxBatchChunks - 1)
                for (c in (startChunk + 1)..batchMaxEnd) {
                    if (hasRamChunk(c) || inflight.containsKey(c) ||
                        cache.contains(PiksMediaCache.videoChunkKey(mediaId, c), vault = true)
                    ) {
                        break
                    }
                    val f = CompletableFuture<ByteArray>()
                    if (inflight.putIfAbsent(c, f) != null) break
                    batchFutures[c] = f
                }
            }

            val firstIdx = startChunk
            val lastIdx = startChunk + batchFutures.size - 1

            try {
                prefetchExecutor.execute {
                    try {
                        loadCoalescedRangeBlocking(hdr, firstIdx, lastIdx, batchFutures)
                    } catch (t: Throwable) {
                        batchFutures.values.forEach { it.completeExceptionally(t) }
                    } finally {
                        for ((idx, f) in batchFutures) {
                            inflight.remove(idx, f)
                        }
                    }
                }
            } catch (t: Throwable) {
                for ((idx, f) in batchFutures) {
                    inflight.remove(idx, f)
                    f.completeExceptionally(t)
                }
            }

            return primaryFuture
        }

        private fun loadCoalescedRangeBlocking(
            hdr: Piks1Format.Header,
            firstChunk: Int,
            lastChunk: Int,
            futures: Map<Int, CompletableFuture<ByteArray>>,
        ) {
            if (firstChunk == lastChunk) {
                val chunkCacheKey = PiksMediaCache.videoChunkKey(mediaId, firstChunk)
                cache.get(chunkCacheKey, vault = true)?.let { diskHit ->
                    if (!released.get()) putRamChunk(firstChunk, diskHit)
                    futures[firstChunk]?.complete(diskHit)
                    return
                }
            }

            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            val encStart = Piks1Format.getChunkEncryptedOffset(firstChunk, hdr.chunkSize)
            val lastPlainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, lastChunk)
            val encEnd = Piks1Format.getChunkEncryptedOffset(lastChunk, hdr.chunkSize) +
                lastPlainLen.toLong() + Piks1Format.AUTH_TAG_SIZE.toLong() - 1L

            val encBytes = api.fetchByteRangeWithDirectFallbackBlocking(mediaId, mediaUrl, encStart, encEnd)

            val chunkCount = lastChunk - firstChunk + 1
            if (chunkCount == 1) {
                val plainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, firstChunk)
                val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
                if (encBytes.size < encLen) {
                    throw IOException("Truncated encrypted chunk $firstChunk: got ${encBytes.size}/$encLen")
                }
                val isFinal = firstChunk == totalChunks - 1
                val nonce = Piks1Format.buildChunkNonce(hdr.noncePrefix, firstChunk)
                val aad = Piks1Format.buildChunkAad(hdr.cipherId, firstChunk, isFinal)
                val decrypted = PiksCryptoEngine.aesGcmDecryptWithKey(
                    secretKey = secretKey,
                    nonce = nonce,
                    ciphertext = encBytes,
                    offset = 0,
                    length = encLen,
                    aad = aad,
                )
                if (!released.get()) {
                    putRamChunk(firstChunk, decrypted)
                    cache.putAsync(PiksMediaCache.videoChunkKey(mediaId, firstChunk), decrypted, vault = true)
                }
                futures[firstChunk]?.complete(decrypted)
                return
            }

            // Decrypt all chunks in the coalesced batch in parallel across CPU cores
            val tasks = ArrayList<Pair<Int, java.util.concurrent.Future<ByteArray>>>(chunkCount)
            var offset = 0
            for (c in firstChunk..lastChunk) {
                val plainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, c)
                val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
                if (offset + encLen > encBytes.size) {
                    throw IOException("Truncated coalesced batch at chunk $c: need ${offset + encLen}, got ${encBytes.size}")
                }
                val chunkOffset = offset
                offset += encLen
                val isFinal = c == totalChunks - 1
                val decryptFuture = decryptExecutor.submit(
                    Callable {
                        val nonce = Piks1Format.buildChunkNonce(hdr.noncePrefix, c)
                        val aad = Piks1Format.buildChunkAad(hdr.cipherId, c, isFinal)
                        PiksCryptoEngine.aesGcmDecryptWithKey(
                            secretKey = secretKey,
                            nonce = nonce,
                            ciphertext = encBytes,
                            offset = chunkOffset,
                            length = encLen,
                            aad = aad,
                        )
                    },
                )
                tasks.add(c to decryptFuture)
            }

            for ((c, df) in tasks) {
                try {
                    val plain = df.get()
                    if (!released.get()) {
                        putRamChunk(c, plain)
                        cache.putAsync(PiksMediaCache.videoChunkKey(mediaId, c), plain, vault = true)
                    }
                    futures[c]?.complete(plain)
                } catch (e: ExecutionException) {
                    futures[c]?.completeExceptionally(e.cause ?: e)
                } catch (t: Throwable) {
                    futures[c]?.completeExceptionally(t)
                }
            }
        }

        private fun scheduleTailPrefetch(hdr: Piks1Format.Header) {
            if (released.get() || !tailPrefetchStarted.compareAndSet(false, true)) return
            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            if (totalChunks <= 1) return
            val lastChunk = totalChunks - 1
            val lastPlainLen = Piks1Format.getChunkPlaintextLength(hdr.plaintextSize, hdr.chunkSize, lastChunk)
            val tailStart = if (lastChunk > 1 && lastPlainLen < 256 * 1024) lastChunk - 1 else lastChunk
            val tailCount = lastChunk - tailStart + 1
            if (!hasRamChunk(lastChunk) && !inflight.containsKey(lastChunk) &&
                !cache.contains(PiksMediaCache.videoChunkKey(mediaId, lastChunk), vault = true)
            ) {
                getOrStartCoalescedBatch(hdr, tailStart, maxBatchChunks = tailCount)
            }
        }

        private fun scheduleReadAhead(hdr: Piks1Format.Header, currentChunk: Int) {
            if (released.get()) return
            val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
            val epoch = prefetchEpoch.get()
            val lastPrefetch = minOf(totalChunks - 1, currentChunk + READAHEAD_CHUNKS)
            var idx = currentChunk + 1
            while (idx <= lastPrefetch) {
                if (released.get() || prefetchEpoch.get() != epoch) return
                if (hasRamChunk(idx) || inflight.containsKey(idx)) {
                    idx += 1
                    continue
                }
                val batchSize = minOf(COALESCE_CHUNKS, lastPrefetch - idx + 1)
                getOrStartCoalescedBatch(hdr, idx, maxBatchChunks = batchSize)
                idx += batchSize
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
        private const val MAX_RAM_CHUNKS = 12 // 12 MiB in-RAM LRU per active video
        private const val COALESCE_CHUNKS = 4 // 4 MiB coalesced Range requests (optimal for R2/S3)
        private const val READAHEAD_CHUNKS = 6 // 6 MiB background read-ahead

        private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(
            4,
            object : ThreadFactory {
                private val idx = AtomicInteger(1)
                override fun newThread(r: Runnable): Thread =
                    Thread(r, "piks-vid-prefetch-${idx.getAndIncrement()}").apply { isDaemon = true }
            },
        )

        private val decryptExecutor: ExecutorService = Executors.newFixedThreadPool(
            Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
            object : ThreadFactory {
                private val idx = AtomicInteger(1)
                override fun newThread(r: Runnable): Thread =
                    Thread(r, "piks-vid-decrypt-${idx.getAndIncrement()}").apply { isDaemon = true }
            },
        )

        /**
         * Silently warms the 32-byte PIKS1 header, decrypted chunk 0, AND EOF tail chunk (MP4 moov)
         * into PiksMediaCache so swiping to the next video starts with zero cold seeks.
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
                if (hdr.plaintextSize > 0L) {
                    if (!cache.contains(chunk0Key, vault = true)) {
                        session.getChunk(hdr, 0)
                    }
                    val totalChunks = Piks1Format.getTotalChunks(hdr.plaintextSize, hdr.chunkSize)
                    if (totalChunks > 1) {
                        val lastChunk = totalChunks - 1
                        if (!cache.contains(PiksMediaCache.videoChunkKey(mediaId, lastChunk), vault = true)) {
                            session.getChunk(hdr, lastChunk)
                        }
                    }
                }
            } finally {
                session.release()
            }
        }
    }
}
