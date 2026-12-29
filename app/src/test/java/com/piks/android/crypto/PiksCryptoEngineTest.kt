package com.piks.android.crypto

import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.MediaExifInfo
import com.piks.android.data.api.VaultKdfParams
import com.piks.android.data.api.VaultKeyBundle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class PiksCryptoEngineTest {

    @Test
    fun headerEncodeDecodeRoundTrip() {
        val noncePrefix = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val header = Piks1Format.Header(
            cipherId = Piks1Format.CIPHER_AES_256_GCM,
            chunkSize = Piks1Format.DEFAULT_CHUNK_SIZE,
            noncePrefix = noncePrefix,
            plaintextSize = 9_876_543_210L,
        )
        val encoded = Piks1Format.encodeHeader(header)
        assertEquals(32, encoded.size)
        assertEquals('P'.code.toByte(), encoded[0])
        assertEquals('I'.code.toByte(), encoded[1])
        assertEquals('K'.code.toByte(), encoded[2])
        assertEquals('S'.code.toByte(), encoded[3])
        assertEquals(0x01.toByte(), encoded[4])

        val decoded = Piks1Format.decodeHeader(encoded)
        assertEquals(header, decoded)
    }

    @Test
    fun chunkBufferAndStreamEncryptDecryptMatch() = runBlocking {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val chunkSize = 8192
        val plaintext = ByteArray(25_000) { ((it * 31 + 7) and 0xFF).toByte() }

        val encrypted = PiksCryptoEngine.encryptBufferPiks1(plaintext, fileKey, chunkSize)
        val expectedSize = Piks1Format.getEncryptedTotalSize(plaintext.size.toLong(), chunkSize)
        assertEquals(expectedSize, encrypted.size.toLong())

        val decrypted = PiksCryptoEngine.decryptBufferPiks1(encrypted, fileKey)
        assertArrayEquals(plaintext, decrypted)

        // Streaming encryption with same nonce prefix must produce byte-identical ciphertext
        val header = Piks1Format.decodeHeader(encrypted)
        val streamed = ByteArrayOutputStream()
        PiksCryptoEngine.encryptStreamPiks1(
            input = ByteArrayInputStream(plaintext),
            plaintextSize = plaintext.size.toLong(),
            fileKey = fileKey,
            chunkSize = chunkSize,
            noncePrefix = header.noncePrefix,
        ) { segment ->
            streamed.write(segment)
        }
        assertArrayEquals(encrypted, streamed.toByteArray())
    }

    @Test
    fun emptyFileProducesAuthenticatedSingleChunk() {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val encrypted = PiksCryptoEngine.encryptBufferPiks1(ByteArray(0), fileKey, 4096)
        assertEquals(32 + 16, encrypted.size)
        val decrypted = PiksCryptoEngine.decryptBufferPiks1(encrypted, fileKey)
        assertEquals(0, decrypted.size)
    }

    @Test
    fun randomAccessRangeDecryptionAcrossChunkBoundaries() {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val chunkSize = 4096
        val plaintext = ByteArray(15_000) { (it % 251).toByte() }
        val encrypted = PiksCryptoEngine.encryptBufferPiks1(plaintext, fileKey, chunkSize)
        val header = Piks1Format.decodeHeader(encrypted)

        // Span chunks 0, 1, and 2 (mid-chunk start and mid-chunk end)
        val start = 3900L
        val end = 9100L
        val decryptedRange = PiksCryptoEngine.decryptRangePiks1(
            header = header,
            fileKey = fileKey,
            start = start,
            end = end,
        ) { encStart, encEnd ->
            encrypted.copyOfRange(encStart.toInt(), encEnd.toInt() + 1)
        }

        val expectedSlice = plaintext.copyOfRange(start.toInt(), end.toInt() + 1)
        assertArrayEquals(expectedSlice, decryptedRange)
    }

    @Test
    fun vaultPassphraseAndRecoveryKeyRoundTrip() {
        // Use lighter Argon2id memory in unit test for speed while exercising full Argon2id code path
        val testParams = VaultKdfParams(
            algorithm = "argon2id",
            timeCost = 2,
            memoryKiB = 4096,
            parallelism = 1,
        )
        val created = PiksCryptoEngine.createVaultBundle("correct horse battery staple", testParams)
        val bundle = VaultKeyBundle(
            keyVersion = 1,
            kdfParams = created.setupPayload.kdfParams,
            kdfSaltB64 = created.setupPayload.kdfSaltB64,
            wrappedMasterKeyB64 = created.setupPayload.wrappedMasterKeyB64,
            wrapIvB64 = created.setupPayload.wrapIvB64,
            recoveryWrappedMkB64 = created.setupPayload.recoveryWrappedMkB64,
            recoveryWrapIvB64 = created.setupPayload.recoveryWrapIvB64,
        )

        val unwrappedByPass = PiksCryptoEngine.unwrapMasterKeyWithPassphrase(bundle, "correct horse battery staple")
        assertArrayEquals(created.masterKey, unwrappedByPass)

        val unwrappedByRecovery = PiksCryptoEngine.unwrapMasterKeyWithRecovery(bundle, created.recoveryKeyText)
        assertArrayEquals(created.masterKey, unwrappedByRecovery)

        // Rotate passphrase
        val rotated = PiksCryptoEngine.rewrapMasterKeyForNewPassphrase(created.masterKey, "new-strong-passphrase", testParams)
        val rotatedBundle = bundle.copy(
            keyVersion = 2,
            kdfSaltB64 = rotated.kdfSaltB64,
            wrappedMasterKeyB64 = rotated.wrappedMasterKeyB64,
            wrapIvB64 = rotated.wrapIvB64,
        )
        val unwrappedAfterRotate = PiksCryptoEngine.unwrapMasterKeyWithPassphrase(rotatedBundle, "new-strong-passphrase")
        assertArrayEquals(created.masterKey, unwrappedAfterRotate)
    }

    @Test
    fun metadataWrappingAndBlindDedupHashDeterministic() {
        val masterKey = PiksCryptoEngine.randomBytes(32)
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val (wrappedFek, fekIv) = PiksCryptoEngine.wrapFileKey(masterKey, fileKey)
        val unwrappedFek = PiksCryptoEngine.unwrapFileKey(masterKey, wrappedFek, fekIv)
        assertArrayEquals(fileKey, unwrappedFek)

        val meta = EncryptedMediaMetadata(
            filename = "IMG_2026.jpg",
            mimeType = "image/jpeg",
            originalSize = 1_234_567L,
            exif = MediaExifInfo(cameraMake = "Google", cameraModel = "Pixel 9 Pro", iso = 200),
            tags = listOf("travel", "family"),
        )
        val (encMeta, metaIv) = PiksCryptoEngine.encryptMetadata(fileKey, meta)
        val decMeta = PiksCryptoEngine.decryptMetadata(fileKey, encMeta, metaIv)
        assertEquals(meta, decMeta)

        val dedupKey = PiksCryptoEngine.deriveDedupSubkey(masterKey)
        val sha = PiksCryptoEngine.sha256Hex("hello piks".toByteArray())
        val h1 = PiksCryptoEngine.computeBlindDedupHash(dedupKey, sha)
        val h2 = PiksCryptoEngine.computeBlindDedupHash(dedupKey, sha)
        assertTrue(h1.startsWith("blind:"))
        assertEquals(6 + 64, h1.length)
        assertEquals(h1, h2)

        val otherDedupKey = PiksCryptoEngine.deriveDedupSubkey(PiksCryptoEngine.randomBytes(32))
        assertNotEquals(h1, PiksCryptoEngine.computeBlindDedupHash(otherDedupKey, sha))
    }

    @Test
    fun recoveryKeyEncodingFormatAndDecode() {
        val raw = ByteArray(32) { (it * 7 + 3).toByte() }
        val encoded = PiksCryptoEngine.encodeRecoveryKey(raw)
        assertTrue(encoded.contains("-"))
        val decoded = PiksCryptoEngine.decodeRecoveryKey(encoded.lowercase().replace("-", " "))
        assertArrayEquals(raw, decoded)
    }

    @Test
    fun goldenCrossPlatformVectorsMatchWebCrypto() = runBlocking {
        val mk = ByteArray(32) { 0x42 }
        val dedupKey = PiksCryptoEngine.deriveDedupSubkey(mk)
        assertEquals(
            "cd2cf3791ad4314a4f14d27e2fdcebfd5660768d8fa3b20433cee17518c8beb2",
            PiksCryptoEngine.bytesToHex(dedupKey),
        )

        val plainSha = PiksCryptoEngine.sha256Hex("hello piks".toByteArray(Charsets.UTF_8))
        val blind = PiksCryptoEngine.computeBlindDedupHash(dedupKey, plainSha)
        assertEquals(
            "blind:bf59d2b4961d802940c9068712357e3b6f36af46954984c559aadd42ce1393cc",
            blind,
        )

        val noncePrefix = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val out = ByteArrayOutputStream()
        PiksCryptoEngine.encryptStreamPiks1(
            input = ByteArrayInputStream("hello piks".toByteArray(Charsets.UTF_8)),
            plaintextSize = 10L,
            fileKey = mk,
            chunkSize = 4096,
            noncePrefix = noncePrefix,
        ) { seg -> out.write(seg) }

        val expectedPiks1Hex =
            "50494b530101000010000102030405060708000000000000000a00000000000016d223d5408ee96f712b22c73d4ee6223e9163425bdd621d1507"
        assertEquals(expectedPiks1Hex, PiksCryptoEngine.bytesToHex(out.toByteArray()))

        val decrypted = PiksCryptoEngine.decryptBufferPiks1(out.toByteArray(), mk)
        assertEquals("hello piks", decrypted.toString(Charsets.UTF_8))
    }

    @Test
    fun streamingDecryptionMatchesMultiChunkPlaintextAndRejectsTamper() {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val chunkSize = 4096
        val plaintext = ByteArray(19_500) { ((it * 13 + 5) and 0xFF).toByte() }
        val encrypted = PiksCryptoEngine.encryptBufferPiks1(plaintext, fileKey, chunkSize)

        val out = ByteArrayOutputStream()
        var lastWritten = 0L
        var reportedTotal = 0L
        PiksCryptoEngine.decryptStreamPiks1(
            input = ByteArrayInputStream(encrypted),
            output = out,
            fileKey = fileKey,
        ) { written, total ->
            lastWritten = written
            reportedTotal = total
        }
        assertArrayEquals(plaintext, out.toByteArray())
        assertEquals(plaintext.size.toLong(), lastWritten)
        assertEquals(plaintext.size.toLong(), reportedTotal)

        // Tamper a byte inside chunk 2 and confirm AEAD authentication rejects it
        val tampered = encrypted.copyOf()
        tampered[tampered.size - 20] = (tampered[tampered.size - 20].toInt() xor 0xFF).toByte()
        var failed = false
        try {
            PiksCryptoEngine.decryptStreamPiks1(
                input = ByteArrayInputStream(tampered),
                output = ByteArrayOutputStream(),
                fileKey = fileKey,
            )
        } catch (_: Exception) {
            failed = true
        }
        assertTrue("Expected tamper detection failure", failed)
    }

    @Test
    fun albumShareKeyAndX25519WrappingRoundTrips() {
        val aliceMk = PiksCryptoEngine.randomBytes(32)
        val bobMk = PiksCryptoEngine.randomBytes(32)
        val bobKp = PiksCryptoEngine.generateShareKeypair()

        // Bob wraps & unwraps his X25519 private key with his MK
        val (wrappedPriv, privIv) = PiksCryptoEngine.wrapSharePrivateKey(bobMk, bobKp.privateKey)
        val unwrappedPriv = PiksCryptoEngine.unwrapSharePrivateKey(bobMk, wrappedPriv, privIv)
        assertArrayEquals(bobKp.privateKey, unwrappedPriv)

        // Alice generates ASK, wraps for herself & encodes #k fragment
        val ask = PiksCryptoEngine.generateAlbumShareKey()
        val (ownerWrap, ownerIv) = PiksCryptoEngine.wrapAlbumShareKeyForOwner(aliceMk, ask)
        val ownerUnwrapped = PiksCryptoEngine.unwrapAlbumShareKeyForOwner(aliceMk, ownerWrap, ownerIv)
        assertArrayEquals(ask, ownerUnwrapped)

        val fragment = PiksCryptoEngine.toBase64Url(ask)
        assertTrue(!fragment.contains("+") && !fragment.contains("/") && !fragment.contains("="))
        assertArrayEquals(ask, PiksCryptoEngine.fromBase64Url(fragment))

        // Alice wraps ASK for Bob's X25519 public key
        val recipWrap = PiksCryptoEngine.wrapAlbumShareKeyForRecipient(
            PiksCryptoEngine.toBase64(bobKp.publicKey),
            ask,
        )
        val bobAsk = PiksCryptoEngine.unwrapAlbumShareKeyForRecipient(
            bobKp.privateKey,
            bobKp.publicKey,
            recipWrap.wrappedAskB64,
            recipWrap.askIvB64,
            recipWrap.ephemeralPubB64,
        )
        assertArrayEquals(ask, bobAsk)

        // Per-album FEK wrapped with ASK can be unwrapped by Bob
        val fek = PiksCryptoEngine.randomBytes(32)
        val (wrappedFek, fekIv) = PiksCryptoEngine.wrapFileKeyForAlbum(ask, fek)
        val bobFek = PiksCryptoEngine.unwrapFileKeyForAlbum(bobAsk, wrappedFek, fekIv)
        assertArrayEquals(fek, bobFek)
    }

    @Test
    fun parallelMultiChunkDecryptionHandlesManyChunksAndRejectsMidChunkTamper() {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val chunkSize = 4096
        // 12 chunks + partial tail exercises parallel worker pool across all threads
        val plaintext = ByteArray(chunkSize * 12 + 333) { ((it * 29 + 11) and 0xFF).toByte() }
        val encrypted = PiksCryptoEngine.encryptBufferPiks1(plaintext, fileKey, chunkSize)

        val decrypted = PiksCryptoEngine.decryptBufferPiks1(encrypted, fileKey)
        assertArrayEquals(plaintext, decrypted)

        // Flip a bit inside chunk 7 and confirm parallel decryption propagates AEAD failure
        val tampered = encrypted.copyOf()
        val chunk7Offset = Piks1Format.getChunkEncryptedOffset(7, chunkSize).toInt() + 100
        tampered[chunk7Offset] = (tampered[chunk7Offset].toInt() xor 0x01).toByte()
        var failed = false
        try {
            PiksCryptoEngine.decryptBufferPiks1(tampered, fileKey)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue("Expected parallel chunk tamper detection", failed)
    }

    @Test
    fun splitKeyDerivationAndDualUnwrapWorkAcrossV1AndLegacy() {
        val fastKdf = VaultKdfParams(algorithm = "argon2id", timeCost = 1, memoryKiB = 1024, parallelism = 1)
        val salt = PiksCryptoEngine.randomBytes(16)
        val derived = PiksCryptoEngine.deriveSplitKeys("single-password-123", salt, fastKdf)
        assertEquals(32, derived.authKey.size)
        assertEquals(32, derived.vaultKek.size)
        assertNotEquals(
            PiksCryptoEngine.bytesToHex(derived.authKey),
            PiksCryptoEngine.bytesToHex(derived.vaultKek),
        )

        val created = PiksCryptoEngine.createVaultBundleWithKek(derived.vaultKek, salt, fastKdf)
        val bundle = VaultKeyBundle(
            keyVersion = 1,
            kdfParams = created.setupPayload.kdfParams,
            kdfSaltB64 = created.setupPayload.kdfSaltB64,
            wrappedMasterKeyB64 = created.setupPayload.wrappedMasterKeyB64,
            wrapIvB64 = created.setupPayload.wrapIvB64,
            recoveryWrappedMkB64 = created.setupPayload.recoveryWrappedMkB64,
            recoveryWrapIvB64 = created.setupPayload.recoveryWrapIvB64,
            sharePublicKeyB64 = created.setupPayload.sharePublicKeyB64,
            wrappedSharePrivateKeyB64 = created.setupPayload.wrappedSharePrivateKeyB64,
            sharePrivateKeyIvB64 = created.setupPayload.sharePrivateKeyIvB64,
        )

        // Direct KEK unwrap (used on v1 login with 0 extra Argon2id)
        assertArrayEquals(created.masterKey, PiksCryptoEngine.unwrapMasterKeyWithKek(bundle, derived.vaultKek))
        // Dual-unwrap via passphrase
        assertArrayEquals(created.masterKey, PiksCryptoEngine.unwrapMasterKeyWithPassphrase(bundle, "single-password-123"))
        // Recovery key unwrap
        assertArrayEquals(created.masterKey, PiksCryptoEngine.unwrapMasterKeyWithRecovery(bundle, created.recoveryKeyText))

        // Atomic password rotation preserves MK
        val nextSalt = PiksCryptoEngine.randomBytes(16)
        val nextDerived = PiksCryptoEngine.deriveSplitKeys("rotated-password-456", nextSalt, fastKdf)
        val rotated = PiksCryptoEngine.rewrapMasterKeyWithKek(created.masterKey, nextDerived.vaultKek, nextSalt, fastKdf)
        val rotatedBundle = bundle.copy(
            kdfParams = rotated.kdfParams,
            kdfSaltB64 = rotated.kdfSaltB64,
            wrappedMasterKeyB64 = rotated.wrappedMasterKeyB64,
            wrapIvB64 = rotated.wrapIvB64,
        )
        assertArrayEquals(created.masterKey, PiksCryptoEngine.unwrapMasterKeyWithPassphrase(rotatedBundle, "rotated-password-456"))

        // Legacy v0 / Option-1 raw MPK bundle still unwraps cleanly
        val legacy = PiksCryptoEngine.createVaultBundle("legacy-vault-pass", fastKdf)
        val legacyBundle = VaultKeyBundle(
            keyVersion = 1,
            kdfParams = legacy.setupPayload.kdfParams,
            kdfSaltB64 = legacy.setupPayload.kdfSaltB64,
            wrappedMasterKeyB64 = legacy.setupPayload.wrappedMasterKeyB64,
            wrapIvB64 = legacy.setupPayload.wrapIvB64,
        )
        assertArrayEquals(legacy.masterKey, PiksCryptoEngine.unwrapMasterKeyWithPassphrase(legacyBundle, "legacy-vault-pass"))
        derived.wipe()
        nextDerived.wipe()
    }

    @Test
    fun searchSubkeyEncryptionAndInt8CosineSimilarityRoundTrip() {
        val mk = PiksCryptoEngine.randomBytes(32)
        val searchKey = PiksCryptoEngine.deriveSearchSubkey(mk)
        assertEquals(32, searchKey.size)
        assertNotEquals(
            PiksCryptoEngine.bytesToHex(searchKey),
            PiksCryptoEngine.bytesToHex(PiksCryptoEngine.deriveDedupSubkey(mk)),
        )

        val vecA = FloatArray(512) { i -> if (i % 2 == 0) 1.0f else 0.25f }
        val vecB = FloatArray(512) { i -> if (i % 2 == 0) -1.0f else 0.25f }
        val qA = PiksCryptoEngine.quantizeEmbeddingToInt8(vecA)
        assertEquals(512, qA.size)

        val normA = kotlin.math.sqrt(vecA.sumOf { (it * it).toDouble() }).toFloat()
        val unitA = FloatArray(512) { i -> vecA[i] / normA }
        val normB = kotlin.math.sqrt(vecB.sumOf { (it * it).toDouble() }).toFloat()
        val unitB = FloatArray(512) { i -> vecB[i] / normB }

        val simSame = PiksCryptoEngine.cosineSimilarityInt8(unitA, qA)
        val simDiff = PiksCryptoEngine.cosineSimilarityInt8(unitB, qA)
        assertTrue("Expected high similarity for same vector, got $simSame", simSame > 0.99f)
        assertTrue("Expected negative similarity for opposite vector, got $simDiff", simDiff < 0f)

        val payload = com.piks.android.data.api.DecryptedSearchPayload(
            v = 1,
            model = "mobileclip-s0-v1",
            vecB64 = PiksCryptoEngine.toBase64(qA),
            ocr = "Coffee Shop Receipt $4.50",
        )
        val (blob, iv) = PiksCryptoEngine.encryptSearchPayload(searchKey, payload)
        val dec = PiksCryptoEngine.decryptSearchPayload(searchKey, blob, iv)
        assertEquals(payload, dec)
    }
}
