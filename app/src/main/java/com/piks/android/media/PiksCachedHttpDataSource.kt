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
 * - Shares an 8-block (8 MiB) in-RAM LRU across ExoPlayer re-opens/seeks
 * - Deduplicates in-flight fetches and runs 3 MiB parallel background read-ahead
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
        private val ramLock = Any()
        private val ramBlocks = object : LinkedHashMap<Int, ByteArray>(12, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean =
                size > MAX_RAM_BLOCKS
        }
        private val inflight = ConcurrentHashMap<Int, CompletableFuture<ByteArray>>()
        private val prefetchEpoch = AtomicInteger(0)

        @Volatile
        private var lastRequestedBlock = -1

        fun getBlock(blockIndex: Int): ByteArray {
            if (lastRequestedBlock >= 0 && abs(blockIndex - lastRequestedBlock) > 4) {
                prefetchEpoch.incrementAndGet()
            }
            lastRequestedBlock = blockIndex

            synchronized(ramLock) { ramBlocks[blockIndex] }?.let { hit ->
                scheduleReadAhead(blockIndex)
                return hit
            }

            val future = getOrStartBlockFuture(blockIndex)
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

        private fun getOrStartBlockFuture(blockIndex: Int): CompletableFuture<ByteArray> {
            inflight[blockIndex]?.let { return it }

            val created = CompletableFuture<ByteArray>()
            val existing = inflight.putIfAbsent(blockIndex, created)
            if (existing != null) return existing

            try {
                prefetchExecutor.execute {
                    try {
                        val block = loadBlockBlocking(blockIndex)
                        if (!released.get()) {
                            synchronized(ramLock) { ramBlocks[blockIndex] = block }
                        }
                        created.complete(block)
                    } catch (t: Throwable) {
                        created.completeExceptionally(t)
                    } finally {
                        inflight.remove(blockIndex, created)
                    }
                }
            } catch (t: Throwable) {
                inflight.remove(blockIndex, created)
                created.completeExceptionally(t)
            }
            return created
        }

        private fun loadBlockBlocking(blockIndex: Int): ByteArray {
            val cacheKey = PiksMediaCache.stdVideoBlockKey(mediaId, blockIndex)
            cache.get(cacheKey, vault = false)?.let { return it }

            val start = blockIndex.toLong() * BLOCK_SIZE.toLong()
            val end = minOf(start + BLOCK_SIZE.toLong() - 1L, totalSizeBytes - 1L)
            val fetched = api.fetchByteRangeBlocking(mediaUrl, start, end)
            if (!released.get()) {
                cache.putAsync(cacheKey, fetched, vault = false)
            }
            return fetched
        }

        private fun scheduleReadAhead(currentBlock: Int) {
            if (released.get()) return
            val epoch = prefetchEpoch.get()
            val lastPrefetch = minOf(totalBlocks - 1, currentBlock + READAHEAD_BLOCKS)
            for (nextIdx in (currentBlock + 1)..lastPrefetch) {
                if (released.get() || prefetchEpoch.get() != epoch) return
                val cachedInRam = synchronized(ramLock) { ramBlocks.containsKey(nextIdx) }
                if (cachedInRam || inflight.containsKey(nextIdx)) continue
                getOrStartBlockFuture(nextIdx)
            }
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
        private const val MAX_RAM_BLOCKS = 8 // 8 MiB in-RAM LRU per active video
        private const val READAHEAD_BLOCKS = 3 // 3 MiB balanced read-ahead

        private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(
            3,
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
            if (cache.contains(key0, vault = false)) return
            val end = minOf(BLOCK_SIZE.toLong() - 1L, totalSizeBytes - 1L)
            val block0 = api.fetchByteRangeBlocking(mediaUrl, 0L, end)
            cache.putAsync(key0, block0, vault = false)
        }
    }
}
