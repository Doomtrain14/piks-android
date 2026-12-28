package com.piks.android.crypto

import android.os.SystemClock
import android.util.LruCache
import com.piks.android.data.api.AlbumSummary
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

    private val _biometricVaultEnabled = MutableStateFlow(keyStore.contains(KEY_BIOMETRIC_VAULT_MK))
    val biometricVaultEnabled: StateFlow<Boolean> = _biometricVaultEnabled.asStateFlow()

    private val _metaVersion = MutableStateFlow(0L)
    val metaVersion: StateFlow<Long> = _metaVersion.asStateFlow()

    private val _shareKeyVersion = MutableStateFlow(0L)
    val shareKeyVersion: StateFlow<Long> = _shareKeyVersion.asStateFlow()

    private val _autoLockDeadlineEpochMs = MutableStateFlow<Long?>(null)
    val autoLockDeadlineEpochMs: StateFlow<Long?> = _autoLockDeadlineEpochMs.asStateFlow()

    @Volatile
    private var masterKey: ByteArray? = null

    @Volatile
    private var dedupKey: ByteArray? = null

    private var autoLockMinutes: Int = 30
    private var autoLockJob: Job? = null

    /** Sleep-aware monotonic deadline (`SystemClock.elapsedRealtime()`) so Doze/deep sleep counts toward Vault auto-lock. */
    @Volatile
    private var autoLockDeadlineElapsedMs: Long? = null

    @Volatile
    private var hasKnownVault: Boolean = false

    private val metadataCache = ConcurrentHashMap<String, EncryptedMediaMetadata>()
    private val fileKeyCache = ConcurrentHashMap<String, ByteArray>()
    private val albumShareKeyCache = ConcurrentHashMap<String, ByteArray>()
    private val decryptedThumbCache = LruCache<String, ByteArray>(120)

    @Volatile
    private var shareKeypair: PiksCryptoEngine.ShareKeypair? = null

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

    fun applyOfflineFallback(hasVault: Boolean, autoLockMins: Int) {
        this.autoLockMinutes = autoLockMins
        this.hasKnownVault = hasVault || (masterKey != null)
        _status.value = when {
            masterKey != null -> VaultStatus.UNLOCKED
            hasVault -> VaultStatus.LOCKED
            else -> VaultStatus.NOT_SETUP
        }
    }

    suspend fun refreshFromServer(autoLockMins: Int) {
        this.autoLockMinutes = autoLockMins
        _status.value = VaultStatus.LOADING
        try {
            val fetched = api.getVaultKeyBundle()
            _bundle.value = fetched
            if (fetched == null) {
                hasKnownVault = false
                clearRamKeys()
                disableBackgroundKeyPersistence()
                disableAppLockVaultLink()
                _status.value = VaultStatus.NOT_SETUP
            } else {
                hasKnownVault = true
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
            _status.value = when {
                masterKey != null -> VaultStatus.UNLOCKED
                _bundle.value != null || hasKnownVault -> VaultStatus.LOCKED
                else -> VaultStatus.NOT_SETUP
            }
        }
    }

    suspend fun setupVault(passphrase: String): String = withContext(Dispatchers.Default) {
        val created = PiksCryptoEngine.createVaultBundle(passphrase)
        val savedBundle = api.setupVault(created.setupPayload)
        _bundle.value = savedBundle
        setRamKeys(created.masterKey)
        ensureShareKeypairLoaded(created.masterKey, savedBundle)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
        created.recoveryKeyText
    }

    suspend fun unlockWithDerivedMasterKey(
        derivedMasterKey: ByteArray,
        bundle: VaultKeyBundle? = null,
    ) = withContext(Dispatchers.Default) {
        val resolvedBundle = bundle ?: api.getVaultKeyBundle()
        if (resolvedBundle != null) {
            _bundle.value = resolvedBundle
            hasKnownVault = true
        }
        setRamKeys(derivedMasterKey.copyOf())
        if (resolvedBundle != null) {
            ensureShareKeypairLoaded(derivedMasterKey, resolvedBundle)
        }
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
    }

    suspend fun unlockWithPassphrase(passphrase: String) = withContext(Dispatchers.Default) {
        val currentBundle = _bundle.value ?: api.getVaultKeyBundle().also { _bundle.value = it }
            ?: throw IllegalStateException("Vault has not been initialized yet")
        val mk = PiksCryptoEngine.unwrapMasterKeyWithPassphrase(currentBundle, passphrase)
        setRamKeys(mk)
        ensureShareKeypairLoaded(mk, currentBundle)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
    }

    suspend fun unlockWithRecoveryKey(recoveryKeyText: String) = withContext(Dispatchers.Default) {
        val currentBundle = _bundle.value ?: api.getVaultKeyBundle().also { _bundle.value = it }
            ?: throw IllegalStateException("Vault has not been initialized yet")
        val mk = PiksCryptoEngine.unwrapMasterKeyWithRecovery(currentBundle, recoveryKeyText)
        setRamKeys(mk)
        ensureShareKeypairLoaded(mk, currentBundle)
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

    /**
     * Standalone hardware-Keystore-wrapped copy of the Vault Master Key gated by BiometricPrompt,
     * allowing 1-tap fingerprint/face Vault unlock even without App Lock enabled.
     */
    fun hasBiometricVaultUnlock(): Boolean = keyStore.contains(KEY_BIOMETRIC_VAULT_MK)

    fun enableBiometricVaultUnlock(): Boolean {
        val mk = masterKey ?: return false
        keyStore.putBytes(KEY_BIOMETRIC_VAULT_MK, mk)
        _biometricVaultEnabled.value = true
        return true
    }

    fun disableBiometricVaultUnlock() {
        keyStore.remove(KEY_BIOMETRIC_VAULT_MK)
        _biometricVaultEnabled.value = false
    }

    suspend fun unlockFromBiometricVault(): Boolean {
        if (masterKey != null) {
            _status.value = VaultStatus.UNLOCKED
            scheduleAutoLock()
            return true
        }
        val persistedMk = keyStore.getBytes(KEY_BIOMETRIC_VAULT_MK)
            ?: keyStore.getBytes(KEY_APPLOCK_MK)
            ?: return false
        setRamKeys(persistedMk)
        val b = _bundle.value ?: runCatching { api.getVaultKeyBundle() }.getOrNull()?.also { _bundle.value = it }
        if (b != null) ensureShareKeypairLoaded(persistedMk, b)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
        return true
    }

    fun unlockFromAppLockLink(): Boolean {
        if (masterKey != null) {
            _status.value = VaultStatus.UNLOCKED
            scheduleAutoLock()
            return true
        }
        val persistedMk = keyStore.getBytes(KEY_APPLOCK_MK)
            ?: keyStore.getBytes(KEY_BIOMETRIC_VAULT_MK)
            ?: keyStore.getBytes(KEY_BACKGROUND_MK)
            ?: return false
        setRamKeys(persistedMk)
        _status.value = VaultStatus.UNLOCKED
        scheduleAutoLock()
        scope.launch {
            val b = _bundle.value ?: runCatching { api.getVaultKeyBundle() }.getOrNull()?.also { _bundle.value = it }
            if (b != null) ensureShareKeypairLoaded(persistedMk, b)
        }
        return true
    }

    fun hasPersistedDeviceVaultKey(): Boolean =
        keyStore.contains(KEY_APPLOCK_MK) ||
            keyStore.contains(KEY_BIOMETRIC_VAULT_MK) ||
            keyStore.contains(KEY_BACKGROUND_MK)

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
        val hadVault = hasKnownVault || masterKey != null
        clearRamKeys()
        onClearVaultDiskCache()
        _status.value = if (_bundle.value != null || hadVault) VaultStatus.LOCKED else VaultStatus.NOT_SETUP
    }

    /**
     * Checks whether the Vault auto-lock deadline elapsed while the device was asleep / in Doze.
     * Locks immediately if expired, or reschedules the coroutine timer for the exact remaining time.
     * Returns true if the Vault was locked by this check.
     */
    fun checkAutoLockExpiration(): Boolean {
        if (masterKey == null || autoLockMinutes <= 0) return false
        val elapsedDl = autoLockDeadlineElapsedMs
        val wallDl = _autoLockDeadlineEpochMs.value
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val expired = (elapsedDl != null && nowElapsed >= elapsedDl) ||
            (wallDl != null && nowWall >= wallDl)
        if (expired) {
            lockVault()
            return true
        }
        if (elapsedDl != null) {
            armAutoLockJob(elapsedDl, wallDl ?: (nowWall + (elapsedDl - nowElapsed)))
        }
        return false
    }

    fun resetOnLogout() {
        hasKnownVault = false
        clearRamKeys()
        onClearVaultDiskCache()
        disableBackgroundKeyPersistence()
        disableAppLockVaultLink()
        disableBiometricVaultUnlock()
        _bundle.value = null
        _status.value = VaultStatus.LOADING
    }

    fun registerAlbumShareKey(albumId: String, ask: ByteArray) {
        albumShareKeyCache[albumId]?.fill(0)
        albumShareKeyCache[albumId] = ask.copyOf()
        _shareKeyVersion.value += 1
        _metaVersion.value += 1
    }

    fun getCachedAlbumShareKey(albumId: String): ByteArray? = albumShareKeyCache[albumId]?.copyOf()

    suspend fun resolveAlbumShareKey(album: AlbumSummary): ByteArray? = withContext(Dispatchers.Default) {
        albumShareKeyCache[album.id]?.let { return@withContext it.copyOf() }
        val mk = masterKey ?: return@withContext null

        if (!album.isSharedWithMe && !album.ownerWrappedAskB64.isNullOrBlank() && !album.ownerAskIvB64.isNullOrBlank()) {
            return@withContext try {
                val ask = PiksCryptoEngine.unwrapAlbumShareKeyForOwner(
                    mk,
                    album.ownerWrappedAskB64,
                    album.ownerAskIvB64,
                )
                albumShareKeyCache[album.id] = ask.copyOf()
                _shareKeyVersion.value += 1
                _metaVersion.value += 1
                ask
            } catch (_: Exception) {
                null
            }
        }

        val recipWrap = album.recipientWrappedAsk
        if (album.isSharedWithMe && recipWrap != null) {
            if (shareKeypair == null) {
                val b = _bundle.value ?: runCatching { api.getVaultKeyBundle() }.getOrNull()?.also { _bundle.value = it }
                if (b != null) ensureShareKeypairLoaded(mk, b)
            }
            val kp = shareKeypair ?: return@withContext null
            return@withContext try {
                val ask = PiksCryptoEngine.unwrapAlbumShareKeyForRecipient(
                    kp.privateKey,
                    kp.publicKey,
                    recipWrap.wrappedAskB64,
                    recipWrap.askIvB64,
                    recipWrap.ephemeralPubB64,
                )
                albumShareKeyCache[album.id] = ask.copyOf()
                _shareKeyVersion.value += 1
                _metaVersion.value += 1
                ask
            } catch (_: Exception) {
                null
            }
        }

        null
    }

    private suspend fun ensureShareKeypairLoaded(mk: ByteArray, currentBundle: VaultKeyBundle) {
        if (
            !currentBundle.sharePublicKeyB64.isNullOrBlank() &&
            !currentBundle.wrappedSharePrivateKeyB64.isNullOrBlank() &&
            !currentBundle.sharePrivateKeyIvB64.isNullOrBlank()
        ) {
            runCatching {
                val priv = PiksCryptoEngine.unwrapSharePrivateKey(
                    mk,
                    currentBundle.wrappedSharePrivateKeyB64,
                    currentBundle.sharePrivateKeyIvB64,
                )
                shareKeypair = PiksCryptoEngine.ShareKeypair(
                    publicKey = PiksCryptoEngine.fromBase64(currentBundle.sharePublicKeyB64),
                    privateKey = priv,
                )
            }.onSuccess { return }
        }
        // Seamless one-time backfill for existing Vault accounts
        runCatching {
            val kp = PiksCryptoEngine.generateShareKeypair()
            val (wrappedPriv, privIv) = PiksCryptoEngine.wrapSharePrivateKey(mk, kp.privateKey)
            val saved = api.putVaultShareKeypair(
                sharePublicKeyB64 = PiksCryptoEngine.toBase64(kp.publicKey),
                wrappedSharePrivateKeyB64 = wrappedPriv,
                sharePrivateKeyIvB64 = privIv,
            )
            _bundle.value = saved
            if (
                !saved.sharePublicKeyB64.isNullOrBlank() &&
                !saved.wrappedSharePrivateKeyB64.isNullOrBlank() &&
                !saved.sharePrivateKeyIvB64.isNullOrBlank()
            ) {
                val priv = PiksCryptoEngine.unwrapSharePrivateKey(
                    mk,
                    saved.wrappedSharePrivateKeyB64,
                    saved.sharePrivateKeyIvB64,
                )
                shareKeypair = PiksCryptoEngine.ShareKeypair(
                    publicKey = PiksCryptoEngine.fromBase64(saved.sharePublicKeyB64),
                    privateKey = priv,
                )
                kp.privateKey.fill(0)
            } else {
                shareKeypair = kp
            }
        }
    }

    fun unwrapItemFileKey(item: MediaItem): ByteArray? {
        fileKeyCache[item.id]?.let { return it.copyOf() }
        val mk = masterKey
        val encFek = item.encryptedFileKeyB64
        val fekIv = item.fileKeyIvB64
        if (mk != null && !encFek.isNullOrBlank() && !fekIv.isNullOrBlank()) {
            val unwrapped = PiksCryptoEngine.unwrapFileKey(mk, encFek, fekIv)
            fileKeyCache[item.id] = unwrapped.copyOf()
            return unwrapped
        }
        val sharedFek = item.sharedEncryptedFileKeyB64
        val sharedIv = item.sharedFileKeyIvB64
        if (!sharedFek.isNullOrBlank() && !sharedIv.isNullOrBlank()) {
            val candidates = buildList {
                item.albumIds?.forEach { aid -> albumShareKeyCache[aid]?.let { add(it) } }
                albumShareKeyCache.values.forEach { add(it) }
            }
            for (ask in candidates) {
                try {
                    val unwrapped = PiksCryptoEngine.unwrapFileKeyForAlbum(ask, sharedFek, sharedIv)
                    fileKeyCache[item.id] = unwrapped.copyOf()
                    return unwrapped
                } catch (_: Exception) {
                    // try next album share key
                }
            }
        }
        return null
    }

    fun getCachedMetadata(mediaId: String): EncryptedMediaMetadata? = metadataCache[mediaId]

    fun putCachedMetadata(mediaId: String, meta: EncryptedMediaMetadata) {
        metadataCache[mediaId] = meta
        _metaVersion.value += 1
    }

    suspend fun getDecryptedMetadata(item: MediaItem): EncryptedMediaMetadata? {
        if (!item.isEncrypted) return null
        metadataCache[item.id]?.let { return it }
        val encMeta = item.encryptedMetadataB64 ?: return null
        val metaIv = item.metadataIvB64 ?: return null

        return withContext(Dispatchers.Default) {
            val fek = unwrapItemFileKey(item) ?: return@withContext null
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

    /**
     * Batch-decrypts uncached encrypted metadata on Dispatchers.Default and triggers
     * at most ONE metaVersion StateFlow notification for the entire batch.
     */
    suspend fun warmDecryptedMetadata(items: List<MediaItem>): Int {
        if (items.isEmpty()) return 0
        val pending = items.filter {
            it.isEncrypted &&
                metadataCache[it.id] == null &&
                it.encryptedMetadataB64 != null &&
                it.metadataIvB64 != null
        }
        if (pending.isEmpty()) return 0
        return withContext(Dispatchers.Default) {
            var decryptedCount = 0
            for (item in pending) {
                if (metadataCache[item.id] != null) continue
                val encMeta = item.encryptedMetadataB64 ?: continue
                val metaIv = item.metadataIvB64 ?: continue
                val fek = unwrapItemFileKey(item) ?: continue
                try {
                    val meta = PiksCryptoEngine.decryptMetadata(fek, encMeta, metaIv)
                    metadataCache[item.id] = meta
                    decryptedCount += 1
                } catch (_: Exception) {
                    // skip corrupt or inaccessible item
                } finally {
                    fek.fill(0)
                }
            }
            if (decryptedCount > 0) {
                _metaVersion.value += 1
            }
            decryptedCount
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
        // Always persist hardware-Keystore-wrapped copy so unified App Lock and background backups work seamlessly (wiped on logout)
        runCatching {
            keyStore.putBytes(KEY_APPLOCK_MK, mk)
            keyStore.putBytes(KEY_BACKGROUND_MK, mk)
            _backgroundKeyPersisted.value = true
        }
    }

    private fun clearRamKeys() {
        autoLockJob?.cancel()
        autoLockJob = null
        autoLockDeadlineElapsedMs = null
        _autoLockDeadlineEpochMs.value = null
        masterKey?.fill(0)
        masterKey = null
        dedupKey?.fill(0)
        dedupKey = null
        fileKeyCache.values.forEach { it.fill(0) }
        fileKeyCache.clear()
        albumShareKeyCache.values.forEach { it.fill(0) }
        albumShareKeyCache.clear()
        shareKeypair?.privateKey?.fill(0)
        shareKeypair = null
        metadataCache.clear()
        decryptedThumbCache.evictAll()
        _metaVersion.value += 1
    }

    private fun scheduleAutoLock() {
        autoLockJob?.cancel()
        if (autoLockMinutes <= 0) {
            autoLockDeadlineElapsedMs = null
            _autoLockDeadlineEpochMs.value = null
            return
        }
        val durationMs = autoLockMinutes * 60_000L
        val elapsedDeadline = SystemClock.elapsedRealtime() + durationMs
        val wallDeadline = System.currentTimeMillis() + durationMs
        armAutoLockJob(elapsedDeadline, wallDeadline)
    }

    private fun armAutoLockJob(elapsedDeadlineMs: Long, wallDeadlineMs: Long) {
        autoLockJob?.cancel()
        autoLockDeadlineElapsedMs = elapsedDeadlineMs
        _autoLockDeadlineEpochMs.value = wallDeadlineMs
        autoLockJob = scope.launch {
            while (true) {
                val remaining = elapsedDeadlineMs - SystemClock.elapsedRealtime()
                if (remaining <= 0L) break
                delay(remaining)
            }
            lockVault()
        }
    }

    companion object {
        private const val KEY_BACKGROUND_MK = "vault_bg_master_key"
        private const val KEY_APPLOCK_MK = "vault_applock_master_key"
        private const val KEY_BIOMETRIC_VAULT_MK = "vault_biometric_master_key"
    }
}
