package com.piks.android.crypto

import com.piks.android.data.api.DecryptedSearchPayload
import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.VaultKdfParams
import com.piks.android.data.api.VaultKeyBundle
import com.piks.android.data.api.VaultRotatePassphrasePayload
import com.piks.android.data.api.VaultSetupPayload
import kotlinx.serialization.json.Json
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.math.ec.rfc7748.X25519
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic primitives matching Piks web frontend (frontend/src/crypto/engine.ts & chunked.ts).
 */
object PiksCryptoEngine {
    val DEFAULT_KDF_PARAMS = VaultKdfParams(
        algorithm = "argon2id",
        timeCost = 3,
        memoryKiB = 32768,
        parallelism = 1,
    )

    private const val BASE32_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val aesGcmCipher: ThreadLocal<Cipher> = ThreadLocal.withInitial {
        Cipher.getInstance("AES/GCM/NoPadding")
    }

    private val cryptoWorkerCount: Int =
        Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

    private val cryptoPool: ExecutorService = Executors.newFixedThreadPool(
        cryptoWorkerCount,
        object : ThreadFactory {
            private val idx = AtomicInteger(1)
            override fun newThread(r: Runnable): Thread = Thread(r, "piks-crypto-${idx.getAndIncrement()}").apply {
                isDaemon = true
            }
        },
    )

    fun randomBytes(length: Int): ByteArray = ByteArray(length).also { secureRandom.nextBytes(it) }

    fun toBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun fromBase64(b64: String): ByteArray = Base64.getDecoder().decode(b64.trim())

    fun toBase64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun fromBase64Url(b64u: String): ByteArray =
        Base64.getUrlDecoder().decode(b64u.trim())

