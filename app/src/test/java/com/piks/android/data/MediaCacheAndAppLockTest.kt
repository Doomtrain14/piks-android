package com.piks.android.data

import com.piks.android.crypto.PinHasher
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.media.PiksMediaCache
import com.piks.android.ui.theme.PIKS_ACCENT_PRESETS
import com.piks.android.ui.theme.PiksDarkTokens
import com.piks.android.ui.theme.PiksLightTokens
import com.piks.android.ui.theme.applyAccentToTokens
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
}
