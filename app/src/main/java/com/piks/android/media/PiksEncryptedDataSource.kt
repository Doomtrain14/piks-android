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

/**
 * Media3 ExoPlayer DataSource that streams and seeks encrypted PIKS1 videos on the fly
 * using HTTP 206 Partial Content chunk ranges — mirrors the Piks web Service Worker
 * without ever writing plaintext video bytes to disk.
 */
@OptIn(UnstableApi::class)
class PiksEncryptedDataSource(
    private val api: PiksApiClient,
    private val mediaId: String,
    private val mediaUrl: String,
    fileKey: ByteArray,
    private val cache: PiksMediaCache,
) : BaseDataSource(/* isNetwork = */ true) {

    private val fileKeyCopy = fileKey.copyOf()
    private var header: Piks1Format.Header? = null
    private var currentUri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened = false

    private var cachedChunkIndex: Int = -1
    private var cachedChunkPlain: ByteArray? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri

        val hdr = header ?: run {
            val headerKey = PiksMediaCache.videoHeaderKey(mediaId)
            val headerBytes = cache.get(headerKey, vault = true) ?: run {
                val fetched = api.fetchByteRangeBlocking(mediaUrl, 0L, (Piks1Format.HEADER_SIZE - 1).toLong())
                cache.put(headerKey, fetched, vault = true)
                fetched
            }
            Piks1Format.decodeHeader(headerBytes).also { header = it }
        }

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

        val hdr = header ?: throw IOException("DataSource not opened")
        val chunkIndex = (position / hdr.chunkSize.toLong()).toInt()
        val chunkPlain = loadOrGetChunk(hdr, chunkIndex)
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

    private fun loadOrGetChunk(hdr: Piks1Format.Header, chunkIndex: Int): ByteArray {
        val existing = cachedChunkPlain
        if (cachedChunkIndex == chunkIndex && existing != null) {
            return existing
        }

        val chunkCacheKey = PiksMediaCache.videoChunkKey(mediaId, chunkIndex)
        cache.get(chunkCacheKey, vault = true)?.let { diskDecrypted ->
            cachedChunkPlain?.fill(0)
            cachedChunkIndex = chunkIndex
            cachedChunkPlain = diskDecrypted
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
        val decrypted = PiksCryptoEngine.aesGcmDecrypt(fileKeyCopy, nonce, encBytes, aad)

        cache.put(chunkCacheKey, decrypted, vault = true)
        cachedChunkPlain?.fill(0)
        cachedChunkIndex = chunkIndex
        cachedChunkPlain = decrypted
        return decrypted
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        cachedChunkPlain?.fill(0)
        cachedChunkPlain = null
        cachedChunkIndex = -1
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    fun releaseKey() {
        fileKeyCopy.fill(0)
    }

    class Factory(
        private val api: PiksApiClient,
        private val mediaId: String,
        private val mediaUrl: String,
        fileKey: ByteArray,
        private val cache: PiksMediaCache,
    ) : DataSource.Factory {
        private val factoryKeyCopy = fileKey.copyOf()
        private val createdSources = mutableListOf<PiksEncryptedDataSource>()

        override fun createDataSource(): DataSource {
            val source = PiksEncryptedDataSource(api, mediaId, mediaUrl, factoryKeyCopy, cache)
            synchronized(createdSources) {
                createdSources.add(source)
            }
            return source
        }

        fun releaseKeys() {
            factoryKeyCopy.fill(0)
            synchronized(createdSources) {
                createdSources.forEach { it.releaseKey() }
                createdSources.clear()
            }
        }
    }
}
