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

/**
 * Media3 DataSource for standard (unencrypted) Piks videos backed by PiksMediaCache
 * in 1 MiB blocks so replaying or seeking backwards does not re-download from the server.
 */
@OptIn(UnstableApi::class)
class PiksCachedHttpDataSource(
    private val api: PiksApiClient,
    private val mediaId: String,
    private val mediaUrl: String,
    private val totalSizeBytes: Long,
    private val cache: PiksMediaCache,
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened = false

    private var ramBlockIndex = -1
    private var ramBlockBytes: ByteArray? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        if (totalSizeBytes <= 0L) {
            throw IOException("Unknown media size for cached streaming")
        }
        position = dataSpec.position
        if (position < 0L || position > totalSizeBytes) {
            throw IOException("Requested seek position $position out of bounds ($totalSizeBytes)")
        }
        val available = totalSizeBytes - position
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
        val block = loadOrGetBlock(blockIndex)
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

    private fun loadOrGetBlock(blockIndex: Int): ByteArray {
        val existing = ramBlockBytes
        if (ramBlockIndex == blockIndex && existing != null) {
            return existing
        }

        val cacheKey = PiksMediaCache.stdVideoBlockKey(mediaId, blockIndex)
        cache.get(cacheKey, vault = false)?.let { cached ->
            ramBlockIndex = blockIndex
            ramBlockBytes = cached
            return cached
        }

        val start = blockIndex.toLong() * BLOCK_SIZE.toLong()
        val end = minOf(start + BLOCK_SIZE.toLong() - 1L, totalSizeBytes - 1L)
        val fetched = api.fetchByteRangeBlocking(mediaUrl, start, end)
        cache.put(cacheKey, fetched, vault = false)
        ramBlockIndex = blockIndex
        ramBlockBytes = fetched
        return fetched
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        ramBlockBytes = null
        ramBlockIndex = -1
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val api: PiksApiClient,
        private val mediaId: String,
        private val mediaUrl: String,
        private val totalSizeBytes: Long,
        private val cache: PiksMediaCache,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            PiksCachedHttpDataSource(api, mediaId, mediaUrl, totalSizeBytes, cache)
    }

    companion object {
        private const val BLOCK_SIZE = 1024 * 1024 // 1 MiB blocks
    }
}
