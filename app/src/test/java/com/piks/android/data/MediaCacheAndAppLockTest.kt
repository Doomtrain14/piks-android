package com.piks.android.data

import com.piks.android.crypto.Piks1Format
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.PinHasher
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.media.PiksEncryptedDataSource
import com.piks.android.media.PiksMediaCache
import com.piks.android.ui.theme.PIKS_ACCENT_PRESETS
import com.piks.android.ui.theme.PiksDarkTokens
import com.piks.android.ui.theme.PiksLightTokens
import com.piks.android.ui.theme.applyAccentToTokens
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger

class MediaCacheAndAppLockTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mediaCacheLruEvictionAndAdjustableLimit() {
        var maxBytes = 2500L
        val cache = PiksMediaCache(tempFolder.newFolder("cache")) { maxBytes }

        val a = ByteArray(1000) { 1 }
        val b = ByteArray(1000) { 2 }
        val c = ByteArray(1000) { 3 }

        cache.put("a", a, vault = false)
        Thread.sleep(15)
        cache.put("b", b, vault = true)
        Thread.sleep(15)
        // Touch "a" so "b" becomes least recently used
        assertArrayEquals(a, cache.get("a", vault = false))
        Thread.sleep(15)
        // Adding "c" exceeds 2500 bytes, so oldest ("b") should be evicted
        cache.put("c", c, vault = false)

        assertNotNull(cache.get("a", vault = false))
        assertNotNull(cache.get("c", vault = false))
        assertNull(cache.get("b", vault = true))
        assertEquals(2000L, cache.getStats().usedBytes)

        // Lower max cache size to 1000 bytes and trim
        maxBytes = 1000L
        cache.trimToLimit(maxBytes)
        assertTrue(cache.getStats().usedBytes <= 1000L)

