package com.piks.android.crypto

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure PIN hashing & constant-time verification helper (PBKDF2WithHmacSHA256).
 */
object PinHasher {
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256

    fun hashPin(pin: String, salt: ByteArray = PiksCryptoEngine.randomBytes(16)): String {
        val derived = derive(pin, salt)
        return "${PiksCryptoEngine.toBase64(salt)}:${PiksCryptoEngine.toBase64(derived)}"
    }

    fun verifyPin(pin: String, storedRecord: String): Boolean {
        val parts = storedRecord.split(":", limit = 2)
        if (parts.size != 2) return false
        return try {
            val salt = PiksCryptoEngine.fromBase64(parts[0])
            val expected = PiksCryptoEngine.fromBase64(parts[1])
            val actual = derive(pin, salt)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/**
 * Manages the Piks App Lock PIN (stored hashed & Keystore-encrypted), biometric availability,
 * and background inactivity lock timing.
 */
class AppLockManager(
    private val context: Context,
    private val keyStore: AndroidKeyStoreHelper,
) {
    @Volatile
    private var backgroundedAtElapsedMs: Long = 0L

    @Volatile
    private var suppressNextBackgroundLock: Boolean = false

    fun hasPin(): Boolean = keyStore.contains(KEY_PIN_HASH)

    fun getPinLength(): Int =
        keyStore.getString(KEY_PIN_LENGTH)?.toIntOrNull()?.takeIf { it in 4..6 } ?: 0

    fun setPin(pin: String) {
        require(pin.length in 4..6 && pin.all(Char::isDigit)) {
            "PIN must be 4 to 6 digits"
        }
        keyStore.putString(KEY_PIN_HASH, PinHasher.hashPin(pin))
        keyStore.putString(KEY_PIN_LENGTH, pin.length.toString())
    }

    fun verifyPin(pin: String): Boolean {
        val record = keyStore.getString(KEY_PIN_HASH) ?: return false
        val ok = PinHasher.verifyPin(pin, record)
        if (ok && getPinLength() == 0 && pin.length in 4..6) {
            // Backfill length for legacy PINs created before pin-length tracking
            keyStore.putString(KEY_PIN_LENGTH, pin.length.toString())
        }
        return ok
    }

    fun clearPin() {
        keyStore.remove(KEY_PIN_HASH)
        keyStore.remove(KEY_PIN_LENGTH)
    }

    fun canUseBiometrics(): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Call immediately before launching an external system activity (e.g. Photo Picker)
     * so returning from the picker doesn't immediately lock the app.
     */
    fun suppressNextLockOnce() {
        suppressNextBackgroundLock = true
    }

    fun onAppBackgrounded() {
        if (suppressNextBackgroundLock) {
            backgroundedAtElapsedMs = 0L
            return
        }
        backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
    }

    fun shouldLockOnForeground(timeoutSeconds: Int): Boolean {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            backgroundedAtElapsedMs = 0L
            return false
        }
        val bgAt = backgroundedAtElapsedMs
        backgroundedAtElapsedMs = 0L
        if (bgAt <= 0L) return false
        val elapsedMs = SystemClock.elapsedRealtime() - bgAt
        return elapsedMs >= timeoutSeconds * 1000L
    }

    companion object {
        private const val KEY_PIN_HASH = "piks_app_lock_pin_hash_v1"
        private const val KEY_PIN_LENGTH = "piks_app_lock_pin_len_v1"
    }
}
