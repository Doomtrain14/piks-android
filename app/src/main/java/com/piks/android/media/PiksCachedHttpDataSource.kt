package com.piks.android.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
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
import kotlin.math.abs

/**
 * High-speed Media3 DataSource for standard (unencrypted) Piks videos:
 * - Streams directly from Cloudflare R2 / S3 presigned URLs over HTTP/2 (with automatic VPS /blob fallback)
 * - Coalesces up to 4 contiguous 1 MiB blocks (4 MiB) into a single HTTP 206 Range request
 * - Pre-fetches the EOF tail block in parallel on open so MP4 `moov` atoms resolve in 0ms
 * - Shares a 12-block (12 MiB) RAM LRU across ExoPlayer re-opens/seeks with 6 MiB background read-ahead
 * - Persists fetched blocks to PiksMediaCache asynchronously so flash I/O never stalls playback
 */
@OptIn(UnstableApi::class)
class PiksCachedHttpDataSource(
    private val session: StandardVideoSession,
) : BaseDataSource(/* isNetwork = */ true) {

    constructor(
        api: PiksApiClient,
        mediaId: String,
        mediaUrl: String,
        totalSizeBytes: Long,
        cache: PiksMediaCache,
    ) : this(
        StandardVideoSession(
            api = api,
            mediaId = mediaId,
            mediaUrl = mediaUrl,
            totalSizeBytes = totalSizeBytes,
            cache = cache,
        ),
    )

    private var currentUri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        if (session.totalSizeBytes <= 0L) {
            throw IOException("Unknown media size for cached streaming")
        }
        position = dataSpec.position
        if (position < 0L || position > session.totalSizeBytes) {
            throw IOException("Requested seek position $position out of bounds (${session.totalSizeBytes})")
        }
        val available = session.totalSizeBytes - position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, available)
        } else {
            available
        }
        session.scheduleTailPrefetch()
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT

        val blockIndex = (position / BLOCK_SIZE.toLong()).toInt()
        val block = session.getBlock(blockIndex)
        val offsetInBlock = (position - blockIndex.toLong() * BLOCK_SIZE.toLong()).toInt()
        val availableInBlock = block.size - offsetInBlock
        if (availableInBlock <= 0) return C.RESULT_END_OF_INPUT

        val toCopy = minOf(length.toLong(), bytesRemaining, availableInBlock.toLong()).toInt()
        System.arraycopy(block, offsetInBlock, buffer, offset, toCopy)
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

    class StandardVideoSession(
        private val api: PiksApiClient,
        private val mediaId: String,
        private val mediaUrl: String,
        val totalSizeBytes: Long,
        private val cache: PiksMediaCache,
    ) {
        private val totalBlocks = ((totalSizeBytes + BLOCK_SIZE - 1L) / BLOCK_SIZE.toLong()).toInt().coerceAtLeast(1)
        private val released = AtomicBoolean(false)
        private val tailPrefetchStarted = AtomicBoolean(false)
        private val ramLock = Any()
        private val ramBlocks = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean =
                size > MAX_RAM_BLOCKS
        }
        private val inflight = ConcurrentHashMap<Int, CompletableFuture<ByteArray>>()
        private val prefetchEpoch = AtomicInteger(0)

        @Volatile
        private var lastRequestedBlock = -1

        fun scheduleTailPrefetch() {
            if (released.get() || !tailPrefetchStarted.compareAndSet(false, true)) return
            if (totalBlocks <= 1) return
            val lastBlock = totalBlocks - 1
            val lastLen = (totalSizeBytes - lastBlock.toLong() * BLOCK_SIZE.toLong()).toInt()
            val tailStart = if (lastBlock > 1 && lastLen < 256 * 1024) lastBlock - 1 else lastBlock
            val tailCount = lastBlock - tailStart + 1
            if (!hasRamBlock(lastBlock) && !inflight.containsKey(lastBlock) &&
                !cache.contains(PiksMediaCache.stdVideoBlockKey(mediaId, lastBlock), vault = false)
            ) {
                getOrStartCoalescedBatch(tailStart, maxBatchBlocks = tailCount)
            }
        }

        fun getBlock(blockIndex: Int): ByteArray {
            if (lastRequestedBlock >= 0 && abs(blockIndex - lastRequestedBlock) > 4) {
                prefetchEpoch.incrementAndGet()
            }
            lastRequestedBlock = blockIndex

            synchronized(ramLock) { ramBlocks[blockIndex] }?.let { hit ->
                scheduleReadAhead(blockIndex)
                return hit
            }

            val future = getOrStartCoalescedBatch(blockIndex, maxBatchBlocks = COALESCE_BLOCKS)
            scheduleReadAhead(blockIndex)

            return try {
                future.get()
            } catch (e: ExecutionException) {
                val cause = e.cause
                if (cause is IOException) throw cause
                throw IOException(cause?.message ?: "Failed to load video block $blockIndex", cause)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted while reading block $blockIndex", e)
            }
        }

        private fun getOrStartCoalescedBatch(
            startBlock: Int,
            maxBatchBlocks: Int,
        ): CompletableFuture<ByteArray> {
            inflight[startBlock]?.let { return it }

            val batchFutures = LinkedHashMap<Int, CompletableFuture<ByteArray>>()
            val primaryFuture = CompletableFuture<ByteArray>()
            val existingPrimary = inflight.putIfAbsent(startBlock, primaryFuture)
            if (existingPrimary != null) return existingPrimary
            batchFutures[startBlock] = primaryFuture

            val startOnDisk = cache.contains(PiksMediaCache.stdVideoBlockKey(mediaId, startBlock), vault = false)
            if (!startOnDisk && maxBatchBlocks > 1) {
                val batchMaxEnd = minOf(totalBlocks - 1, startBlock + maxBatchBlocks - 1)
                for (b in (startBlock + 1)..batchMaxEnd) {
                    if (hasRamBlock(b) || inflight.containsKey(b) ||
                        cache.contains(PiksMediaCache.stdVideoBlockKey(mediaId, b), vault = false)
                    ) {
                        break
                    }
                    val f = CompletableFuture<ByteArray>()
                    if (inflight.putIfAbsent(b, f) != null) break
                    batchFutures[b] = f
                }
            }

            val firstIdx = startBlock
            val lastIdx = startBlock + batchFutures.size - 1

            try {
                prefetchExecutor.execute {
                    try {
                        loadCoalescedBlocksBlocking(firstIdx, lastIdx, batchFutures)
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

        private fun loadCoalescedBlocksBlocking(
            firstBlock: Int,
            lastBlock: Int,
            futures: Map<Int, CompletableFuture<ByteArray>>,
        ) {
            if (firstBlock == lastBlock) {
                val key = PiksMediaCache.stdVideoBlockKey(mediaId, firstBlock)
                cache.get(key, vault = false)?.let { hit ->
                    if (!released.get()) synchronized(ramLock) { ramBlocks[firstBlock] = hit }
                    futures[firstBlock]?.complete(hit)
                    return
                }
            }

            val start = firstBlock.toLong() * BLOCK_SIZE.toLong()
            val end = minOf((lastBlock.toLong() + 1L) * BLOCK_SIZE.toLong() - 1L, totalSizeBytes - 1L)
            val fetched = api.fetchByteRangeWithDirectFallbackBlocking(mediaId, mediaUrl, start, end)

            var offset = 0
            for (b in firstBlock..lastBlock) {
                val bStart = b.toLong() * BLOCK_SIZE.toLong()
                val expectedLen = minOf(BLOCK_SIZE.toLong(), totalSizeBytes - bStart).toInt()
                if (offset + expectedLen > fetched.size) {
                    throw IOException("Truncated video block $b: need ${offset + expectedLen}, got ${fetched.size}")
                }
                val slice = if (firstBlock == lastBlock && offset == 0 && fetched.size == expectedLen) {
                    fetched
                } else {
                    fetched.copyOfRange(offset, offset + expectedLen)
                }
                offset += expectedLen
                if (!released.get()) {
                    synchronized(ramLock) { ramBlocks[b] = slice }
                    cache.putAsync(PiksMediaCache.stdVideoBlockKey(mediaId, b), slice, vault = false)
                }
                futures[b]?.complete(slice)
            }
        }

        private fun scheduleReadAhead(currentBlock: Int) {
            if (released.get()) return
            val epoch = prefetchEpoch.get()
            val lastPrefetch = minOf(totalBlocks - 1, currentBlock + READAHEAD_BLOCKS)
            var idx = currentBlock + 1
            while (idx <= lastPrefetch) {
                if (released.get() || prefetchEpoch.get() != epoch) return
                if (hasRamBlock(idx) || inflight.containsKey(idx)) {
                    idx += 1
                    continue
                }
                val batchSize = minOf(COALESCE_BLOCKS, lastPrefetch - idx + 1)
                getOrStartCoalescedBatch(idx, maxBatchBlocks = batchSize)
                idx += batchSize
            }
        }

        private fun hasRamBlock(index: Int): Boolean = synchronized(ramLock) {
            ramBlocks.containsKey(index)
        }

        fun release() {
            if (!released.compareAndSet(false, true)) return
            prefetchEpoch.incrementAndGet()
            inflight.clear()
            synchronized(ramLock) { ramBlocks.clear() }
        }
    }

    class Factory(
        api: PiksApiClient,
        mediaId: String,
        mediaUrl: String,
        totalSizeBytes: Long,
        cache: PiksMediaCache,
    ) : DataSource.Factory {
        private val session = StandardVideoSession(
            api = api,
            mediaId = mediaId,
            mediaUrl = mediaUrl,
            totalSizeBytes = totalSizeBytes,
            cache = cache,
        )

        override fun createDataSource(): DataSource = PiksCachedHttpDataSource(session)

        fun release() {
            session.release()
        }
    }

    companion object {
        const val BLOCK_SIZE = 1024 * 1024 // 1 MiB blocks
        private const val MAX_RAM_BLOCKS = 12 // 12 MiB in-RAM LRU per active video
        private const val COALESCE_BLOCKS = 4 // 4 MiB coalesced Range requests (optimal for R2/S3)
        private const val READAHEAD_BLOCKS = 6 // 6 MiB background read-ahead

        private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(
            4,
            object : ThreadFactory {
                private val idx = AtomicInteger(1)
                override fun newThread(r: Runnable): Thread =
                    Thread(r, "piks-stdvid-prefetch-${idx.getAndIncrement()}").apply { isDaemon = true }
            },
        )

        fun prefetchVideoStart(
            api: PiksApiClient,
            mediaId: String,
            mediaUrl: String,
            totalSizeBytes: Long,
            cache: PiksMediaCache,
        ) {
            if (totalSizeBytes <= 0L) return
            val key0 = PiksMediaCache.stdVideoBlockKey(mediaId, 0)
            if (!cache.contains(key0, vault = false)) {
                val end = minOf(BLOCK_SIZE.toLong() - 1L, totalSizeBytes - 1L)
                val block0 = api.fetchByteRangeWithDirectFallbackBlocking(mediaId, mediaUrl, 0L, end)
                cache.putAsync(key0, block0, vault = false)
            }
            val totalBlocks = ((totalSizeBytes + BLOCK_SIZE - 1L) / BLOCK_SIZE.toLong()).toInt()
            if (totalBlocks > 1) {
                val lastBlock = totalBlocks - 1
                val tailKey = PiksMediaCache.stdVideoBlockKey(mediaId, lastBlock)
                if (!cache.contains(tailKey, vault = false)) {
                    val start = lastBlock.toLong() * BLOCK_SIZE.toLong()
                    val tail = api.fetchByteRangeWithDirectFallbackBlocking(mediaId, mediaUrl, start, totalSizeBytes - 1L)
                    cache.putAsync(tailKey, tail, vault = false)
                }
            }
        }
    }
}
