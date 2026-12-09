package com.piks.android.crypto

import android.util.LruCache
import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.api.VaultKeyBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class VaultStatus {
    LOADING,
    NOT_SETUP,
    LOCKED,
    UNLOCKED,
}

/**
 * Manages the user's zero-knowledge Master Key in RAM, auto-lock timeout,
 * opt-in Android Keystore persistence for background encrypted backups,
 * and RAM-only caches for decrypted metadata and thumbnails.
 */
class VaultManager(
    private val api: PiksApiClient,
    private val keyStore: AndroidKeyStoreHelper,
    private val scope: CoroutineScope,
    private val onClearVaultDiskCache: () -> Unit = {},
) {
    private val _status = MutableStateFlow(VaultStatus.LOADING)
    val status: StateFlow<VaultStatus> = _status.asStateFlow()

    private val _bundle = MutableStateFlow<VaultKeyBundle?>(null)
    val bundle: StateFlow<VaultKeyBundle?> = _bundle.asStateFlow()

    private val _backgroundKeyPersisted = MutableStateFlow(keyStore.contains(KEY_BACKGROUND_MK))
    val backgroundKeyPersisted: StateFlow<Boolean> = _backgroundKeyPersisted.asStateFlow()

    private val _metaVersion = MutableStateFlow(0L)
    val metaVersion: StateFlow<Long> = _metaVersion.asStateFlow()

    private val _autoLockDeadlineEpochMs = MutableStateFlow<Long?>(null)
    val autoLockDeadlineEpochMs: StateFlow<Long?> = _autoLockDeadlineEpochMs.asStateFlow()

    @Volatile
    private var masterKey: ByteArray? = null

    @Volatile
    private var dedupKey: ByteArray? = null

    private var autoLockMinutes: Int = 30
    private var autoLockJob: Job? = null

    private val metadataCache = ConcurrentHashMap<String, EncryptedMediaMetadata>()
    private val fileKeyCache = ConcurrentHashMap<String, ByteArray>()
    private val decryptedThumbCache = LruCache<String, ByteArray>(120)

    fun isUnlocked(): Boolean = masterKey != null && _status.value == VaultStatus.UNLOCKED

    fun getMasterKeyCopy(): ByteArray? = masterKey?.copyOf()

    fun getDedupKeyCopy(): ByteArray? = dedupKey?.copyOf()

    /**
     * Used by WorkManager background workers: returns in-memory Master Key if unlocked,
     * or unwraps the opt-in Android Keystore Master Key if the user enabled background encrypted backups.
     */
    fun getBackgroundKeys(): Pair<ByteArray, ByteArray>? {
        val ramMk = masterKey
        val ramDedup = dedupKey
        if (ramMk != null && ramDedup != null) {
            return ramMk.copyOf() to ramDedup.copyOf()
        }
        val persistedMk = keyStore.getBytes(KEY_BACKGROUND_MK) ?: return null
        val derivedDedup = PiksCryptoEngine.deriveDedupSubkey(persistedMk)
        return persistedMk to derivedDedup
    }

    suspend fun refreshFromServer(autoLockMins: Int) {
        this.autoLockMinutes = autoLockMins
        _status.value = VaultStatus.LOADING
        try {
            val fetched = api.getVaultKeyBundle()
            _bundle.value = fetched
            if (fetched == null) {
                clearRamKeys()
                disableBackgroundKeyPersistence()
                disableAppLockVaultLink()
                _status.value = VaultStatus.NOT_SETUP
            } else {
                // If user opted into Keystore persistence and RAM is empty (e.g. cold app start),
                // we can optionally stay locked for foreground UI or unlock immediately.
                // Matching web security: keep UI locked until passphrase unless already unlocked in RAM.
                if (masterKey != null) {
                    _status.value = VaultStatus.UNLOCKED
                    scheduleAutoLock()
                } else {
                    _status.value = VaultStatus.LOCKED
                }
            }
        } catch (_: Exception) {
            _status.value = if (masterKey != null) VaultStatus.UNLOCKED else VaultStatus.LOCKED
        }
    }

    suspend fun setupVault(passphrase: String): String = withContext(Dispatchers.Default) {
        val created = PiksCryptoEngine.createVaultBundle(passphrase)
        val savedBundle = api.setupVault(created.setupPayload)
        _bundle.value = savedBundle
        setRamKeys(created.masterKey)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
        created.recoveryKeyText
    }

    suspend fun unlockWithPassphrase(passphrase: String) = withContext(Dispatchers.Default) {
        val currentBundle = _bundle.value ?: api.getVaultKeyBundle().also { _bundle.value = it }
            ?: throw IllegalStateException("Vault has not been initialized yet")
        val mk = PiksCryptoEngine.unwrapMasterKeyWithPassphrase(currentBundle, passphrase)
        setRamKeys(mk)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
    }

    suspend fun unlockWithRecoveryKey(recoveryKeyText: String) = withContext(Dispatchers.Default) {
        val currentBundle = _bundle.value ?: api.getVaultKeyBundle().also { _bundle.value = it }
            ?: throw IllegalStateException("Vault has not been initialized yet")
        val mk = PiksCryptoEngine.unwrapMasterKeyWithRecovery(currentBundle, recoveryKeyText)
        setRamKeys(mk)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
    }

    suspend fun rotatePassphrase(newPassphrase: String) = withContext(Dispatchers.Default) {
        val mk = masterKey ?: throw IllegalStateException("Unlock vault before rotating passphrase")
        val payload = PiksCryptoEngine.rewrapMasterKeyForNewPassphrase(mk, newPassphrase)
        val updated = api.rotateVaultPassphrase(payload)
        _bundle.value = updated
    }

    fun enableBackgroundKeyPersistence(): Boolean {
        val mk = masterKey ?: return false
        keyStore.putBytes(KEY_BACKGROUND_MK, mk)
        _backgroundKeyPersisted.value = true
        return true
    }

    fun disableBackgroundKeyPersistence() {
        keyStore.remove(KEY_BACKGROUND_MK)
        _backgroundKeyPersisted.value = false
    }

    /**
     * Hardware-Keystore-wrapped copy of the Vault master key gated by App Lock (PIN / Biometrics).
     */
    fun hasAppLockVaultLink(): Boolean = keyStore.contains(KEY_APPLOCK_MK)

    fun enableAppLockVaultLink(): Boolean {
        val mk = masterKey ?: return false
        keyStore.putBytes(KEY_APPLOCK_MK, mk)
        return true
    }

    fun disableAppLockVaultLink() {
        keyStore.remove(KEY_APPLOCK_MK)
    }

    fun unlockFromAppLockLink(): Boolean {
        if (masterKey != null) {
            _status.value = VaultStatus.UNLOCKED
            scheduleAutoLock()
            return true
        }
        val persistedMk = keyStore.getBytes(KEY_APPLOCK_MK) ?: return false
        setRamKeys(persistedMk)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
        return true
    }

    fun touchActivity() {
        if (masterKey != null) {
            scheduleAutoLock()
        }
    }

    fun updateAutoLockMinutes(minutes: Int) {
        autoLockMinutes = minutes
        if (masterKey != null) {
            scheduleAutoLock()
        }
    }

    fun lockVault() {
        clearRamKeys()
        onClearVaultDiskCache()
        _status.value = if (_bundle.value != null) VaultStatus.LOCKED else VaultStatus.NOT_SETUP
    }

    fun resetOnLogout() {
        clearRamKeys()
        onClearVaultDiskCache()
        disableBackgroundKeyPersistence()
        disableAppLockVaultLink()
        _bundle.value = null
        _status.value = VaultStatus.LOADING
    }

    fun unwrapItemFileKey(item: MediaItem): ByteArray? {
        val mk = masterKey ?: return null
        fileKeyCache[item.id]?.let { return it.copyOf() }
        val encFek = item.encryptedFileKeyB64 ?: return null
        val fekIv = item.fileKeyIvB64 ?: return null
        val unwrapped = PiksCryptoEngine.unwrapFileKey(mk, encFek, fekIv)
        fileKeyCache[item.id] = unwrapped.copyOf()
        return unwrapped
    }

    fun getCachedMetadata(mediaId: String): EncryptedMediaMetadata? = metadataCache[mediaId]

    fun putCachedMetadata(mediaId: String, meta: EncryptedMediaMetadata) {
        metadataCache[mediaId] = meta
        _metaVersion.value += 1
    }

    suspend fun getDecryptedMetadata(item: MediaItem): EncryptedMediaMetadata? {
        if (!item.isEncrypted) return null
        metadataCache[item.id]?.let { return it }
        val mk = masterKey ?: return null
        val encFek = item.encryptedFileKeyB64 ?: return null
        val fekIv = item.fileKeyIvB64 ?: return null
        val encMeta = item.encryptedMetadataB64 ?: return null
        val metaIv = item.metadataIvB64 ?: return null

        return withContext(Dispatchers.Default) {
            val fek = PiksCryptoEngine.unwrapFileKey(mk, encFek, fekIv)
            try {
                val meta = PiksCryptoEngine.decryptMetadata(fek, encMeta, metaIv)
                metadataCache[item.id] = meta
                _metaVersion.value += 1
                meta
            } catch (_: Exception) {
                null
            } finally {
                fek.fill(0)
            }
        }
    }

    fun getCachedDecryptedThumb(mediaId: String): ByteArray? = decryptedThumbCache.get(mediaId)

    fun putCachedDecryptedThumb(mediaId: String, bytes: ByteArray) {
        decryptedThumbCache.put(mediaId, bytes)
    }

    private fun setRamKeys(mk: ByteArray) {
        clearRamKeys()
        masterKey = mk
        dedupKey = PiksCryptoEngine.deriveDedupSubkey(mk)
    }

    private fun clearRamKeys() {
        autoLockJob?.cancel()
        autoLockJob = null
        _autoLockDeadlineEpochMs.value = null
        masterKey?.fill(0)
        masterKey = null
        dedupKey?.fill(0)
        dedupKey = null
        fileKeyCache.values.forEach { it.fill(0) }
        fileKeyCache.clear()
        metadataCache.clear()
        decryptedThumbCache.evictAll()
        _metaVersion.value += 1
    }

    private fun scheduleAutoLock() {
        autoLockJob?.cancel()
        if (autoLockMinutes <= 0) {
            _autoLockDeadlineEpochMs.value = null
            return
        }
        val durationMs = autoLockMinutes * 60_000L
        _autoLockDeadlineEpochMs.value = System.currentTimeMillis() + durationMs
        autoLockJob = scope.launch {
            delay(durationMs)
            lockVault()
        }
    }

    companion object {
        private const val KEY_BACKGROUND_MK = "vault_bg_master_key"
        private const val KEY_APPLOCK_MK = "vault_applock_master_key"
    }
}