        // Setting max cache to 0 disables caching and clears existing entries
        maxBytes = 0L
        cache.trimToLimit(0L)
        assertEquals(0L, cache.getStats().usedBytes)
        cache.put("d", a, vault = false)
        assertNull(cache.get("d", vault = false))
    }

    @Test
    fun clearVaultCachePreservesStandardMedia() {
        val cache = PiksMediaCache(tempFolder.newFolder("cache_vault")) { 100_000L }
        cache.put("std_photo", byteArrayOf(1, 2, 3), vault = false)
        cache.put("vault_chunk", byteArrayOf(4, 5, 6, 7), vault = true)

        assertEquals(7L, cache.getStats().usedBytes)
        assertEquals(4L, cache.getStats().vaultBytes)

        cache.clearVaultCache()
        assertNotNull(cache.get("std_photo", vault = false))
        assertNull(cache.get("vault_chunk", vault = true))
        assertEquals(3L, cache.getStats().usedBytes)
        assertEquals(0L, cache.getStats().vaultBytes)

        cache.clearAll()
        assertEquals(0L, cache.getStats().usedBytes)
    }

    @Test
    fun thumbnailCacheIsIsolatedFromMediaPoolAndCiphertextSurvivesVaultLock() {
        var mediaBudget = 1500L
        var thumbBudget = 2500L
        val cache = PiksMediaCache(
            rootDir = tempFolder.newFolder("cache_thumbs"),
            maxBytesProvider = { mediaBudget },
            maxThumbBytesProvider = { thumbBudget },
        )

        val thumb1 = ByteArray(800) { 7 }
        val thumbCipher = ByteArray(900) { 9 }
        val thumbVaultPlain = ByteArray(700) { 5 }
        cache.put(PiksMediaCache.thumbKey("t1"), thumb1, vault = false)
        cache.putThumbCipher("enc1", thumbCipher)
        cache.put(PiksMediaCache.thumbKey("enc1"), thumbVaultPlain, vault = true)

        // Filling and evicting the full media pool must NEVER evict thumbnails
        cache.put(PiksMediaCache.photoKey("p1"), ByteArray(1000) { 1 }, vault = false)
        Thread.sleep(15)
        cache.put(PiksMediaCache.photoKey("p2"), ByteArray(1000) { 2 }, vault = false)

        assertArrayEquals(thumb1, cache.get(PiksMediaCache.thumbKey("t1"), vault = false))
        assertArrayEquals(thumbCipher, cache.getThumbCipher("enc1"))
        assertArrayEquals(thumbVaultPlain, cache.get(PiksMediaCache.thumbKey("enc1"), vault = true))

        // Locking Vault clears decrypted vault thumbnails (`thumbs_vault/`), preserving opaque ciphertext (`thumbs_cipher/`)
        cache.clearVaultCache()
        assertNull(cache.get(PiksMediaCache.thumbKey("enc1"), vault = true))
        assertArrayEquals(thumbCipher, cache.getThumbCipher("enc1"))
        assertArrayEquals(thumb1, cache.get(PiksMediaCache.thumbKey("t1"), vault = false))

        val stats = cache.getStats()
        assertEquals(1700L, stats.thumbUsedBytes)
        assertEquals(900L, stats.thumbCipherBytes)
        assertEquals(2, stats.thumbFileCount)

        // Lowering thumbnail budget trims only thumbnails, leaving full media untouched
        thumbBudget = 1000L
        cache.trimThumbToLimit(thumbBudget)
        assertTrue(cache.getStats().thumbUsedBytes <= 1000L)
        assertNotNull(cache.get(PiksMediaCache.photoKey("p2"), vault = false))

        // clearThumbCache clears only thumbnails; clearAll clears everything including ciphertext
        cache.clearThumbCache()
        assertEquals(0L, cache.getStats().thumbUsedBytes)
        assertNull(cache.getThumbCipher("enc1"))
        assertNotNull(cache.get(PiksMediaCache.photoKey("p2"), vault = false))

        cache.clearAll()
        assertEquals(0L, cache.getStats().usedBytes)
        assertEquals(0L, cache.getStats().thumbUsedBytes)
    }

    @Test
    fun cloudServerUrlIsHiddenByDisplayLabelAndCacheDefaultsAre2GbAnd500Mb() {
        assertEquals(2048, SettingsStore.DEFAULT_MAX_CACHE_MB)
        assertEquals(500, SettingsStore.DEFAULT_MAX_THUMB_CACHE_MB)
        assertTrue(SettingsStore.isCloudServerUrl(SettingsStore.defaultCloudUrl))
        assertTrue(SettingsStore.isCloudServerUrl("${SettingsStore.defaultCloudUrl}/"))
        assertTrue(SettingsStore.isCloudServerUrl(""))
        assertEquals("Piks Cloud", SettingsStore.displayServerLabel(SettingsStore.defaultCloudUrl))
        assertFalse(SettingsStore.displayServerLabel(SettingsStore.defaultCloudUrl).contains("doomtrain", ignoreCase = true))
        assertFalse(SettingsStore.isCloudServerUrl("https://photos.example.com"))
        assertEquals("https://photos.example.com", SettingsStore.displayServerLabel("https://photos.example.com/"))

        val status5Gb = com.piks.android.data.api.SetupStatusResponse(
            needsSetup = false,
            allowRegistration = true,
            defaultUserQuotaBytes = 5L * 1024L * 1024L * 1024L,
            freeQuotaBytes = 1024L * 1024L * 1024L,
        )
        assertEquals("Includes 5 GB free encrypted storage", status5Gb.freeQuotaSubtitle())

        val statusUnlimited = com.piks.android.data.api.SetupStatusResponse(
            needsSetup = false,
            allowRegistration = true,
            defaultUserQuotaBytes = 0L,
            freeQuotaBytes = 0L,
        )
        assertEquals("Includes free encrypted storage", statusUnlimited.freeQuotaSubtitle())
    }

    @Test
    fun pinHasherSaltedVerificationWorks() {
        val hash1 = PinHasher.hashPin("2468")
        val hash2 = PinHasher.hashPin("2468")
        // Unique random salts produce different records
        assertFalse(hash1 == hash2)
        assertTrue(PinHasher.verifyPin("2468", hash1))
        assertTrue(PinHasher.verifyPin("2468", hash2))
        assertFalse(PinHasher.verifyPin("2469", hash1))
        assertFalse(PinHasher.verifyPin("", hash1))
        assertFalse(PinHasher.verifyPin("2468", "malformed"))
    }

    @Test
    fun accentHexNormalizationAndThemeDerivation() {
        assertEquals("#7C3AED", SettingsStore.normalizeAccentHex("7c3aed"))
        assertEquals("#448AFF", SettingsStore.normalizeAccentHex(" #448aff "))
        assertNull(SettingsStore.normalizeAccentHex("#XYZ123"))
        assertNull(SettingsStore.normalizeAccentHex("#1234"))
        assertEquals(8, PIKS_ACCENT_PRESETS.size)

        val darkEmerald = applyAccentToTokens(PiksDarkTokens, "#10B981")
        val lightEmerald = applyAccentToTokens(PiksLightTokens, "#10B981")
        assertEquals(darkEmerald.accent, lightEmerald.accent)
        assertEquals(0.18f, darkEmerald.accentSoft.alpha, 0.005f)
        assertEquals(0.12f, lightEmerald.accentSoft.alpha, 0.005f)
        // Dark mode mixes toward white (brighter ink), light mode mixes toward black (darker ink)
        assertTrue(darkEmerald.accentInk.green > lightEmerald.accentInk.green)
    }

    @Test
    fun putAsyncIsImmediatelyReadableSafeAgainstCallerZeroingAndClearsOnVaultLock() {
        val cache = PiksMediaCache(tempFolder.newFolder("cache_async")) { 1_000_000L }
        val secret = byteArrayOf(10, 20, 30, 40, 50)
        val expected = secret.copyOf()

        cache.putAsync("v_item", secret, vault = true)
        // Caller immediately zeros its RAM buffer — async disk writer must still persist intact bytes
        secret.fill(0)

        assertTrue(cache.contains("v_item", vault = true))
        assertArrayEquals(expected, cache.get("v_item", vault = true))

        // Wait briefly for background disk flush and re-verify
        Thread.sleep(120)
        assertArrayEquals(expected, cache.get("v_item", vault = true))

        cache.clearVaultCache()
        assertFalse(cache.contains("v_item", vault = true))
        assertNull(cache.get("v_item", vault = true))
    }

    @Test
    fun encryptedVideoSessionCoalescesHeaderAndChunk0IntoSingleRequestAndReadsAcrossChunks() {
        val fileKey = PiksCryptoEngine.randomBytes(32)
        val chunkSize = 4096
        val plaintext = ByteArray(chunkSize * 10 + 512) { ((it * 17 + 3) and 0xFF).toByte() }
        val encrypted = PiksCryptoEngine.encryptBufferPiks1(plaintext, fileKey, chunkSize)

        val directRangeRequests = AtomicInteger(0)
        val fallbackRangeRequests = AtomicInteger(0)
        val directServer = MockWebServer()
        directServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                directRangeRequests.incrementAndGet()
                val range = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                val match = Regex("bytes=(\\d+)-(\\d+)").find(range)
                    ?: return MockResponse().setResponseCode(400)
                val start = match.groupValues[1].toInt()
                val end = minOf(match.groupValues[2].toInt(), encrypted.size - 1)
                val slice = encrypted.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes $start-$end/${encrypted.size}")
                    .setBody(Buffer().write(slice))
            }
        }
        directServer.start()
        val directUrl = directServer.url("/personal/vid_1.piks.enc?X-Amz-Signature=ok").toString()

        val apiServer = MockWebServer()
        apiServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path?.endsWith("/direct-url") == true) {
                    return MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "application/json")
                        .setBody("""{"url":"$directUrl","expiresAt":"2099-01-01T00:00:00Z","sizeBytes":${encrypted.size}}""")
                }
                fallbackRangeRequests.incrementAndGet()
                val range = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                val match = Regex("bytes=(\\d+)-(\\d+)").find(range)
                    ?: return MockResponse().setResponseCode(400)
                val start = match.groupValues[1].toInt()
                val end = minOf(match.groupValues[2].toInt(), encrypted.size - 1)
                val slice = encrypted.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes $start-$end/${encrypted.size}")
                    .setBody(Buffer().write(slice))
            }
        }
        apiServer.start()
        try {
            val baseUrl = apiServer.url("/").toString().trimEnd('/')
            val api = PiksApiClient(OkHttpClient()) { baseUrl }
            val cache = PiksMediaCache(tempFolder.newFolder("video_cache")) { 5_000_000L }
            val session = PiksEncryptedDataSource.EncryptedVideoSession(
                api = api,
                mediaId = "vid_1",
                mediaUrl = "$baseUrl/api/media/vid_1/blob",
                fileKey = fileKey,
                cache = cache,
                encryptedSizeBytes = encrypted.size.toLong(),
            )
            try {
                val hdr = session.ensureHeaderLoaded()
                assertEquals(plaintext.size.toLong(), hdr.plaintextSize)

                // Read all 11 chunks (including EOF chunk 10 which was pre-fetched in parallel)
                for (c in 0..10) {
                    val expectedStart = c * chunkSize
                    val expectedEnd = minOf(expectedStart + chunkSize, plaintext.size)
                    val actual = session.getChunk(hdr, c)
                    assertArrayEquals("Mismatch at chunk $c", plaintext.copyOfRange(expectedStart, expectedEnd), actual)
                }

                // Direct R2 URL should serve all Range requests with zero VPS fallback
                assertEquals(0, fallbackRangeRequests.get())
                // Coalescing 4 chunks per Range call must use far fewer than 11 HTTP requests
                assertTrue(
                    "Expected coalesced Range requests <= 6 for 11 chunks, got ${directRangeRequests.get()}",
                    directRangeRequests.get() in 1..6,
                )
            } finally {
                session.release()
            }
        } finally {
            apiServer.shutdown()
            directServer.shutdown()
        }
    }

    @Test
    fun directMediaUrlFallsBackToVpsBlobOn403() {
        val payload = ByteArray(1024) { (it and 0xFF).toByte() }
        val directServer = MockWebServer()
        directServer.enqueue(MockResponse().setResponseCode(403))
        directServer.start()
        val expiredDirectUrl = directServer.url("/expired.bin").toString()

        val apiServer = MockWebServer()
        apiServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path?.endsWith("/direct-url") == true) {
                    return MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "application/json")
                        .setBody("""{"url":"$expiredDirectUrl","expiresAt":"2099-01-01T00:00:00Z","sizeBytes":${payload.size}}""")
                }
                return MockResponse()
                    .setResponseCode(206)
                    .setBody(Buffer().write(payload.copyOfRange(0, 256)))
            }
        }
        apiServer.start()
        try {
            val baseUrl = apiServer.url("/").toString().trimEnd('/')
            val api = PiksApiClient(OkHttpClient()) { baseUrl }
            val result = api.fetchByteRangeWithDirectFallbackBlocking(
                mediaId = "m1",
                fallbackUrl = "$baseUrl/api/media/m1/blob",
                start = 0L,
                end = 255L,
            )
            assertArrayEquals(payload.copyOfRange(0, 256), result)
        } finally {
            apiServer.shutdown()
            directServer.shutdown()
        }
    }
}