    fun bytesToHex(bytes: ByteArray): String {
        val hex = CharArray(bytes.size * 2)
        val chars = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = chars[v ushr 4]
            hex[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(hex)
    }

    fun sha256Hex(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(256 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return bytesToHex(digest.digest())
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return bytesToHex(digest.digest(bytes))
    }

    fun newAesKeySpec(keyBytes: ByteArray): SecretKeySpec = SecretKeySpec(keyBytes, "AES")

    fun aesGcmEncryptWithKey(
        secretKey: SecretKeySpec,
        nonce: ByteArray,
        plaintext: ByteArray,
        offset: Int = 0,
        length: Int = plaintext.size,
        aad: ByteArray? = null,
    ): ByteArray {
        val cipher = aesGcmCipher.get() ?: Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(plaintext, offset, length)
    }

    fun aesGcmDecryptWithKey(
        secretKey: SecretKeySpec,
        nonce: ByteArray,
        ciphertext: ByteArray,
        offset: Int = 0,
        length: Int = ciphertext.size,
        aad: ByteArray? = null,
    ): ByteArray {
        val cipher = aesGcmCipher.get() ?: Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext, offset, length)
    }

    fun aesGcmDecryptInto(
        secretKey: SecretKeySpec,
        nonce: ByteArray,
        input: ByteArray,
        inputOffset: Int,
        inputLength: Int,
        output: ByteArray,
        outputOffset: Int,
        aad: ByteArray? = null,
    ): Int {
        val cipher = aesGcmCipher.get() ?: Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(input, inputOffset, inputLength, output, outputOffset)
    }

    fun aesGcmEncrypt(
        keyBytes: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray? = null,
    ): ByteArray = aesGcmEncryptWithKey(newAesKeySpec(keyBytes), nonce, plaintext, 0, plaintext.size, aad)

    fun aesGcmDecrypt(
        keyBytes: ByteArray,
        nonce: ByteArray,
        ciphertext: ByteArray,
        aad: ByteArray? = null,
    ): ByteArray = aesGcmDecryptWithKey(newAesKeySpec(keyBytes), nonce, ciphertext, 0, ciphertext.size, aad)

    fun deriveKekFromPassphrase(
        passphrase: String,
        salt: ByteArray,
        params: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): ByteArray {
        val argonParams = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(params.timeCost)
            .withMemoryAsKB(params.memoryKiB)
            .withParallelism(params.parallelism)
            .withSalt(salt)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(argonParams)
        val out = ByteArray(32)
        generator.generateBytes(passphrase.toByteArray(Charsets.UTF_8), out)
        return out
    }

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message)
    }

    private fun hkdfSha256(ikm: ByteArray, info: String): ByteArray {
        val zeroSalt = ByteArray(32)
        val prk = hmacSha256(zeroSalt, ikm)
        val infoBytes = info.toByteArray(Charsets.UTF_8)
        val t1Input = ByteArray(infoBytes.size + 1)
        System.arraycopy(infoBytes, 0, t1Input, 0, infoBytes.size)
        t1Input[infoBytes.size] = 0x01
        return try {
            hmacSha256(prk, t1Input)
        } finally {
            prk.fill(0)
        }
    }

    /**
     * RFC 5869 HKDF-SHA256 with empty/zero salt, matching @noble/hashes/hkdf(sha256, mk, undefined, 'piks-dedup-v1', 32).
     */
    fun deriveDedupSubkey(masterKey: ByteArray): ByteArray = hkdfSha256(masterKey, "piks-dedup-v1")

    /**
     * RFC 5869 HKDF-SHA256 with zero salt and info "piks-search-index-v1" for zero-knowledge
     * cross-device encrypted Smart Search embeddings + OCR.
     */
    fun deriveSearchSubkey(masterKey: ByteArray): ByteArray = hkdfSha256(masterKey, "piks-search-index-v1")

    fun encryptSearchPayload(searchKey: ByteArray, payload: DecryptedSearchPayload): Pair<String, String> {
        val iv = randomBytes(12)
        val encoded = json.encodeToString(DecryptedSearchPayload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val cipher = aesGcmEncrypt(searchKey, iv, encoded, "piks-search-v1".toByteArray(Charsets.UTF_8))
        return toBase64(cipher) to toBase64(iv)
    }

    fun decryptSearchPayload(searchKey: ByteArray, encryptedBlobB64: String, ivB64: String): DecryptedSearchPayload {
        val plain = aesGcmDecrypt(
            searchKey,
            fromBase64(ivB64),
            fromBase64(encryptedBlobB64),
            "piks-search-v1".toByteArray(Charsets.UTF_8),
        )
        return json.decodeFromString(DecryptedSearchPayload.serializer(), plain.toString(Charsets.UTF_8))
    }

    /** L2-normalizes a float embedding vector to unit norm and quantizes to signed int8 [-127, 127]. */
    fun quantizeEmbeddingToInt8(floats: FloatArray): ByteArray {
        if (floats.isEmpty()) return ByteArray(0)
        var sumSq = 0.0
        for (v in floats) sumSq += v.toDouble() * v.toDouble()
        val norm = kotlin.math.max(kotlin.math.sqrt(sumSq), 1e-8)
        val out = ByteArray(floats.size)
        for (i in floats.indices) {
            val scaled = kotlin.math.round((floats[i] / norm) * 127.0).toInt().coerceIn(-127, 127)
            out[i] = scaled.toByte()
        }
        return out
    }

    /** Fast cosine similarity between a L2-normalized float query vector and a quantized int8 embedding. */
    fun cosineSimilarityInt8(queryUnit: FloatArray, quantizedInt8: ByteArray): Float {
        val n = queryUnit.size
        if (n == 0 || quantizedInt8.size != n) return -1f
        var dot = 0f
        for (i in 0 until n) {
            dot += queryUnit[i] * quantizedInt8[i].toFloat()
        }
        return dot / 127f
    }

    data class SplitKeyDerivation(
        val mpk: ByteArray,
        val authKey: ByteArray,
        val authKeyB64: String,
        val vaultKek: ByteArray,
    ) {
        fun wipe() {
            mpk.fill(0)
            authKey.fill(0)
            vaultKek.fill(0)
        }
    }

    fun deriveVaultKekFromMpk(mpk: ByteArray): ByteArray = hkdfSha256(mpk, "piks-vault-kek-v1")

    fun deriveSplitKeys(
        password: String,
        salt: ByteArray,
        params: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): SplitKeyDerivation {
        val mpk = deriveKekFromPassphrase(password, salt, params)
        val authKey = hkdfSha256(mpk, "piks-auth-login-v1")
        val vaultKek = deriveVaultKekFromMpk(mpk)
        return SplitKeyDerivation(
            mpk = mpk,
            authKey = authKey,
            authKeyB64 = toBase64(authKey),
            vaultKek = vaultKek,
        )
    }

    fun computeBlindDedupHash(dedupKey: ByteArray, plaintextSha256Hex: String): String {
        val mac = hmacSha256(dedupKey, plaintextSha256Hex.toByteArray(Charsets.UTF_8))
        return "blind:${bytesToHex(mac)}"
    }

    fun encodeRecoveryKey(rawKey: ByteArray): String {
        var bits = 0
        var value = 0
        val sb = StringBuilder()
        for (byte in rawKey) {
            value = (value shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(BASE32_ALPHABET[(value ushr bits) and 0x1F])
            }
        }
        if (bits > 0) {
            sb.append(BASE32_ALPHABET[(value shl (5 - bits)) and 0x1F])
        }
        return sb.toString().chunked(4).joinToString("-")
    }

    fun decodeRecoveryKey(formatted: String): ByteArray {
        val clean = formatted.uppercase().replace(Regex("[^A-Z0-9]"), "")
        var bits = 0
        var value = 0
        val bytes = ArrayList<Byte>(33)
        for (ch in clean) {
            val idx = BASE32_ALPHABET.indexOf(ch)
            require(idx != -1) { "Invalid character in recovery key: $ch" }
            value = (value shl 5) or idx
            bits += 5
            if (bits >= 8) {
                bits -= 8
                bytes.add(((value ushr bits) and 0xFF).toByte())
            }
        }
        require(bytes.size >= 32) { "Recovery key is incomplete" }
        return ByteArray(32) { bytes[it] }
    }

    data class CreatedVault(
        val masterKey: ByteArray,
        val recoveryKeyText: String,
        val setupPayload: VaultSetupPayload,
    )

    fun createVaultBundleWithKek(
        vaultKek: ByteArray,
        kdfSalt: ByteArray,
        kdfParams: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): CreatedVault {
        val masterKey = randomBytes(32)
        val wrapIv = randomBytes(12)
        val wrappedMk = aesGcmEncrypt(
            vaultKek,
            wrapIv,
            masterKey,
            "piks-mk-wrap-v1".toByteArray(Charsets.UTF_8),
        )

        val recoveryRaw = randomBytes(32)
        val recoveryWrapIv = randomBytes(12)
        val recoveryWrappedMk = aesGcmEncrypt(
            recoveryRaw,
            recoveryWrapIv,
            masterKey,
            "piks-mk-recovery-v1".toByteArray(Charsets.UTF_8),
        )
        val recoveryKeyText = encodeRecoveryKey(recoveryRaw)
        recoveryRaw.fill(0)

        val shareKp = generateShareKeypair()
        val (wrappedSharePriv, sharePrivIv) = wrapSharePrivateKey(masterKey, shareKp.privateKey)
        shareKp.privateKey.fill(0)

        return CreatedVault(
            masterKey = masterKey,
            recoveryKeyText = recoveryKeyText,
            setupPayload = VaultSetupPayload(
                kdfParams = kdfParams,
                kdfSaltB64 = toBase64(kdfSalt),
                wrappedMasterKeyB64 = toBase64(wrappedMk),
                wrapIvB64 = toBase64(wrapIv),
                recoveryWrappedMkB64 = toBase64(recoveryWrappedMk),
                recoveryWrapIvB64 = toBase64(recoveryWrapIv),
                sharePublicKeyB64 = toBase64(shareKp.publicKey),
                wrappedSharePrivateKeyB64 = wrappedSharePriv,
                sharePrivateKeyIvB64 = sharePrivIv,
            ),
        )
    }

    fun createVaultBundle(
        passphrase: String,
        kdfParams: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): CreatedVault {
        val kdfSalt = randomBytes(16)
        val kek = deriveKekFromPassphrase(passphrase, kdfSalt, kdfParams)
        return try {
            createVaultBundleWithKek(kek, kdfSalt, kdfParams)
        } finally {
            kek.fill(0)
        }
    }

    fun unwrapMasterKeyWithKek(bundle: VaultKeyBundle, vaultKek: ByteArray): ByteArray {
        return try {
            aesGcmDecrypt(
                vaultKek,
                fromBase64(bundle.wrapIvB64),
                fromBase64(bundle.wrappedMasterKeyB64),
                "piks-mk-wrap-v1".toByteArray(Charsets.UTF_8),
            )
        } catch (_: Exception) {
            throw IllegalArgumentException("Incorrect encryption passphrase")
        }
    }

    fun unwrapMasterKeyWithPassphrase(bundle: VaultKeyBundle, passphrase: String): ByteArray {
        val salt = fromBase64(bundle.kdfSaltB64)
        val mpk = deriveKekFromPassphrase(passphrase, salt, bundle.kdfParams)
        val splitKek = deriveVaultKekFromMpk(mpk)
        val iv = fromBase64(bundle.wrapIvB64)
        val wrapped = fromBase64(bundle.wrappedMasterKeyB64)
        val aad = "piks-mk-wrap-v1".toByteArray(Charsets.UTF_8)
        return try {
            // Dual-unwrap: try v1 Split-Key HKDF KEK first, then fall back to legacy/Option-1 raw MPK
            try {
                aesGcmDecrypt(splitKek, iv, wrapped, aad)
            } catch (_: Exception) {
                try {
                    aesGcmDecrypt(mpk, iv, wrapped, aad)
                } catch (_: Exception) {
                    throw IllegalArgumentException("Incorrect encryption passphrase")
                }
            }
        } finally {
            splitKek.fill(0)
            mpk.fill(0)
        }
    }

    fun rewrapMasterKeyWithKek(
        masterKey: ByteArray,
        vaultKek: ByteArray,
        kdfSalt: ByteArray,
        kdfParams: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): VaultRotatePassphrasePayload {
        val wrapIv = randomBytes(12)
        val wrappedMk = aesGcmEncrypt(
            vaultKek,
            wrapIv,
            masterKey,
            "piks-mk-wrap-v1".toByteArray(Charsets.UTF_8),
        )
        return VaultRotatePassphrasePayload(
            kdfParams = kdfParams,
            kdfSaltB64 = toBase64(kdfSalt),
            wrappedMasterKeyB64 = toBase64(wrappedMk),
            wrapIvB64 = toBase64(wrapIv),
        )
    }

    fun unwrapMasterKeyWithRecovery(bundle: VaultKeyBundle, recoveryKeyText: String): ByteArray {
        val wrappedB64 = bundle.recoveryWrappedMkB64
            ?: throw IllegalStateException("Recovery key is not configured for this vault")
        val ivB64 = bundle.recoveryWrapIvB64
            ?: throw IllegalStateException("Recovery key is not configured for this vault")
        val recoveryRaw = decodeRecoveryKey(recoveryKeyText)
        return try {
            aesGcmDecrypt(
                recoveryRaw,
                fromBase64(ivB64),
                fromBase64(wrappedB64),
                "piks-mk-recovery-v1".toByteArray(Charsets.UTF_8),
            )
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid recovery key")
        } finally {
            recoveryRaw.fill(0)
        }
    }

    fun rewrapMasterKeyForNewPassphrase(
        masterKey: ByteArray,
        newPassphrase: String,
        kdfParams: VaultKdfParams = DEFAULT_KDF_PARAMS,
    ): VaultRotatePassphrasePayload {
        val kdfSalt = randomBytes(16)
        val kek = deriveKekFromPassphrase(newPassphrase, kdfSalt, kdfParams)
        return try {
            val wrapIv = randomBytes(12)
            val wrappedMk = aesGcmEncrypt(
                kek,
                wrapIv,
                masterKey,
                "piks-mk-wrap-v1".toByteArray(Charsets.UTF_8),
            )
            VaultRotatePassphrasePayload(
                kdfParams = kdfParams,
                kdfSaltB64 = toBase64(kdfSalt),
                wrappedMasterKeyB64 = toBase64(wrappedMk),
                wrapIvB64 = toBase64(wrapIv),
            )
        } finally {
            kek.fill(0)
        }
    }

    fun wrapFileKey(masterKey: ByteArray, fileKey: ByteArray): Pair<String, String> {
        val iv = randomBytes(12)
        val wrapped = aesGcmEncrypt(
            masterKey,
            iv,
            fileKey,
            "piks-fek-wrap-v1".toByteArray(Charsets.UTF_8),
        )
        return toBase64(wrapped) to toBase64(iv)
    }

    fun unwrapFileKey(
        masterKey: ByteArray,
        encryptedFileKeyB64: String,
        fileKeyIvB64: String,
    ): ByteArray = aesGcmDecrypt(
        masterKey,
        fromBase64(fileKeyIvB64),
        fromBase64(encryptedFileKeyB64),
        "piks-fek-wrap-v1".toByteArray(Charsets.UTF_8),
    )

    fun encryptMetadata(
        fileKey: ByteArray,
        metadata: EncryptedMediaMetadata,
    ): Pair<String, String> {
        val iv = randomBytes(12)
        val encoded = json.encodeToString(EncryptedMediaMetadata.serializer(), metadata)
            .toByteArray(Charsets.UTF_8)
        val encrypted = aesGcmEncrypt(
            fileKey,
            iv,
            encoded,
            "piks-meta-v1".toByteArray(Charsets.UTF_8),
        )
        return toBase64(encrypted) to toBase64(iv)
    }

    fun decryptMetadata(
        fileKey: ByteArray,
        encryptedMetadataB64: String,
        metadataIvB64: String,
    ): EncryptedMediaMetadata {
        val decrypted = aesGcmDecrypt(
            fileKey,
            fromBase64(metadataIvB64),
            fromBase64(encryptedMetadataB64),
            "piks-meta-v1".toByteArray(Charsets.UTF_8),
        )
        return json.decodeFromString(
            EncryptedMediaMetadata.serializer(),
            decrypted.toString(Charsets.UTF_8),
        )
    }

    fun encryptBufferPiks1(
        plaintext: ByteArray,
        fileKey: ByteArray,
        chunkSize: Int = Piks1Format.DEFAULT_CHUNK_SIZE,
    ): ByteArray {
        val noncePrefix = randomBytes(Piks1Format.NONCE_PREFIX_SIZE)
        val header = Piks1Format.Header(
            cipherId = Piks1Format.CIPHER_AES_256_GCM,
            chunkSize = chunkSize,
            noncePrefix = noncePrefix,
            plaintextSize = plaintext.size.toLong(),
        )
        val headerBytes = Piks1Format.encodeHeader(header)
        val totalChunks = Piks1Format.getTotalChunks(plaintext.size.toLong(), chunkSize)
        val totalEncSize = Piks1Format.getEncryptedTotalSize(plaintext.size.toLong(), chunkSize).toInt()
        val output = ByteArray(totalEncSize)
        System.arraycopy(headerBytes, 0, output, 0, Piks1Format.HEADER_SIZE)

        var writeOffset = Piks1Format.HEADER_SIZE
        for (i in 0 until totalChunks) {
            val start = i * chunkSize
            val end = minOf(start + chunkSize, plaintext.size)
            val slice = if (start == 0 && end == plaintext.size) plaintext else plaintext.copyOfRange(start, end)
            val isFinal = i == totalChunks - 1
            val nonce = Piks1Format.buildChunkNonce(noncePrefix, i)
            val aad = Piks1Format.buildChunkAad(Piks1Format.CIPHER_AES_256_GCM, i, isFinal)
            val encChunk = aesGcmEncrypt(fileKey, nonce, slice, aad)
            System.arraycopy(encChunk, 0, output, writeOffset, encChunk.size)
            writeOffset += encChunk.size
        }
        return output
    }

    suspend fun encryptStreamPiks1(
        input: InputStream,
        plaintextSize: Long,
        fileKey: ByteArray,
        chunkSize: Int = Piks1Format.DEFAULT_CHUNK_SIZE,
        noncePrefix: ByteArray = randomBytes(Piks1Format.NONCE_PREFIX_SIZE),
        onSegment: suspend (ByteArray) -> Unit,
    ) {
        val header = Piks1Format.Header(
            cipherId = Piks1Format.CIPHER_AES_256_GCM,
            chunkSize = chunkSize,
            noncePrefix = noncePrefix,
            plaintextSize = plaintextSize,
        )
        onSegment(Piks1Format.encodeHeader(header))

        val totalChunks = Piks1Format.getTotalChunks(plaintextSize, chunkSize)
        val buffer = ByteArray(chunkSize)
        for (i in 0 until totalChunks) {
            val expectedLen = Piks1Format.getChunkPlaintextLength(plaintextSize, chunkSize, i)
            var filled = 0
            while (filled < expectedLen) {
                val read = input.read(buffer, filled, expectedLen - filled)
                if (read == -1) {
                    throw IllegalStateException("Unexpected EOF while encrypting chunk $i (expected $expectedLen, got $filled)")
                }
                filled += read
            }
            val plainSlice = if (expectedLen == buffer.size) buffer else buffer.copyOfRange(0, expectedLen)
            val isFinal = i == totalChunks - 1
            val nonce = Piks1Format.buildChunkNonce(noncePrefix, i)
            val aad = Piks1Format.buildChunkAad(Piks1Format.CIPHER_AES_256_GCM, i, isFinal)
            val encChunk = aesGcmEncrypt(fileKey, nonce, plainSlice, aad)
            onSegment(encChunk)
        }
    }

    /**
     * Streams and decrypts a PIKS1 encrypted InputStream chunk-by-chunk directly into OutputStream
     * using constant memory (~1 chunk) so multi-hundred-MB videos never OOM.
     */
    fun decryptStreamPiks1(
        input: InputStream,
        output: OutputStream,
        fileKey: ByteArray,
        onProgress: (bytesWritten: Long, totalPlainBytes: Long) -> Unit = { _, _ -> },
    ): Piks1Format.Header {
        val headerBytes = ByteArray(Piks1Format.HEADER_SIZE)
        readFully(input, headerBytes, Piks1Format.HEADER_SIZE)
        val header = Piks1Format.decodeHeader(headerBytes)
        val totalChunks = Piks1Format.getTotalChunks(header.plaintextSize, header.chunkSize)
        val maxEncChunk = header.chunkSize + Piks1Format.AUTH_TAG_SIZE
        val encBuffer = ByteArray(maxEncChunk)
        val secretKey = newAesKeySpec(fileKey)

        var totalWritten = 0L
        for (i in 0 until totalChunks) {
            val plainLen = Piks1Format.getChunkPlaintextLength(header.plaintextSize, header.chunkSize, i)
            val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
            readFully(input, encBuffer, encLen)
            val isFinal = i == totalChunks - 1
            val nonce = Piks1Format.buildChunkNonce(header.noncePrefix, i)
            val aad = Piks1Format.buildChunkAad(header.cipherId, i, isFinal)
            val plainChunk = aesGcmDecryptWithKey(secretKey, nonce, encBuffer, 0, encLen, aad)
            if (plainChunk.isNotEmpty()) {
                output.write(plainChunk)
                totalWritten += plainChunk.size.toLong()
            }
            onProgress(totalWritten, header.plaintextSize)
        }
        output.flush()
        return header
    }

    private fun readFully(input: InputStream, target: ByteArray, length: Int) {
        var offset = 0
        while (offset < length) {
            val read = input.read(target, offset, length - offset)
            if (read == -1) {
                throw IllegalStateException("Unexpected EOF in PIKS1 stream (expected $length bytes, got $offset)")
            }
            offset += read
        }
    }

    fun decryptBufferPiks1(ciphertext: ByteArray, fileKey: ByteArray): ByteArray {
        val header = Piks1Format.decodeHeader(ciphertext)
        val expectedTotal = Piks1Format.getEncryptedTotalSize(header.plaintextSize, header.chunkSize)
        require(ciphertext.size.toLong() == expectedTotal) {
            "Encrypted size mismatch: expected $expectedTotal bytes, got ${ciphertext.size}"
        }
        val totalChunks = Piks1Format.getTotalChunks(header.plaintextSize, header.chunkSize)
        val output = ByteArray(header.plaintextSize.toInt())
        val secretKey = newAesKeySpec(fileKey)

        if (totalChunks == 1) {
            val plainLen = Piks1Format.getChunkPlaintextLength(header.plaintextSize, header.chunkSize, 0)
            val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
            val nonce = Piks1Format.buildChunkNonce(header.noncePrefix, 0)
            val aad = Piks1Format.buildChunkAad(header.cipherId, 0, true)
            aesGcmDecryptInto(secretKey, nonce, ciphertext, Piks1Format.HEADER_SIZE, encLen, output, 0, aad)
            return output
        }

        // Parallel zero-copy decryption across CPU cores directly into disjoint output slices
        val encStride = header.chunkSize + Piks1Format.AUTH_TAG_SIZE
        val futures = Array(totalChunks) { i ->
            cryptoPool.submit(
                Callable {
                    val plainLen = Piks1Format.getChunkPlaintextLength(header.plaintextSize, header.chunkSize, i)
                    val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
                    val readOffset = Piks1Format.HEADER_SIZE + i * encStride
                    val writeOffset = i * header.chunkSize
                    val isFinal = i == totalChunks - 1
                    val nonce = Piks1Format.buildChunkNonce(header.noncePrefix, i)
                    val aad = Piks1Format.buildChunkAad(header.cipherId, i, isFinal)
                    aesGcmDecryptInto(
                        secretKey = secretKey,
                        nonce = nonce,
                        input = ciphertext,
                        inputOffset = readOffset,
                        inputLength = encLen,
                        output = output,
                        outputOffset = writeOffset,
                        aad = aad,
                    )
                },
            )
        }

        var firstError: Throwable? = null
        for (f in futures) {
            try {
                f.get()
            } catch (e: ExecutionException) {
                if (firstError == null) firstError = e.cause ?: e
            } catch (e: Throwable) {
                if (firstError == null) firstError = e
            }
        }
        firstError?.let { throw it }
        return output
    }

    /**
     * Random-access plaintext byte range decryption [start, end] (inclusive) matching the web Service Worker.
     */
    fun decryptRangePiks1(
        header: Piks1Format.Header,
        fileKey: ByteArray,
        start: Long,
        end: Long,
        fetchEncryptedRange: (encStart: Long, encEnd: Long) -> ByteArray,
    ): ByteArray {
        val rangeInfo = Piks1Format.computeEncryptedRangeForPlaintextRange(header, start, end)
        val encBytes = fetchEncryptedRange(rangeInfo.encStart, rangeInfo.encEnd)
        val totalChunks = Piks1Format.getTotalChunks(header.plaintextSize, header.chunkSize)

        val out = ByteArray(rangeInfo.totalPlaintextLength.toInt())
        var readOffset = 0
        var writeOffset = 0

        for (c in rangeInfo.firstChunk..rangeInfo.lastChunk) {
            val plainLen = Piks1Format.getChunkPlaintextLength(header.plaintextSize, header.chunkSize, c)
            val encLen = plainLen + Piks1Format.AUTH_TAG_SIZE
            val encChunk = encBytes.copyOfRange(readOffset, readOffset + encLen)
            val isFinal = c == totalChunks - 1
            val nonce = Piks1Format.buildChunkNonce(header.noncePrefix, c)
            val aad = Piks1Format.buildChunkAad(header.cipherId, c, isFinal)
            val plainChunk = aesGcmDecrypt(fileKey, nonce, encChunk, aad)
            readOffset += encLen

            val localStart = if (c == rangeInfo.firstChunk) rangeInfo.sliceStart else 0
            val remaining = out.size - writeOffset
            val take = minOf(plainChunk.size - localStart, remaining)
            System.arraycopy(plainChunk, localStart, out, writeOffset, take)
            writeOffset += take
        }
        return out
    }

    // ==================== ALBUM SHARING ZERO-KNOWLEDGE CRYPTO (X25519 + ASK) ====================

    data class ShareKeypair(
        val publicKey: ByteArray,
        val privateKey: ByteArray,
    )

    data class RecipientWrappedAsk(
        val wrappedAskB64: String,
        val askIvB64: String,
        val ephemeralPubB64: String,
    )

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val prk = hmacSha256(salt, ikm)
        val t1Input = ByteArray(info.size + 1)
        System.arraycopy(info, 0, t1Input, 0, info.size)
        t1Input[info.size] = 0x01
        return hmacSha256(prk, t1Input)
    }

    fun generateShareKeypair(): ShareKeypair {
        val priv = ByteArray(X25519.SCALAR_SIZE)
        X25519.generatePrivateKey(secureRandom, priv)
        val pub = ByteArray(X25519.POINT_SIZE)
        X25519.generatePublicKey(priv, 0, pub, 0)
        return ShareKeypair(publicKey = pub, privateKey = priv)
    }

    fun wrapSharePrivateKey(masterKey: ByteArray, privateKey: ByteArray): Pair<String, String> {
        val iv = randomBytes(12)
        val wrapped = aesGcmEncrypt(
            masterKey,
            iv,
            privateKey,
            "piks-share-priv-v1".toByteArray(Charsets.UTF_8),
        )
        return toBase64(wrapped) to toBase64(iv)
    }

    fun unwrapSharePrivateKey(
        masterKey: ByteArray,
        wrappedSharePrivateKeyB64: String,
        sharePrivateKeyIvB64: String,
    ): ByteArray = aesGcmDecrypt(
        masterKey,
        fromBase64(sharePrivateKeyIvB64),
        fromBase64(wrappedSharePrivateKeyB64),
        "piks-share-priv-v1".toByteArray(Charsets.UTF_8),
    )

    fun generateAlbumShareKey(): ByteArray = randomBytes(32)

    fun wrapAlbumShareKeyForOwner(masterKey: ByteArray, albumShareKey: ByteArray): Pair<String, String> {
        val iv = randomBytes(12)
        val wrapped = aesGcmEncrypt(
            masterKey,
            iv,
            albumShareKey,
            "piks-owner-ask-v1".toByteArray(Charsets.UTF_8),
        )
        return toBase64(wrapped) to toBase64(iv)
    }

    fun unwrapAlbumShareKeyForOwner(
        masterKey: ByteArray,
        ownerWrappedAskB64: String,
        ownerAskIvB64: String,
    ): ByteArray = aesGcmDecrypt(
        masterKey,
        fromBase64(ownerAskIvB64),
        fromBase64(ownerWrappedAskB64),
        "piks-owner-ask-v1".toByteArray(Charsets.UTF_8),
    )

    fun wrapAlbumShareKeyForRecipient(
        recipientPublicKeyB64: String,
        albumShareKey: ByteArray,
    ): RecipientWrappedAsk {
        val recipientPub = fromBase64(recipientPublicKeyB64)
        require(recipientPub.size == X25519.POINT_SIZE) { "Invalid recipient X25519 public key length" }
        val eph = generateShareKeypair()
        val sharedSecret = ByteArray(X25519.POINT_SIZE)
        val ok = X25519.calculateAgreement(eph.privateKey, 0, recipientPub, 0, sharedSecret, 0)
        eph.privateKey.fill(0)
        require(ok) { "Invalid X25519 key agreement" }

        val salt = ByteArray(eph.publicKey.size + recipientPub.size)
        System.arraycopy(eph.publicKey, 0, salt, 0, eph.publicKey.size)
        System.arraycopy(recipientPub, 0, salt, eph.publicKey.size, recipientPub.size)

        val aad = "piks-ask-recipient-v1".toByteArray(Charsets.UTF_8)
        val wrapKey = hkdfSha256(sharedSecret, salt, aad)
        sharedSecret.fill(0)

        val iv = randomBytes(12)
        val wrapped = try {
            aesGcmEncrypt(wrapKey, iv, albumShareKey, aad)
        } finally {
            wrapKey.fill(0)
        }

        return RecipientWrappedAsk(
            wrappedAskB64 = toBase64(wrapped),
            askIvB64 = toBase64(iv),
            ephemeralPubB64 = toBase64(eph.publicKey),
        )
    }

    fun unwrapAlbumShareKeyForRecipient(
        myPrivateKey: ByteArray,
        myPublicKey: ByteArray,
        wrappedAskB64: String,
        askIvB64: String,
        ephemeralPubB64: String,
    ): ByteArray {
        val ephPub = fromBase64(ephemeralPubB64)
        require(ephPub.size == X25519.POINT_SIZE) { "Invalid ephemeral X25519 public key length" }
        val sharedSecret = ByteArray(X25519.POINT_SIZE)
        val ok = X25519.calculateAgreement(myPrivateKey, 0, ephPub, 0, sharedSecret, 0)
        require(ok) { "Invalid X25519 key agreement" }

        val salt = ByteArray(ephPub.size + myPublicKey.size)
        System.arraycopy(ephPub, 0, salt, 0, ephPub.size)
        System.arraycopy(myPublicKey, 0, salt, ephPub.size, myPublicKey.size)

        val aad = "piks-ask-recipient-v1".toByteArray(Charsets.UTF_8)
        val wrapKey = hkdfSha256(sharedSecret, salt, aad)
        sharedSecret.fill(0)

        return try {
            aesGcmDecrypt(wrapKey, fromBase64(askIvB64), fromBase64(wrappedAskB64), aad)
        } finally {
            wrapKey.fill(0)
        }
    }

    fun wrapFileKeyForAlbum(albumShareKey: ByteArray, fileKey: ByteArray): Pair<String, String> {
        val iv = randomBytes(12)
        val wrapped = aesGcmEncrypt(
            albumShareKey,
            iv,
            fileKey,
            "piks-album-fek-v1".toByteArray(Charsets.UTF_8),
        )
        return toBase64(wrapped) to toBase64(iv)
    }

    fun unwrapFileKeyForAlbum(
        albumShareKey: ByteArray,
        wrappedFekB64: String,
        fekIvB64: String,
    ): ByteArray = aesGcmDecrypt(
        albumShareKey,
        fromBase64(fekIvB64),
        fromBase64(wrappedFekB64),
        "piks-album-fek-v1".toByteArray(Charsets.UTF_8),
    )
}
