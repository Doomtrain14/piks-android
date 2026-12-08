package com.piks.android.crypto

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * PIKS1 chunked AES-256-GCM binary container specification.
 * Byte-for-byte compatible with @piks/shared/src/cryptoFormat.ts.
 */
object Piks1Format {
    val MAGIC = byteArrayOf(0x50, 0x49, 0x4B, 0x53, 0x01) // "PIKS\x01"
    const val CRYPTO_VERSION = 1
    const val CIPHER_AES_256_GCM: Byte = 0x01
    const val HEADER_SIZE = 32
    const val AUTH_TAG_SIZE = 16
    const val NONCE_PREFIX_SIZE = 8
    const val NONCE_SIZE = 12
    const val DEFAULT_CHUNK_SIZE = 1024 * 1024 // 1 MiB
    const val MIN_CHUNK_SIZE = 4 * 1024 // 4 KiB
    const val MAX_CHUNK_SIZE = 16 * 1024 * 1024 // 16 MiB

    data class Header(
        val cipherId: Byte,
        val chunkSize: Int,
        val noncePrefix: ByteArray,
        val plaintextSize: Long,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Header) return false
            return cipherId == other.cipherId &&
                chunkSize == other.chunkSize &&
                noncePrefix.contentEquals(other.noncePrefix) &&
                plaintextSize == other.plaintextSize
        }

        override fun hashCode(): Int {
            var result = cipherId.toInt()
            result = 31 * result + chunkSize
            result = 31 * result + noncePrefix.contentHashCode()
            result = 31 * result + plaintextSize.hashCode()
            return result
        }
    }

    data class EncryptedChunkRange(
        val firstChunk: Int,
        val lastChunk: Int,
        val encStart: Long,
        val encEnd: Long, // inclusive
        val sliceStart: Int,
        val totalPlaintextLength: Long,
    )

    fun encodeHeader(header: Header): ByteArray {
        require(header.noncePrefix.size == NONCE_PREFIX_SIZE) {
            "Invalid nonce prefix length: expected $NONCE_PREFIX_SIZE"
        }
        require(header.chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            "Invalid chunk size: ${header.chunkSize}"
        }
        require(header.plaintextSize >= 0L) {
            "Invalid plaintext size: ${header.plaintextSize}"
        }

        val out = ByteArray(HEADER_SIZE)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        buf.put(MAGIC)
        buf.put(header.cipherId)
        buf.putInt(header.chunkSize)
        buf.put(header.noncePrefix)
        buf.putLong(header.plaintextSize)
        // Remaining 6 bytes stay 0
        return out
    }

    fun decodeHeader(bytes: ByteArray): Header {
        require(bytes.size >= HEADER_SIZE) {
            "Truncated PIKS header: got ${bytes.size} bytes"
        }
        for (i in MAGIC.indices) {
            require(bytes[i] == MAGIC[i]) { "Invalid PIKS1 magic bytes" }
        }
        val cipherId = bytes[5]
        require(cipherId == CIPHER_AES_256_GCM) {
            "Unsupported PIKS cipher ID: $cipherId"
        }
        val buf = ByteBuffer.wrap(bytes, 0, HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        val chunkSize = buf.getInt(6)
        require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
            "Out-of-range chunk size in header: $chunkSize"
        }
        val noncePrefix = bytes.copyOfRange(10, 18)
        val plaintextSize = buf.getLong(18)
        require(plaintextSize >= 0L) {
            "Invalid negative plaintext size in header"
        }
        return Header(
            cipherId = cipherId,
            chunkSize = chunkSize,
            noncePrefix = noncePrefix,
            plaintextSize = plaintextSize,
        )
    }

    fun getTotalChunks(plaintextSize: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): Int {
        if (plaintextSize == 0L) return 1
        return ((plaintextSize + chunkSize - 1L) / chunkSize.toLong()).toInt()
    }

    fun getEncryptedTotalSize(plaintextSize: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): Long {
        val totalChunks = getTotalChunks(plaintextSize, chunkSize).toLong()
        return HEADER_SIZE.toLong() + plaintextSize + totalChunks * AUTH_TAG_SIZE.toLong()
    }

    fun getChunkPlaintextLength(
        plaintextSize: Long,
        chunkSize: Int,
        chunkIndex: Int,
    ): Int {
        val totalChunks = getTotalChunks(plaintextSize, chunkSize)
        require(chunkIndex in 0 until totalChunks) {
            "Chunk index $chunkIndex out of bounds (total $totalChunks)"
        }
        if (plaintextSize == 0L) return 0
        if (chunkIndex < totalChunks - 1) return chunkSize
        val rem = (plaintextSize % chunkSize.toLong()).toInt()
        return if (rem == 0) chunkSize else rem
    }

    fun getChunkEncryptedOffset(chunkIndex: Int, chunkSize: Int): Long {
        return HEADER_SIZE.toLong() + chunkIndex.toLong() * (chunkSize + AUTH_TAG_SIZE).toLong()
    }

    fun buildChunkNonce(noncePrefix: ByteArray, chunkIndex: Int): ByteArray {
        require(noncePrefix.size == NONCE_PREFIX_SIZE) { "Invalid nonce prefix" }
        val nonce = ByteArray(NONCE_SIZE)
        System.arraycopy(noncePrefix, 0, nonce, 0, NONCE_PREFIX_SIZE)
        ByteBuffer.wrap(nonce, 8, 4).order(ByteOrder.BIG_ENDIAN).putInt(chunkIndex)
        return nonce
    }

    fun buildChunkAad(cipherId: Byte, chunkIndex: Int, isFinal: Boolean): ByteArray {
        val aad = ByteArray(11)
        System.arraycopy(MAGIC, 0, aad, 0, MAGIC.size)
        aad[5] = cipherId
        ByteBuffer.wrap(aad, 6, 4).order(ByteOrder.BIG_ENDIAN).putInt(chunkIndex)
        aad[10] = if (isFinal) 0x01 else 0x00
        return aad
    }

    fun computeEncryptedRangeForPlaintextRange(
        header: Header,
        start: Long,
        end: Long,
    ): EncryptedChunkRange {
        require(header.plaintextSize > 0L) { "Cannot request byte range on empty file" }
        require(start >= 0L && end >= start && end < header.plaintextSize) {
            "Invalid plaintext range [$start, $end] for size ${header.plaintextSize}"
        }
        val cs = header.chunkSize.toLong()
        val firstChunk = (start / cs).toInt()
        val lastChunk = (end / cs).toInt()
        val encStart = getChunkEncryptedOffset(firstChunk, header.chunkSize)
        val lastPlainLen = getChunkPlaintextLength(header.plaintextSize, header.chunkSize, lastChunk)
        val lastEncStart = getChunkEncryptedOffset(lastChunk, header.chunkSize)
        val encEnd = lastEncStart + lastPlainLen.toLong() + AUTH_TAG_SIZE.toLong() - 1L
        val sliceStart = (start - firstChunk.toLong() * cs).toInt()
        return EncryptedChunkRange(
            firstChunk = firstChunk,
            lastChunk = lastChunk,
            encStart = encStart,
            encEnd = encEnd,
            sliceStart = sliceStart,
            totalPlaintextLength = end - start + 1L,
        )
    }
}
