package com.piks.android.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.piks.android.AppContainer
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AdminOverview
import com.piks.android.data.api.AdminUserSummary
import com.piks.android.data.api.AlbumActivityNotification
import com.piks.android.data.api.AlbumAddFeedbackFormatter
import com.piks.android.data.api.AlbumCommentsResponse
import com.piks.android.data.api.AlbumComment
import com.piks.android.data.api.AlbumPublicLink
import com.piks.android.data.api.AlbumShareDetails
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.ApiException
import com.piks.android.data.api.EmptyTrashJobStatus
import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.MemoryYearGroup
import com.piks.android.data.api.RealtimeServerEvent
import com.piks.android.data.api.SetupStatusResponse
import com.piks.android.data.api.ShareableUser
import com.piks.android.data.api.StorageHealthInfo
import com.piks.android.data.api.SystemSettings
import com.piks.android.data.api.UserProfile
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.db.LocalFavoriteEntity
import com.piks.android.data.db.UploadOrigin
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.AlbumSortMode
import com.piks.android.data.prefs.AppLockSettings
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.FaceGroupingStrictness
import com.piks.android.data.prefs.GridAspect
import com.piks.android.data.prefs.GridDensity
import com.piks.android.data.prefs.GridSpacing
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.ThemeMode
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.BackupConditionBlocker
import com.piks.android.data.upload.BackupConditionEvaluator
import com.piks.android.data.upload.DeviceMediaEntry
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.data.upload.LocalCleanupProgress
import com.piks.android.data.upload.LocalCleanupScanResult
import com.piks.android.data.upload.LocalCleanupSummary
import com.piks.android.data.upload.ReclaimableLocalItem
import com.piks.android.data.upload.UploadWorkerDiagnostic
import com.piks.android.media.MediaCacheStats
import com.piks.android.media.SmartSearchHit
import com.piks.android.media.MemoriesHelper
import com.piks.android.media.PreparedShareFile
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.NavSection
import java.io.File
import com.piks.android.data.upload.NotificationSyncWorker
import com.piks.android.data.realtime.MessageListenerService
import com.piks.android.data.upload.UploadNotifications
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class TransfersTab { UPLOADS, DOWNLOADS }

private const val UI_REALTIME_HOLDER = "chat_ui"

enum class DownloadTaskStatus {
    QUEUED,
    DOWNLOADING,
    DECRYPTING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED,
    ;

    val isActive: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == DECRYPTING || this == SAVING

    val isFinished: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

data class DownloadTaskItem(
    val id: String = UUID.randomUUID().toString(),
    val item: MediaItem,
    val displayName: String,
    val fileSize: Long,
    val status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    val stage: String = "Queued",
    val progress: Int = 0,
    val errorMessage: String? = null,
)

data class DownloadProgressState(
    val mediaId: String,
    val stage: String,
    val percent: Int?, // null = indeterminate (e.g. decrypting)
)

data class BulkTransferProgress(
    val label: String,
    val processed: Int,
    val total: Int,
    val currentFileName: String? = null,
    val isShare: Boolean = false,
) {
    val progressPct: Int
        get() = if (total > 0) ((processed * 100) / total).coerceIn(0, 100) else 0
}

data class ToastBannerState(
    val id: Long,
    val message: String,
    val undoLabel: String? = null,
    val durationMs: Long = 3400L,
    val expiresAtMs: Long = System.currentTimeMillis() + durationMs,
    val onUndo: (() -> Unit)? = null,
)

data class PasswordPromptRequest(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val onVerify: suspend (password: String) -> Unit,
)

enum class PhotosSourceTab {
    PIKS_CLOUD,
    ON_DEVICE,
}

enum class SmartAlbumKind {
    RECENTLY_UPLOADED,
    FAVORITES,
}

data class InitialSetupConfig(
    val encryptByDefault: Boolean,
    val autoBackupEnabled: Boolean,
    val selectedBackupFolders: List<DeviceMediaFolder>,
    val wifiOnly: Boolean,
    val includeVideos: Boolean,
    val encryptAutoBackup: Boolean,
    val uploadQuality: UploadQuality,
    val storageSaverTarget: StorageSaverTarget,
    val maxCacheSizeMb: Int,
    val maxThumbCacheSizeMb: Int,
    val appLockEnabled: Boolean,
    val appLockPin: String?,
    val biometricEnabled: Boolean,
    val linkVaultUnlock: Boolean,
    val biometricVaultUnlock: Boolean,
    val smartSearchEnabled: Boolean = false,
    val smartSearchWifiOnly: Boolean = true,
)

data class MainUiState(
    val booting: Boolean = true,
    val serverUrl: String = "",
    val serverConnected: Boolean = false,
    val serverConnecting: Boolean = false,
    val serverError: String? = null,
    val lastCheckedServerUrl: String = "",
    val serverCheckLatencyMs: Long? = null,
    val setupStatus: SetupStatusResponse? = null,
    val authSubmitting: Boolean = false,
    val authError: String? = null,
    val user: UserProfile? = null,
    val showInitialSetupWizard: Boolean = false,

    val section: NavSection = NavSection.PHOTOS,
    val selectedAlbumId: String? = null,
    val searchQuery: String = "",
    val typeFilter: String = "all", // all | photo | video
    val encFilter: String = "all", // all | true | false
    val dateFrom: String = "",
    val dateTo: String = "",

    val items: List<MediaItem> = emptyList(),
    val smartSearchHits: List<SmartSearchHit> = emptyList(),
    val smartSearchExtraItems: Map<String, MediaItem> = emptyMap(),
    val nextCursor: String? = null,
    val totalCount: Int = 0,
    val loadingMedia: Boolean = false,
    val refreshing: Boolean = false,
    val albums: List<AlbumSummary> = emptyList(),
    val sharedAlbums: List<AlbumSummary> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val deletingIds: Set<String> = emptySet(),

    val lightboxIndex: Int? = null,
    val customLightboxItems: List<MediaItem>? = null,
    val editingMedia: MediaItem? = null,
    val activeDownload: DownloadProgressState? = null,
    val downloadQueue: List<DownloadTaskItem> = emptyList(),
    val activeTransfersTab: TransfersTab = TransfersTab.UPLOADS,
    val emptyTrashJob: EmptyTrashJobStatus? = null,
    val bulkTransferProgress: BulkTransferProgress? = null,
    val activeToast: ToastBannerState? = null,
    val isOnline: Boolean = true,
    val serverUnreachable: Boolean = false,
    val showUploadSheet: Boolean = false,
    val isStagingUploads: Boolean = false,
    val stagingUploadsLabel: String? = null,
    val showVaultSetup: Boolean = false,
    val showVaultUnlock: Boolean = false,
    val showRotatePassphrase: Boolean = false,
    val pendingRecoveryKey: String? = null,
    val albumPickerTargetIds: List<String>? = null,

    // Shared Album Conversation & Member Notifications
    val chatTargetAlbum: AlbumSummary? = null,
    val chatAttachedMedia: MediaItem? = null,
    val unreadAlbumCommentCounts: Map<String, Int> = emptyMap(),
    val sseConnected: Boolean = false,

    // Memories ("On This Day") & Places (Interactive Map)
    val memories: List<MemoryYearGroup> = emptyList(),
    val placesItems: List<MediaItem> = emptyList(),
    val placesLoading: Boolean = false,

    val passwordPrompt: PasswordPromptRequest? = null,
    val passwordPromptError: String? = null,
    val passwordPromptSubmitting: Boolean = false,

    // Smart albums & On Device folder albums (inside Albums tab)
    val photosTab: PhotosSourceTab = PhotosSourceTab.PIKS_CLOUD,
    val activeSmartAlbum: SmartAlbumKind? = null,
    val recentlyUploadedCover: MediaItem? = null,
    val recentlyUploadedCount: Int = 0,
    val favoritesCover: MediaItem? = null,
    val favoritesCount: Int = 0,
    val deviceFolders: List<DeviceMediaFolder> = emptyList(),
    val loadingFolders: Boolean = false,
    val onDeviceFolderItemIds: Map<String, Set<Long>> = emptyMap(),
    val selectedOnDeviceFolder: DeviceMediaFolder? = null,
    val onDeviceFolderItems: List<DeviceMediaEntry> = emptyList(),
    val loadingOnDeviceFolderItems: Boolean = false,
    val localCleanupScan: LocalCleanupScanResult = LocalCleanupScanResult(),
    val scanningLocalCleanup: Boolean = false,
    val localCleanupProgress: LocalCleanupProgress? = null,
    val localCleanupSummary: LocalCleanupSummary? = null,
    val uploadingAvatar: Boolean = false,

    // Admin data
    val adminOverview: AdminOverview? = null,
    val adminUsers: List<AdminUserSummary> = emptyList(),
    val adminStorage: StorageHealthInfo? = null,
    val adminSettings: SystemSettings? = null,
    val adminLoading: Boolean = false,
)

class PiksViewModel(val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    val themeMode = container.settingsStore.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val mapTheme = container.settingsStore.mapThemeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val recentTags = container.settingsStore.recentTagsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentSearches = container.settingsStore.recentSearchesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val albumSortMode = container.settingsStore.albumSortModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AlbumSortMode.RECENT)

    val gridDensity = container.settingsStore.gridDensityFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, GridDensity.CONDENSED)

    val albumGridColumns = container.settingsStore.albumGridColumnsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 3)

    val roundedGridCorners = container.settingsStore.roundedGridCornersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val liquidGlassEnabled = container.settingsStore.liquidGlassEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val faceGroupingStrictness = container.settingsStore.faceGroupingStrictnessFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, FaceGroupingStrictness.BALANCED)

    val faceMatchAccessories = container.settingsStore.faceMatchAccessoriesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val instantMessagesEnabled = container.settingsStore.instantMessagesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val gridAspect = container.settingsStore.gridAspectFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, GridAspect.SQUARE)

    val gridSpacing = container.settingsStore.gridSpacingFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, GridSpacing.NORMAL)

    val backupSettings = container.settingsStore.backupSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BackupSettings())

    val maxCacheSizeMb = container.settingsStore.maxCacheSizeMbFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_MAX_CACHE_MB)

    val maxThumbCacheSizeMb = container.settingsStore.maxThumbCacheSizeMbFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_MAX_THUMB_CACHE_MB)

    val accentColorHex = container.settingsStore.accentColorHexFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_ACCENT_COLOR_HEX)

    val appLockSettings = container.settingsStore.appLockSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLockSettings())

    val smartSearchEnabled = container.settingsStore.smartSearchEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val smartSearchWifiOnly = container.settingsStore.smartSearchWifiOnlyFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val maxSearchIndexSizeMb = container.settingsStore.maxSearchIndexSizeMbFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_MAX_SEARCH_INDEX_MB)

    val smartSearchUiState = container.smartSearch.uiState

    private val smartSearchItemCache = LinkedHashMap<String, MediaItem>()
    private var smartSearchJob: Job? = null

    private val _cacheStats = MutableStateFlow(MediaCacheStats(0L, 0L, 0))
    val cacheStats: StateFlow<MediaCacheStats> = _cacheStats.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    val vaultStatus = container.vaultManager.status
    val vaultAutoLockDeadlineMs = container.vaultManager.autoLockDeadlineEpochMs
    val backgroundKeyPersisted = container.vaultManager.backgroundKeyPersisted
    val biometricVaultEnabled = container.vaultManager.biometricVaultEnabled
    val metaVersion = container.vaultManager.metaVersion
    val shareKeyVersion = container.vaultManager.shareKeyVersion

    val backedUpMediaStoreIds: StateFlow<Set<Long>> = container.database.backedUpMediaDao()
        .observeAllBackedUpIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val activeUploadMediaStoreIds: StateFlow<Set<Long>> = container.database.uploadQueueDao()
        .observeActiveMediaStoreIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val localFavoriteIds: StateFlow<Set<Long>> = container.database.localFavoriteDao()
        .observeAllIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val autoSyncingAlbumIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var pendingEnableBiometricVault: Boolean = false
    private var pendingLegacyMigrationPassword: String? = null

    val uploadQueue = container.database.uploadQueueDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingUploadCount = container.database.uploadQueueDao().observePendingCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val backedUpCount = container.database.backedUpMediaDao().observeBackedUpCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val savedBackupFolders = container.database.backupFolderDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uploadWorkerDiagnostic = container.uploadScheduler.observeUploadWorkerDiagnostic()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UploadWorkerDiagnostic())

    private val _conditionRefreshTick = MutableStateFlow(0L)
    val conditionRefreshTick: StateFlow<Long> = _conditionRefreshTick.asStateFlow()

    private var lastForegroundAutoScanMs: Long = 0L

    private var mediaFetchJob: Job? = null
    private var emptyTrashPollJob: Job? = null
    private var searchRecordJob: Job? = null
    private var toastDismissJob: Job? = null
    private var toastIdSeq: Long = 0L
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerConnectivityObserver()
        bootstrap()
        viewModelScope.launch {
            container.libraryRefreshEvents.collect {
                if (_state.value.user != null) {
                    refreshLibrary()
                }
            }
        }
        container.smartSearch.onModelReady = {
            if (smartSearchEnabled.value && _state.value.user != null) {
                indexSmartSearchNow(showToastMessage = false)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (_: Exception) {
        }
    }

    private fun registerConnectivityObserver() {
        try {
            val cm = container.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            connectivityManager = cm
            val currentlyOnline = cm.activeNetwork?.let { net ->
                cm.getNetworkCapabilities(net)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } ?: false
            _state.update { it.copy(isOnline = currentlyOnline) }

            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !_state.value.isOnline || _state.value.serverUnreachable
                    _state.update { it.copy(isOnline = true, serverUnreachable = false) }
                    _conditionRefreshTick.value += 1L
                    if (wasOffline && _state.value.user != null) {
                        refreshLibrary()
                    }
                    wakeBackgroundUploadsOnNetworkChange()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    _conditionRefreshTick.value += 1L
                    if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    ) {
                        wakeBackgroundUploadsOnNetworkChange()
                    }
                }

                override fun onLost(network: Network) {
                    val stillOnline = cm.activeNetwork?.let { net ->
                        cm.getNetworkCapabilities(net)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                    } ?: false
                    _state.update { it.copy(isOnline = stillOnline) }
                    _conditionRefreshTick.value += 1L
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    private fun wakeBackgroundUploadsOnNetworkChange() {
        viewModelScope.launch {
            try {
                if (_state.value.user == null || !container.cookieJar.hasSessionCookie()) return@launch
                val bk = container.settingsStore.getBackupSettings()
                val pending = container.database.uploadQueueDao().getRunnableTasks()
                if (pending.isNotEmpty()) {
                    val conditionsMet = BackupConditionEvaluator.evaluate(container.appContext, bk) == BackupConditionBlocker.NONE
                    if (conditionsMet) {
                        container.uploadScheduler.wakeUploadWorkerIfIdle(
                            respectBackupConstraints = true,
                            forceImmediate = false,
                        )
                    }
                } else if (bk.autoBackupEnabled &&
                    BackupConditionEvaluator.evaluate(container.appContext, bk) == BackupConditionBlocker.NONE
                ) {
                    val now = System.currentTimeMillis()
                    if (now - lastForegroundAutoScanMs > 30_000L) {
                        lastForegroundAutoScanMs = now
                        container.uploadScheduler.triggerIncrementalBackupScan()
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun retryConnection() {
        _state.update { it.copy(serverUnreachable = false) }
        viewModelScope.launch {
            try {
                val refreshed = container.api.me()
                _state.update { it.copy(user = refreshed, serverConnected = true, serverUnreachable = false) }
                container.settingsStore.saveCachedUserProfile(refreshed, container.api.baseUrl())
                applyServerUserPrefs(refreshed)
                if (container.vaultManager.bundle.value == null && refreshed.hasVault) {
                    container.vaultManager.refreshFromServer(refreshed.autoLockMinutes)
                }
            } catch (e: ApiException) {
                if (e.status == 401) {
                    logout()
                    return@launch
                }
                _state.update { it.copy(serverUnreachable = true) }
                return@launch
            } catch (_: Exception) {
                _state.update { it.copy(serverUnreachable = true) }
                return@launch
            }
            refreshLibrary()
        }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val lockCfg = container.settingsStore.getAppLockSettings()
            if (lockCfg.enabled && container.appLockManager.hasPin()) {
                _isAppLocked.value = true
            }
            refreshCacheStats()

            val savedUrl = container.settingsStore.getServerUrl()
            container.updateCachedServerUrl(savedUrl)
            _state.update { it.copy(serverUrl = savedUrl) }

            if (savedUrl.isNotBlank()) {
                try {
                    val status = container.api.getSetupStatus(savedUrl)
                    _state.update { it.copy(serverConnected = true, setupStatus = status) }
                } catch (_: Exception) {
                    // Server might be temporarily unreachable
                }

                if (container.cookieJar.hasSessionCookie()) {
                    try {
                        val user = container.api.me()
                        onAuthenticatedInternal(user)
                        _state.update { it.copy(booting = false) }
                        return@launch
                    } catch (e: ApiException) {
                        if (e.status == 401) {
                            container.cookieJar.clear()
                            container.settingsStore.saveCachedUserProfile(null, savedUrl)
                        } else {
                            val cachedUser = container.settingsStore.getCachedUserProfile(savedUrl)
                            if (cachedUser != null) {
                                restoreOfflineSession(cachedUser)
                                _state.update { it.copy(booting = false) }
                                return@launch
                            }
                        }
                    } catch (_: Exception) {
                        // Cold-starting offline with an existing session cookie: keep the user signed in
                        // with the cached profile and show the offline/unreachable banner instead of AuthScreen.
                        val cachedUser = container.settingsStore.getCachedUserProfile(savedUrl)
                        if (cachedUser != null) {
                            restoreOfflineSession(cachedUser)
                            _state.update { it.copy(booting = false) }
                            return@launch
                        }
                    }
                }
            }
            _state.update { it.copy(booting = false) }
        }
    }

    private suspend fun restoreOfflineSession(cachedUser: UserProfile) {
        _state.update {
            it.copy(
                user = cachedUser,
                serverConnected = true,
                serverUnreachable = true,
                authError = null,
                showInitialSetupWizard = false,
            )
        }
        applyServerUserPrefs(cachedUser)
        container.vaultManager.applyOfflineFallback(
            hasVault = cachedUser.hasVault,
            autoLockMins = cachedUser.autoLockMinutes,
        )
    }

    fun showToast(message: String) {
        postToast(message = message, undoLabel = null, durationMs = 3400L, onUndo = null)
    }

    fun showUndoToast(
        message: String,
        undoLabel: String = "Undo",
        durationMs: Long = 5000L,
        onUndo: () -> Unit,
    ) {
        postToast(message = message, undoLabel = undoLabel, durationMs = durationMs, onUndo = onUndo)
    }

    fun dismissToast(id: Long) {
        toastDismissJob?.cancel()
        _state.update { cur ->
            if (cur.activeToast?.id == id) cur.copy(activeToast = null) else cur
        }
    }

    private fun postToast(
        message: String,
        undoLabel: String?,
        durationMs: Long,
        onUndo: (() -> Unit)?,
    ) {
        toastDismissJob?.cancel()
        val id = ++toastIdSeq
        val banner = ToastBannerState(
            id = id,
            message = message,
            undoLabel = undoLabel,
            durationMs = durationMs,
            expiresAtMs = System.currentTimeMillis() + durationMs,
            onUndo = onUndo,
        )
        _state.update { it.copy(activeToast = banner) }
        toastDismissJob = viewModelScope.launch {
            delay(durationMs)
            _state.update { cur ->
                if (cur.activeToast?.id == id) cur.copy(activeToast = null) else cur
            }
        }
    }

    private fun undoTrash(
        ids: List<String>,
        prevItems: List<MediaItem>? = null,
        prevTotal: Int? = null,
    ) {
        if (ids.isEmpty()) return
        if (prevItems != null && prevTotal != null && _state.value.section != NavSection.TRASH) {
            _state.update { it.copy(items = prevItems, totalCount = prevTotal) }
        }
        viewModelScope.launch {
            try {
                container.api.bulkMediaAction(ids, "restore")
                showToast(
                    if (ids.size == 1) "Restored from Trash" else "Restored ${ids.size} items from Trash",
                )
                if (prevItems == null || _state.value.section == NavSection.TRASH) {
                    refreshLibrary()
                } else {
                    loadAlbums()
                    refreshUserProfile()
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to undo")
                refreshLibrary()
            }
        }
    }

    // --- Server & Auth ---

    fun checkServer(rawUrl: String) {
        val normalized = SettingsStore.normalizeServerUrl(rawUrl)
        if (normalized.isBlank()) {
            _state.update {
                it.copy(
                    serverConnected = false,
                    serverConnecting = false,
                    lastCheckedServerUrl = "",
                    serverCheckLatencyMs = null,
                    serverError = "Enter a valid server URL (e.g. https://photos.example.com)",
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    serverConnecting = true,
                    serverError = null,
                    serverCheckLatencyMs = null,
                )
            }
            val startedMs = android.os.SystemClock.elapsedRealtime()
            try {
                val status = withTimeout(10_000L) {
                    container.api.getHealth(normalized)
                    container.api.getSetupStatus(normalized)
                }
                val latencyMs = (android.os.SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(1L)
                container.settingsStore.setServerUrl(normalized)
                container.updateCachedServerUrl(normalized)
                _state.update {
                    it.copy(
                        serverUrl = normalized,
                        serverConnected = true,
                        serverConnecting = false,
                        lastCheckedServerUrl = normalized,
                        serverCheckLatencyMs = latencyMs,
                        serverError = null,
                        setupStatus = status,
                    )
                }
            } catch (e: Exception) {
                val friendlyErr = if (SettingsStore.isCloudServerUrl(normalized)) {
                    "Couldn't reach Piks Cloud right now. Check your connection and try again."
                } else {
                    when (e) {
                        is TimeoutCancellationException, is java.net.SocketTimeoutException ->
                            "Connection timed out reaching $normalized. Check the URL, port, and firewall."
                        is java.net.UnknownHostException ->
                            "Could not find host for $normalized. Check the domain name or IP address."
                        is java.net.ConnectException ->
                            "Connection refused by $normalized. Make sure your Piks server is running."
                        is javax.net.ssl.SSLException ->
                            "SSL/TLS error connecting to $normalized. Check your HTTPS certificate or try http:// on LAN."
                        else -> e.message?.takeIf { it.isNotBlank() }
                            ?: "Could not reach Piks server at $normalized"
                    }
                }
                _state.update {
                    it.copy(
                        serverConnected = false,
                        serverConnecting = false,
                        lastCheckedServerUrl = normalized,
                        serverCheckLatencyMs = null,
                        serverError = friendlyErr,
                    )
                }
            }
        }
    }

    fun setAuthError(message: String?) {
        _state.update { it.copy(authError = message) }
    }

    fun signInWithGoogle(rawUrl: String, idToken: String, displayName: String?) {
        val normalized = SettingsStore.normalizeServerUrl(rawUrl)
        viewModelScope.launch {
            _state.update { it.copy(authSubmitting = true, authError = null, serverError = null) }
            try {
                if (normalized.isNotBlank()) {
                    container.settingsStore.setServerUrl(normalized)
                    container.updateCachedServerUrl(normalized)
                }
                val res = container.api.oauthGoogle(idToken, displayName)
                onAuthenticatedInternal(res.user)
                _state.update {
                    it.copy(
                        serverUrl = normalized,
                        serverConnected = true,
                        authSubmitting = false,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        authSubmitting = false,
                        authError = e.message ?: "Google Sign-In failed",
                    )
                }
            }
        }
    }

    fun login(rawUrl: String, username: String, password: String) {
        val normalized = SettingsStore.normalizeServerUrl(rawUrl)
        viewModelScope.launch {
            _state.update { it.copy(authSubmitting = true, authError = null, serverError = null) }
            try {
                container.settingsStore.setServerUrl(normalized)
                container.updateCachedServerUrl(normalized)
                val trimmedUser = username.trim()
                val params = try {
                    container.api.getLoginParams(trimmedUser)
                } catch (_: Exception) {
                    null
                }
                if (params != null && params.authKeyVersion == 1 && !params.authKdfSaltB64.isNullOrBlank()) {
                    val salt = PiksCryptoEngine.fromBase64(params.authKdfSaltB64)
                    val derived = withContext(Dispatchers.Default) {
                        PiksCryptoEngine.deriveSplitKeys(password, salt, params.kdfParams)
                    }
                    try {
                        val user = container.api.login(trimmedUser, derived.authKeyB64)
                        val bundle = try { container.api.getVaultKeyBundle() } catch (_: Exception) { null }
                        if (bundle != null) {
                            try {
                                val mk = withContext(Dispatchers.Default) {
                                    PiksCryptoEngine.unwrapMasterKeyWithKek(bundle, derived.vaultKek)
                                }
                                container.vaultManager.unlockWithDerivedMasterKey(mk, bundle)
                                mk.fill(0)
                            } catch (_: Exception) {
                                // Vault can still be unlocked manually
                            }
                        }
                        _state.update { it.copy(serverUrl = normalized, serverConnected = true, authSubmitting = false) }
                        onAuthenticatedInternal(user, fromInteractiveAuth = true)
                    } finally {
                        derived.wipe()
                    }
                } else {
                    // Legacy v0 login -> seamless auto-migration to Split-Key v1
                    var user = container.api.login(trimmedUser, password)
                    var recoveryKeyForUi: String? = null
                    pendingLegacyMigrationPassword = null

                    if (user.hasPassword && user.authKeyVersion == 0) {
                        try {
                            if (!user.hasVault) {
                                val newSalt = PiksCryptoEngine.randomBytes(16)
                                val derived = withContext(Dispatchers.Default) {
                                    PiksCryptoEngine.deriveSplitKeys(password, newSalt)
                                }
                                try {
                                    val created = withContext(Dispatchers.Default) {
                                        PiksCryptoEngine.createVaultBundleWithKek(derived.vaultKek, newSalt)
                                    }
                                    user = container.api.migrateSplitKey(
                                        currentPassword = password,
                                        newPassword = derived.authKeyB64,
                                        authKdfSaltB64 = PiksCryptoEngine.toBase64(newSalt),
                                        vaultSetup = created.setupPayload,
                                    )
                                    container.vaultManager.unlockWithDerivedMasterKey(created.masterKey)
                                    created.masterKey.fill(0)
                                    recoveryKeyForUi = created.recoveryKeyText
                                } finally {
                                    derived.wipe()
                                }
                            } else {
                                val bundle = try { container.api.getVaultKeyBundle() } catch (_: Exception) { null }
                                if (bundle != null) {
                                    val mk = try {
                                        withContext(Dispatchers.Default) {
                                            PiksCryptoEngine.unwrapMasterKeyWithPassphrase(bundle, password)
                                        }
                                    } catch (_: Exception) {
                                        null
                                    }
                                    if (mk != null) {
                                        val newSalt = PiksCryptoEngine.randomBytes(16)
                                        val derived = withContext(Dispatchers.Default) {
                                            PiksCryptoEngine.deriveSplitKeys(password, newSalt)
                                        }
                                        try {
                                            val rotate = withContext(Dispatchers.Default) {
                                                PiksCryptoEngine.rewrapMasterKeyWithKek(mk, derived.vaultKek, newSalt)
                                            }
                                            user = container.api.migrateSplitKey(
                                                currentPassword = password,
                                                newPassword = derived.authKeyB64,
                                                authKdfSaltB64 = PiksCryptoEngine.toBase64(newSalt),
                                                vaultRotate = rotate,
                                            )
                                            container.vaultManager.unlockWithDerivedMasterKey(mk)
                                        } finally {
                                            derived.wipe()
                                            mk.fill(0)
                                        }
                                    } else {
                                        // Separate legacy Vault passphrase: finish migration automatically once unlocked
                                        pendingLegacyMigrationPassword = password
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            // Non-fatal: login still succeeds and retries next login
                        }
                    }

                    _state.update {
                        it.copy(
                            serverUrl = normalized,
                            serverConnected = true,
                            authSubmitting = false,
                            pendingRecoveryKey = recoveryKeyForUi ?: it.pendingRecoveryKey,
                        )
                    }
                    onAuthenticatedInternal(user, fromInteractiveAuth = true)
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        authSubmitting = false,
                        authError = e.message ?: "Sign in failed",
                    )
                }
            }
        }
    }

    fun register(rawUrl: String, username: String, displayName: String, password: String) {
        val normalized = SettingsStore.normalizeServerUrl(rawUrl)
        viewModelScope.launch {
            _state.update { it.copy(authSubmitting = true, authError = null, serverError = null) }
            try {
                container.settingsStore.setServerUrl(normalized)
                container.updateCachedServerUrl(normalized)
                val salt = PiksCryptoEngine.randomBytes(16)
                val derived = withContext(Dispatchers.Default) {
                    PiksCryptoEngine.deriveSplitKeys(password, salt)
                }
                val created = try {
                    withContext(Dispatchers.Default) {
                        PiksCryptoEngine.createVaultBundleWithKek(derived.vaultKek, salt)
                    }
                } finally {
                    derived.wipe()
                }
                val user = try {
                    container.api.register(
                        username = username.trim(),
                        displayName = displayName.ifBlank { null },
                        password = derived.authKeyB64,
                        authKeyVersion = 1,
                        authKdfSaltB64 = PiksCryptoEngine.toBase64(salt),
                        vaultSetup = created.setupPayload,
                    )
                } catch (e: Exception) {
                    created.masterKey.fill(0)
                    throw e
                }
                container.vaultManager.unlockWithDerivedMasterKey(created.masterKey)
                created.masterKey.fill(0)
                _state.update {
                    it.copy(
                        serverUrl = normalized,
                        serverConnected = true,
                        authSubmitting = false,
                        pendingRecoveryKey = created.recoveryKeyText,
                    )
                }
                onAuthenticatedInternal(user, fromInteractiveAuth = true)
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        authSubmitting = false,
                        authError = e.message ?: "Registration failed",
                    )
                }
            }
        }
    }

    fun dismissPendingRecoveryKey() {
        _state.update { it.copy(pendingRecoveryKey = null) }
    }

    private suspend fun onAuthenticatedInternal(
        user: UserProfile,
        fromInteractiveAuth: Boolean = false,
    ) {
        container.diagnostics.log(
            "avatar",
            "Signed in as @${user.username} (${user.role}); profile photo on server: ${if (user.hasAvatar) "yes" else "no"}",
        )
        // Isolate local Room backup/upload tables and media cache if signing into a different account or server
        val newAccountKey = SettingsStore.normalizeAccountKey("${container.api.baseUrl().trimEnd('/')}|${user.id}")
        val prevAccountKey = SettingsStore.normalizeAccountKey(container.settingsStore.getLastAccountKey())
        if (prevAccountKey.isNotBlank() && prevAccountKey != newAccountKey) {
            withContext(Dispatchers.IO) {
                container.database.uploadQueueDao().clearAll()
                container.database.backedUpMediaDao().clearAll()
                container.database.backupFolderDao().clearAll()
                container.database.mediaUploadMetaDao().clearAll()
                container.mediaCache.clearAll()
                container.hdBitmapCache.evictAll()
                container.imageLoader.memoryCache?.clear()
                container.imageLoader.diskCache?.clear()
            }
            container.settingsStore.updateBackupSettings {
                it.copy(autoBackupEnabled = false, targetAlbumId = "", lastScanEpochMs = 0L)
            }
            container.uploadScheduler.cancelActiveUploads()
        }
        container.settingsStore.setLastAccountKey(newAccountKey)
        container.settingsStore.saveCachedUserProfile(user, container.api.baseUrl())

        val needsWizard = when (user.setupWizardCompleted) {
            false -> true
            true -> false
            null -> fromInteractiveAuth && !container.settingsStore.hasCompletedOnboarding(newAccountKey)
        }
        _state.update {
            it.copy(
                user = user,
                authError = null,
                showInitialSetupWizard = needsWizard,
            )
        }
        applyServerUserPrefs(user)
        container.vaultManager.refreshFromServer(user.autoLockMinutes)
        // Unified App & Vault Lock: when App Lock is not actively locking the UI,
        // automatically restore the hardware-wrapped Vault key so there is no redundant Vault Unlock prompt.
        if (!_isAppLocked.value &&
            container.vaultManager.status.value == VaultStatus.LOCKED &&
            container.vaultManager.hasPersistedDeviceVaultKey()
        ) {
            if (container.vaultManager.unlockFromAppLockLink()) {
                container.uploadScheduler.resumeVaultPausedIfUnlocked()
            }
        }
        loadAlbums()
        fetchMediaPage(cursor = null)
        loadMemories()
        checkEmptyTrashStatus()
        startNotificationPolling()
        val bk = container.settingsStore.backupSettingsFlow.first()
        container.syncLiveBackupMonitors(
            autoBackupEnabled = bk.autoBackupEnabled,
            includeVideos = bk.includeVideos,
            alwaysOnMonitor = bk.alwaysOnMonitor,
            allowStartForegroundService = true,
        )
        if (bk.autoBackupEnabled) {
            container.uploadScheduler.syncAutoBackupSchedules(bk, resetContentObserver = false)
        }
    }

    fun reopenSetupWizard() {
        container.diagnostics.log("Setup", "Re-opened setup wizard from Settings")
        _state.update { it.copy(showInitialSetupWizard = true) }
    }

    fun skipInitialSetup() {
        viewModelScope.launch {
            val user = _state.value.user
            if (user != null) {
                val accountKey = "${container.api.baseUrl().trimEnd('/')}|${user.id}"
                container.settingsStore.markOnboardingCompleted(accountKey)
                try {
                    val updatedUser = container.api.updateProfile(setupWizardCompleted = true)
                    _state.update { it.copy(user = updatedUser) }
                } catch (_: Exception) {
                }
            }
            _state.update { it.copy(showInitialSetupWizard = false) }
        }
    }

    fun completeInitialSetup(config: InitialSetupConfig) {
        viewModelScope.launch {
            val user = _state.value.user
            // 1. Encryption default & wizard completion flag on user profile
            if (user != null) {
                try {
                    val updatedUser = container.api.updateProfile(
                        encryptByDefault = if (user.encryptByDefault != config.encryptByDefault) {
                            config.encryptByDefault
                        } else {
                            null
                        },
                        setupWizardCompleted = true,
                    )
                    _state.update { it.copy(user = updatedUser) }
                } catch (_: Exception) {
                }
            }

            // 2. Auto-backup, Storage Quality, and Local Cache settings
            container.settingsStore.updateBackupSettings { current ->
                current.copy(
                    autoBackupEnabled = config.autoBackupEnabled,
                    wifiOnly = config.wifiOnly,
                    includeVideos = config.includeVideos,
                    encryptAutoBackup = config.encryptAutoBackup,
                    uploadQuality = config.uploadQuality,
                    storageSaverTarget = config.storageSaverTarget,
                )
            }
            container.settingsStore.setMaxCacheSizeMb(config.maxCacheSizeMb)
            container.settingsStore.setMaxThumbCacheSizeMb(config.maxThumbCacheSizeMb)
            withContext(Dispatchers.IO) {
                container.mediaCache.trimToLimit(config.maxCacheSizeMb.toLong() * 1024L * 1024L)
                container.mediaCache.trimThumbToLimit(config.maxThumbCacheSizeMb.toLong() * 1024L * 1024L)
                _cacheStats.value = container.mediaCache.getStats()
            }

            if (config.autoBackupEnabled) {
                if (config.encryptAutoBackup && container.vaultManager.isUnlocked()) {
                    container.vaultManager.enableBackgroundKeyPersistence()
                }
                // Apply the exact backup folders selected by the user (never auto-select Camera)
                withContext(Dispatchers.IO) {
                    container.database.backupFolderDao().clearAll()
                    for (folder in config.selectedBackupFolders) {
                        container.database.backupFolderDao().upsert(
                            BackupFolderEntity(
                                bucketId = folder.bucketId,
                                displayName = folder.displayName,
                                relativePath = folder.relativePath,
                                enabled = true,
                            ),
                        )
                    }
                }
                val updatedBk = container.settingsStore.getBackupSettings()
                container.syncLiveBackupMonitors(
                    autoBackupEnabled = updatedBk.autoBackupEnabled,
                    includeVideos = updatedBk.includeVideos,
                    alwaysOnMonitor = updatedBk.alwaysOnMonitor,
                    allowStartForegroundService = true,
                )
                container.uploadScheduler.syncAutoBackupSchedules(updatedBk, resetContentObserver = true)
                container.uploadScheduler.triggerImmediateBackupScan()
            } else {
                val updatedBk = container.settingsStore.getBackupSettings()
                container.syncLiveBackupMonitors(
                    autoBackupEnabled = false,
                    includeVideos = updatedBk.includeVideos,
                    alwaysOnMonitor = false,
                )
                container.uploadScheduler.syncAutoBackupSchedules(updatedBk, resetContentObserver = false)
            }

            // 4. Optional On-Device Smart Search
            container.settingsStore.setSmartSearchWifiOnly(config.smartSearchWifiOnly)
            container.settingsStore.setSmartSearchEnabled(config.smartSearchEnabled)
            if (config.smartSearchEnabled) {
                container.smartSearch.startModelDownloadIfNeeded()
            }

            // 3. App Lock, Biometrics & Vault unlock link
            if (config.appLockEnabled) {
                val pinToSave = config.appLockPin
                if (!pinToSave.isNullOrBlank()) {
                    withContext(Dispatchers.Default) { container.appLockManager.setPin(pinToSave) }
                }
                var linkedNow = false
                if (config.linkVaultUnlock) {
                    if (container.vaultManager.isUnlocked()) {
                        linkedNow = container.vaultManager.enableAppLockVaultLink()
                        if (config.biometricEnabled) {
                            container.vaultManager.enableBiometricVaultUnlock()
                        }
                    } else if (container.vaultManager.status.value != VaultStatus.NOT_SETUP) {
                        pendingEnableVaultAppLockLink = true
                        if (config.biometricEnabled) {
                            pendingEnableBiometricVault = true
                        }
                    }
                }
                container.settingsStore.updateAppLockSettings {
                    it.copy(
                        enabled = true,
                        biometricEnabled = config.biometricEnabled,
                        linkVaultUnlock = linkedNow || (config.linkVaultUnlock && pendingEnableVaultAppLockLink),
                    )
                }
            } else {
                if (config.biometricVaultUnlock) {
                    if (container.vaultManager.isUnlocked()) {
                        container.vaultManager.enableBiometricVaultUnlock()
                    } else if (container.vaultManager.status.value != VaultStatus.NOT_SETUP) {
                        pendingEnableBiometricVault = true
                    }
                }
            }

            if (user != null) {
                val accountKey = "${container.api.baseUrl().trimEnd('/')}|${user.id}"
                container.settingsStore.markOnboardingCompleted(accountKey)
            }
            _state.update { it.copy(showInitialSetupWizard = false) }
            showToast("Setup complete")
        }
    }

    private suspend fun applyServerUserPrefs(user: UserProfile) {
        container.settingsStore.setThemeMode(ThemeMode.fromKey(user.themePreference))
        SettingsStore.normalizeAccentHex(user.accentColor)?.let { hex ->
            container.settingsStore.setAccentColorHex(hex)
        }
        container.settingsStore.setGridDensity(GridDensity.fromKey(user.gridDensity))
        container.settingsStore.setAlbumGridColumns(user.albumGridColumns.coerceIn(1, 4))
        container.settingsStore.setGridAspect(GridAspect.fromKey(user.gridAspect))
        container.settingsStore.setGridSpacing(GridSpacing.fromKey(user.gridSpacing))
        container.settingsStore.setRoundedGridCorners(user.roundedGridCorners)
        container.settingsStore.setMapTheme(ThemeMode.fromKey(user.mapTheme))
    }

    fun logout() {
        viewModelScope.launch {
            try {
                container.api.logout()
            } catch (_: Exception) {
            }
            container.cookieJar.clear()
            container.settingsStore.saveCachedUserProfile(null, container.api.baseUrl())
            container.vaultManager.resetOnLogout()
            container.smartSearch.stopIndexing()
            container.faceClustering.clearAll(alsoClearServer = false)
            smartSearchJob?.cancel()
            smartSearchItemCache.clear()
            stopNotificationPolling()
            container.uploadScheduler.cancelActiveUploads()
            container.syncLiveBackupMonitors(
                autoBackupEnabled = false,
                includeVideos = false,
                alwaysOnMonitor = false,
            )
            withContext(Dispatchers.IO) {
                container.database.uploadQueueDao().clearAll()
                container.database.searchIndexDao().clearAll()
                container.settingsStore.setSmartSearchLastSyncIso("")
                container.mediaCache.clearAll()
                container.hdBitmapCache.evictAll()
                container.imageLoader.memoryCache?.clear()
                container.imageLoader.diskCache?.clear()
            }
            _cacheStats.value = MediaCacheStats(0L, 0L, 0)
            _state.update {
                MainUiState(
                    booting = false,
                    serverUrl = it.serverUrl,
                    serverConnected = it.serverConnected,
                    setupStatus = it.setupStatus,
                )
            }
        }
    }

    fun refreshUserProfile() {
        viewModelScope.launch {
            try {
                val updated = container.api.me()
                _state.update { it.copy(user = updated) }
                container.settingsStore.saveCachedUserProfile(updated, container.api.baseUrl())
                applyServerUserPrefs(updated)
            } catch (_: Exception) {
            }
        }
    }

    // --- Theme, Accent & Density (Synced to Server per user) ---

    fun toggleTheme() {
        viewModelScope.launch {
            val next = when (themeMode.value) {
                ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
                ThemeMode.SYSTEM -> ThemeMode.DARK
            }
            setThemeMode(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.settingsStore.setThemeMode(mode)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(themePreference = mode.key)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setAccentColorHex(hex: String) {
        val normalized = SettingsStore.normalizeAccentHex(hex) ?: return
        viewModelScope.launch {
            container.settingsStore.setAccentColorHex(normalized)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(accentColor = normalized)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun resetAccentColor() {
        viewModelScope.launch {
            val def = SettingsStore.DEFAULT_ACCENT_COLOR_HEX
            container.settingsStore.setAccentColorHex(def)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(accentColor = def)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
            showToast("Accent color reset to $def")
        }
    }

    fun markMediaHasThumb(mediaId: String) {
        _state.update { cur ->
            cur.copy(items = cur.items.map { if (it.id == mediaId) it.copy(hasThumb = true) else it })
        }
    }

    fun setGridDensity(density: GridDensity) {
        viewModelScope.launch {
            container.settingsStore.setGridDensity(density)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(gridDensity = density.key)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setAlbumGridColumns(columns: Int) {
        val clamped = columns.coerceIn(1, 4)
        viewModelScope.launch {
            container.settingsStore.setAlbumGridColumns(clamped)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(albumGridColumns = clamped)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setLiquidGlassEnabled(enabled)
        }
    }

    fun setFaceGroupingStrictness(strictness: FaceGroupingStrictness) {
        viewModelScope.launch {
            container.settingsStore.setFaceGroupingStrictness(strictness)
        }
    }

    fun setFaceMatchAccessories(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setFaceMatchAccessories(enabled)
        }
    }

    fun regroupPeopleNow(preserveNamed: Boolean = true) {
        val known = (_state.value.items + _state.value.placesItems).distinctBy { it.id }
        if (known.isEmpty()) {
            showToast("Open Photos first so your library is loaded")
            return
        }
        container.faceClustering.scanLibrary(known, forceRescan = true, preserveNamed = preserveNamed)
        showToast(
            if (preserveNamed) {
                "Re-grouping unnamed faces while keeping your named people…"
            } else {
                "Starting fresh and re-detecting all faces…"
            },
        )
    }

    fun setRoundedGridCorners(rounded: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setRoundedGridCorners(rounded)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(roundedGridCorners = rounded)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setGridAspect(aspect: GridAspect) {
        viewModelScope.launch {
            container.settingsStore.setGridAspect(aspect)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(gridAspect = aspect.key)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setGridSpacing(spacing: GridSpacing) {
        viewModelScope.launch {
            container.settingsStore.setGridSpacing(spacing)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(gridSpacing = spacing.key)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setMapTheme(mode: ThemeMode) {
        viewModelScope.launch {
            container.settingsStore.setMapTheme(mode)
            if (_state.value.user != null) {
                try {
                    val updated = container.api.updateProfile(mapTheme = mode.key)
                    _state.update { it.copy(user = updated) }
                } catch (_: Exception) {
                }
            }
        }
    }

    // --- Profile Avatar ---

    fun uploadProfileAvatar(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(uploadingAvatar = true) }
            try {
                val bytes = withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Could not read selected image")
                }
                if (bytes.size > 5 * 1024 * 1024) {
                    throw IllegalStateException("Please pick an image smaller than 5 MB")
                }
                val updated = container.api.uploadAvatar(bytes)
                _state.update { it.copy(user = updated, uploadingAvatar = false) }
                showToast("Profile picture updated")
            } catch (e: Exception) {
                _state.update { it.copy(uploadingAvatar = false) }
                showToast(e.message ?: "Failed to update profile picture")
            }
        }
    }

    fun deleteProfileAvatar() {
        viewModelScope.launch {
            _state.update { it.copy(uploadingAvatar = true) }
            try {
                val updated = container.api.deleteAvatar()
                _state.update { it.copy(user = updated, uploadingAvatar = false) }
                showToast("Profile picture removed")
            } catch (e: Exception) {
                _state.update { it.copy(uploadingAvatar = false) }
                showToast(e.message ?: "Failed to remove profile picture")
            }
        }
    }

    // --- Free Up Device Space ---

    fun scanLocalCleanup(clearSummary: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    scanningLocalCleanup = true,
                    localCleanupSummary = if (clearSummary) null else it.localCleanupSummary,
                )
            }
            val result = container.localSpaceCleaner.scanReclaimableMedia()
            _state.update { it.copy(localCleanupScan = result, scanningLocalCleanup = false) }
        }
    }

    fun clearLocalCleanupSummary() {
        _state.update { it.copy(localCleanupSummary = null) }
    }

    fun startSystemLocalCleanup(batchSize: Int) {
        _state.update {
            it.copy(
                localCleanupSummary = null,
                localCleanupProgress = LocalCleanupProgress(
                    processed = 0,
                    total = batchSize,
                    stage = "Waiting for Android confirmation…",
                ),
            )
        }
    }

    fun onSystemLocalCleanupResult(attemptedBatch: List<ReclaimableLocalItem>, approved: Boolean) {
        viewModelScope.launch {
            if (!approved || attemptedBatch.isEmpty()) {
                _state.update { it.copy(localCleanupProgress = null) }
                return@launch
            }
            _state.update {
                it.copy(
                    localCleanupProgress = LocalCleanupProgress(
                        processed = attemptedBatch.size,
                        total = attemptedBatch.size,
                        stage = "Verifying freed storage…",
                    ),
                )
            }
            val refreshed = container.localSpaceCleaner.scanReclaimableMedia()
            val stillPresentIds = refreshed.items.map { it.mediaStoreId }.toHashSet()
            val actuallyDeleted = attemptedBatch.filterNot { it.mediaStoreId in stillPresentIds }
            val photosDeleted = actuallyDeleted.count { !it.isVideo }
            val videosDeleted = actuallyDeleted.count { it.isVideo }
            val bytesFreed = actuallyDeleted.sumOf { it.sizeBytes }
            val summary = LocalCleanupSummary(
                photosDeleted = photosDeleted,
                videosDeleted = videosDeleted,
                bytesFreed = bytesFreed,
            )
            _state.update {
                it.copy(
                    localCleanupScan = refreshed,
                    localCleanupProgress = null,
                    localCleanupSummary = if (summary.totalDeleted > 0) summary else null,
                )
            }
            if (summary.totalDeleted > 0) {
                showToast(formatCleanupToast(summary))
            }
        }
    }

    fun deleteLegacyBackedUpMedia() {
        val items = _state.value.localCleanupScan.items
        if (items.isEmpty()) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    localCleanupSummary = null,
                    localCleanupProgress = LocalCleanupProgress(0, items.size, "Removing backed-up files…"),
                )
            }
            val summary = container.localSpaceCleaner.deleteLegacy(items) { processed, total ->
                _state.update {
                    it.copy(
                        localCleanupProgress = LocalCleanupProgress(
                            processed = processed,
                            total = total,
                            stage = "Removing backed-up files… ($processed / $total)",
                        ),
                    )
                }
            }
            val refreshed = container.localSpaceCleaner.scanReclaimableMedia()
            _state.update {
                it.copy(
                    localCleanupScan = refreshed,
                    localCleanupProgress = null,
                    localCleanupSummary = if (summary.totalDeleted > 0) summary else null,
                )
            }
            if (summary.totalDeleted > 0) {
                showToast(formatCleanupToast(summary))
            }
        }
    }

    private fun formatCleanupToast(summary: LocalCleanupSummary): String {
        val parts = buildList {
            if (summary.photosDeleted > 0) {
                add("${summary.photosDeleted} ${if (summary.photosDeleted == 1) "photo" else "photos"}")
            }
            if (summary.videosDeleted > 0) {
                add("${summary.videosDeleted} ${if (summary.videosDeleted == 1) "video" else "videos"}")
            }
        }.joinToString(" & ")
        return "Deleted $parts from this device"
    }

    // --- Media Cache Controls ---

    fun refreshCacheStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheStats.value = container.mediaCache.getStats()
        }
    }

    fun setMaxCacheSizeMb(sizeMb: Int) {
        viewModelScope.launch {
            container.settingsStore.setMaxCacheSizeMb(sizeMb)
            withContext(Dispatchers.IO) {
                container.mediaCache.trimToLimit(sizeMb.toLong() * 1024L * 1024L)
                _cacheStats.value = container.mediaCache.getStats()
            }
            showToast(if (sizeMb == 0) "Media disk cache turned off" else "Media cache limit updated")
        }
    }

    fun setMaxThumbCacheSizeMb(sizeMb: Int) {
        viewModelScope.launch {
            container.settingsStore.setMaxThumbCacheSizeMb(sizeMb)
            withContext(Dispatchers.IO) {
                container.mediaCache.trimThumbToLimit(sizeMb.toLong() * 1024L * 1024L)
                _cacheStats.value = container.mediaCache.getStats()
            }
            showToast(if (sizeMb == 0) "Thumbnail cache turned off" else "Thumbnail cache limit updated")
        }
    }

    fun clearMediaCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.mediaCache.clearMediaOnly()
                container.hdBitmapCache.evictAll()
                _cacheStats.value = container.mediaCache.getStats()
            }
            showToast("App media cache cleared")
        }
    }

    fun clearThumbCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.mediaCache.clearThumbCache()
                container.imageLoader.memoryCache?.clear()
                container.imageLoader.diskCache?.clear()
                _cacheStats.value = container.mediaCache.getStats()
            }
            showToast("Thumbnail cache cleared")
        }
    }

    // --- App Lock (PIN & Biometrics) ---

    private var pendingEnableVaultAppLockLink: Boolean = false

    fun canUseBiometrics(): Boolean = container.appLockManager.canUseBiometrics()

    fun hasAppLockPin(): Boolean = container.appLockManager.hasPin()

    fun getAppLockPinLength(): Int = container.appLockManager.getPinLength()

    fun hasAppLockVaultLink(): Boolean = container.vaultManager.hasAppLockVaultLink()

    fun hasBiometricVaultUnlock(): Boolean =
        container.vaultManager.hasBiometricVaultUnlock() || container.vaultManager.hasAppLockVaultLink()

    fun setBiometricVaultUnlock(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                if (container.vaultManager.isUnlocked()) {
                    if (container.vaultManager.enableBiometricVaultUnlock()) {
                        showToast("Biometric Vault unlock enabled")
                    }
                } else {
                    pendingEnableBiometricVault = true
                    _state.update { it.copy(showVaultUnlock = true) }
                    showToast("Unlock your Vault once to enable biometric unlock")
                }
            } else {
                pendingEnableBiometricVault = false
                container.vaultManager.disableBiometricVaultUnlock()
                showToast("Biometric Vault unlock disabled")
            }
        }
    }

    fun unlockVaultWithBiometrics() {
        viewModelScope.launch {
            if (container.vaultManager.unlockFromBiometricVault()) {
                _state.update { it.copy(showVaultUnlock = false) }
                resolveAllAlbumShareKeys()
                autoSyncSharedAlbumKeys()
                container.uploadScheduler.resumeVaultPausedIfUnlocked()
                if (_state.value.section == NavSection.PLACES) {
                    loadPlaces()
                }
                showToast("Vault unlocked")
            } else {
                showToast("Unlock Vault with passphrase once to refresh biometrics")
            }
        }
    }

    fun verifyAppLockPin(pin: String): Boolean = container.appLockManager.verifyPin(pin)

    fun enableAppLockWithPin(pin: String) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { container.appLockManager.setPin(pin) }
            val linked = container.vaultManager.enableAppLockVaultLink() || container.vaultManager.hasPersistedDeviceVaultKey()
            container.settingsStore.updateAppLockSettings { it.copy(enabled = true, linkVaultUnlock = linked || true) }
            showToast("App & Vault Lock enabled")
        }
    }

    fun changeAppLockPin(newPin: String) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { container.appLockManager.setPin(newPin) }
            showToast("App Lock PIN updated")
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            container.settingsStore.updateAppLockSettings {
                it.copy(enabled = false, biometricEnabled = false, linkVaultUnlock = false)
            }
            container.appLockManager.clearPin()
            _isAppLocked.value = false
            showToast("App Lock disabled")
        }
    }

    fun setBiometricUnlock(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.updateAppLockSettings { it.copy(biometricEnabled = enabled) }
        }
    }

    fun setLinkVaultUnlock(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                if (container.vaultManager.isUnlocked()) {
                    if (container.vaultManager.enableAppLockVaultLink()) {
                        container.settingsStore.updateAppLockSettings { it.copy(linkVaultUnlock = true) }
                        showToast("Vault linked to App Lock PIN & Biometrics")
                    }
                } else {
                    pendingEnableVaultAppLockLink = true
                    _state.update { it.copy(showVaultUnlock = true) }
                    showToast("Unlock your Vault once to link it with App Lock")
                }
            } else {
                pendingEnableVaultAppLockLink = false
                container.vaultManager.disableAppLockVaultLink()
                container.settingsStore.updateAppLockSettings { it.copy(linkVaultUnlock = false) }
                showToast("Vault unlinked from App Lock")
            }
        }
    }

    fun unlockVaultFromAppLockLink() {
        viewModelScope.launch {
            if (container.vaultManager.unlockFromAppLockLink()) {
                _state.update { it.copy(showVaultUnlock = false) }
                resolveAllAlbumShareKeys()
                autoSyncSharedAlbumKeys()
                container.uploadScheduler.resumeVaultPausedIfUnlocked()
                if (_state.value.section == NavSection.PLACES) {
                    loadPlaces()
                }
                showToast("Vault unlocked")
            } else {
                showToast("Unlock Vault with passphrase once to refresh link")
            }
        }
    }

    fun setAppLockTimeout(timeoutSeconds: Int) {
        viewModelScope.launch {
            container.settingsStore.updateAppLockSettings { it.copy(timeoutSeconds = timeoutSeconds) }
        }
    }

    fun lockAppNow() {
        if (appLockSettings.value.enabled && container.appLockManager.hasPin()) {
            container.vaultManager.lockVault()
            _isAppLocked.value = true
        }
    }

    fun unlockApp() {
        container.appLockManager.markUnlockedNow()
        _isAppLocked.value = false
        // Unified unlock: unlocking App Lock always restores the hardware-wrapped Vault key in one step
        if (!container.vaultManager.isUnlocked() && container.vaultManager.hasPersistedDeviceVaultKey()) {
            viewModelScope.launch {
                if (container.vaultManager.unlockFromAppLockLink()) {
                    resolveAllAlbumShareKeys()
                    autoSyncSharedAlbumKeys()
                    container.uploadScheduler.resumeVaultPausedIfUnlocked()
                    if (_state.value.section == NavSection.PLACES) {
                        loadPlaces()
                    }
                }
            }
        }
    }

    fun onAppBackgrounded() {
        container.realtimeHub.appInForeground = false
        // Never stamp a background timer if the app is already locked (or while a biometric prompt is open)
        if (!_isAppLocked.value && appLockSettings.value.enabled && container.appLockManager.hasPin()) {
            container.appLockManager.onAppBackgrounded()
        }
    }

    fun onAppForegrounded() {
        container.realtimeHub.appInForeground = true
        val cfg = appLockSettings.value
        val appLockActive = cfg.enabled && container.appLockManager.hasPin()
        // App Lock is strictly governed by the user's configured App Lock timer (never by legacy Vault auto-lock)
        if (appLockActive && !_isAppLocked.value) {
            if (container.appLockManager.shouldLockOnForeground(cfg.timeoutSeconds)) {
                container.vaultManager.lockVault()
                _isAppLocked.value = true
            }
        }
        if (!appLockActive && container.vaultManager.checkAutoLockExpiration()) {
            refreshCacheStats()
            if (container.vaultManager.hasPersistedDeviceVaultKey()) {
                container.vaultManager.unlockFromAppLockLink()
            } else {
                showToast("Vault auto-locked")
            }
        }
        _conditionRefreshTick.value += 1L

        // Proactively scan for newly captured photos & wake any stalled uploads when opening/returning to Piks
        viewModelScope.launch {
            try {
                if (_state.value.user == null || !container.cookieJar.hasSessionCookie()) return@launch
                val bk = container.settingsStore.getBackupSettings()
                container.syncLiveBackupMonitors(
                    autoBackupEnabled = bk.autoBackupEnabled,
                    includeVideos = bk.includeVideos,
                    alwaysOnMonitor = bk.alwaysOnMonitor,
                    allowStartForegroundService = true,
                )
                if (bk.autoBackupEnabled) {
                    val now = System.currentTimeMillis()
                    if (now - lastForegroundAutoScanMs >= 15_000L) {
                        lastForegroundAutoScanMs = now
                        container.uploadScheduler.triggerIncrementalBackupScan()
                    }
                }
                if (container.database.uploadQueueDao().getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.wakeUploadWorkerIfIdle(
                        respectBackupConstraints = true,
                        forceImmediate = false,
                    )
                }
                notificationsEndpointUnsupported = false
                startRealtimeStream()
                if (notificationPollJob?.isActive != true) {
                    startNotificationPolling()
                } else {
                    pollNotificationsOnce()
                }
            } catch (_: Throwable) {
            }
        }
    }

    // --- Navigation & Filters ---

    fun navigate(section: NavSection) {
        val prevSection = _state.value.section
        val sectionChanged = prevSection != section
        if (sectionChanged) {
            mediaFetchJob?.cancel()
        }
        val nextAlbumId = if (section == NavSection.ALBUMS) _state.value.selectedAlbumId else null
        val nextSmartAlbum = if (section == NavSection.ALBUMS) _state.value.activeSmartAlbum else null
        val nextDeviceFolder = if (section == NavSection.LIBRARY) _state.value.selectedOnDeviceFolder else null
        val clearForNewGallery = sectionChanged && (
            section == NavSection.PHOTOS ||
                section == NavSection.RECENT ||
                section == NavSection.FAVORITES ||
                section == NavSection.TRASH ||
                section == NavSection.ALBUMS
            )
        val leavingSearch = sectionChanged && prevSection == NavSection.SEARCH && section != NavSection.SEARCH
        _state.update {
            it.copy(
                section = section,
                selectedAlbumId = nextAlbumId,
                activeSmartAlbum = nextSmartAlbum,
                selectedOnDeviceFolder = nextDeviceFolder,
                selectedIds = emptySet(),
                deletingIds = emptySet(),
                searchQuery = if (leavingSearch) "" else it.searchQuery,
                smartSearchHits = if (leavingSearch) emptyList() else it.smartSearchHits,
                typeFilter = if (leavingSearch) "all" else it.typeFilter,
                encFilter = if (leavingSearch) "all" else it.encFilter,
                items = if (clearForNewGallery) emptyList() else it.items,
                nextCursor = if (clearForNewGallery) null else it.nextCursor,
                totalCount = if (clearForNewGallery) 0 else it.totalCount,
                loadingMedia = if (clearForNewGallery && (section != NavSection.ALBUMS || nextAlbumId != null || nextSmartAlbum != null)) true else it.loadingMedia,
            )
        }
        when (section) {
            NavSection.PHOTOS -> {
                fetchMediaPage(null)
                loadMemories()
            }
            NavSection.RECENT -> fetchMediaPage(null)
            NavSection.FAVORITES -> fetchMediaPage(null)
            NavSection.LIBRARY -> {
                loadPlaces()
                loadDeviceFolders()
            }
            NavSection.SEARCH -> {
                if (_state.value.searchQuery.isNotBlank()) {
                    triggerImmediateSmartSearch()
                    fetchMediaPage(null)
                }
            }
            NavSection.TRASH -> {
                fetchMediaPage(null)
                checkEmptyTrashStatus()
            }
            NavSection.ALBUMS -> {
                viewModelScope.launch { loadAlbums() }
                loadDeviceFolders()
                if (_state.value.selectedAlbumId != null || _state.value.activeSmartAlbum != null) fetchMediaPage(null)
            }
            NavSection.PLACES -> loadPlaces()
            NavSection.BACKUP -> loadDeviceFolders()
            NavSection.ADMIN -> loadAdminData()
            NavSection.SETTINGS -> {
                refreshUserProfile()
                refreshCacheStats()
            }
        }
    }

    fun openAlbum(albumId: String) {
        mediaFetchJob?.cancel()
        _state.update {
            it.copy(
                section = NavSection.ALBUMS,
                selectedAlbumId = albumId,
                activeSmartAlbum = null,
                selectedOnDeviceFolder = null,
                selectedIds = emptySet(),
                deletingIds = emptySet(),
                items = emptyList(),
                nextCursor = null,
                totalCount = 0,
                loadingMedia = true,
            )
        }
        viewModelScope.launch {
            val target = (_state.value.albums + _state.value.sharedAlbums).firstOrNull { it.id == albumId }
            if (target != null && container.vaultManager.isUnlocked() &&
                (!target.ownerWrappedAskB64.isNullOrBlank() || target.recipientWrappedAsk != null)
            ) {
                container.vaultManager.resolveAlbumShareKey(target)
            }
            if (_state.value.selectedAlbumId == albumId) {
                fetchMediaPage(null)
            }
        }
    }

    fun openSmartAlbum(kind: SmartAlbumKind) {
        mediaFetchJob?.cancel()
        _state.update {
            it.copy(
                section = NavSection.ALBUMS,
                selectedAlbumId = null,
                activeSmartAlbum = kind,
                selectedOnDeviceFolder = null,
                selectedIds = emptySet(),
                deletingIds = emptySet(),
                items = emptyList(),
                nextCursor = null,
                totalCount = 0,
                loadingMedia = true,
            )
        }
        fetchMediaPage(null)
    }

    fun closeAlbum() {
        mediaFetchJob?.cancel()
        _state.update {
            it.copy(
                selectedAlbumId = null,
                activeSmartAlbum = null,
                selectedOnDeviceFolder = null,
                selectedIds = emptySet(),
                deletingIds = emptySet(),
                items = emptyList(),
                nextCursor = null,
                totalCount = 0,
                loadingMedia = false,
            )
        }
        viewModelScope.launch { loadAlbums() }
    }

    fun setSearchQuery(q: String) {
        val clean = q.trim()
        _state.update {
            it.copy(
                searchQuery = q,
                smartSearchHits = if (clean.isEmpty()) emptyList() else it.smartSearchHits,
            )
        }
        fetchMediaPage(null, debounceMs = 220L)
        searchRecordJob?.cancel()
        smartSearchJob?.cancel()
        if (clean.isNotEmpty() && smartSearchEnabled.value) {
            smartSearchJob = viewModelScope.launch {
                delay(240L)
                val hits = container.smartSearch.search(clean)
                val knownIds = _state.value.items.map { it.id }.toHashSet().apply { addAll(smartSearchItemCache.keys) }
                val missing = hits.map { it.mediaId }.filter { it !in knownIds }.take(24)
                val fetched = LinkedHashMap<String, MediaItem>(smartSearchItemCache)
                for (mid in missing) {
                    val item = runCatching { container.api.getMedia(mid) }.getOrNull() ?: continue
                    smartSearchItemCache[item.id] = item
                    fetched[item.id] = item
                    if (item.isEncrypted && container.vaultManager.isUnlocked()) {
                        container.vaultManager.warmDecryptedMetadata(listOf(item))
                    }
                }
                if (_state.value.searchQuery.trim() == clean) {
                    _state.update { cur ->
                        cur.copy(
                            smartSearchHits = hits,
                            smartSearchExtraItems = fetched,
                        )
                    }
                }
            }
        }
        if (clean.length >= 2) {
            searchRecordJob = viewModelScope.launch {
                delay(900L)
                container.settingsStore.recordRecentSearch(clean)
            }
        }
    }

    fun triggerImmediateSmartSearch() {
        val clean = _state.value.searchQuery.trim()
        if (clean.isEmpty()) return
        if (clean.length >= 2) {
            viewModelScope.launch { container.settingsStore.recordRecentSearch(clean) }
        }
        if (smartSearchEnabled.value) {
            smartSearchJob?.cancel()
            smartSearchJob = viewModelScope.launch {
                val hits = container.smartSearch.search(clean)
                val knownIds = _state.value.items.map { it.id }.toHashSet().apply { addAll(smartSearchItemCache.keys) }
                val missing = hits.map { it.mediaId }.filter { it !in knownIds }.take(24)
                val fetched = LinkedHashMap<String, MediaItem>(smartSearchItemCache)
                for (mid in missing) {
                    val item = runCatching { container.api.getMedia(mid) }.getOrNull() ?: continue
                    smartSearchItemCache[item.id] = item
                    fetched[item.id] = item
                    if (item.isEncrypted && container.vaultManager.isUnlocked()) {
                        container.vaultManager.warmDecryptedMetadata(listOf(item))
                    }
                }
                if (_state.value.searchQuery.trim() == clean) {
                    _state.update { cur ->
                        cur.copy(
                            smartSearchHits = hits,
                            smartSearchExtraItems = fetched,
                        )
                    }
                }
            }
        }
    }

    fun setSmartSearchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setSmartSearchEnabled(enabled)
            if (enabled) {
                if (container.smartSearch.areModelsPresent()) {
                    indexSmartSearchNow(showToastMessage = false)
                } else {
                    container.smartSearch.startModelDownloadIfNeeded()
                }
                showToast("Smart Private Search enabled")
            } else {
                container.smartSearch.stopIndexing()
                smartSearchJob?.cancel()
                _state.update { it.copy(smartSearchHits = emptyList()) }
                showToast("Smart Private Search paused")
            }
        }
    }

    fun setSmartSearchWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch { container.settingsStore.setSmartSearchWifiOnly(wifiOnly) }
    }

    fun downloadSmartSearchModel(forceOnCellular: Boolean = false) {
        viewModelScope.launch {
            if (!smartSearchEnabled.value) {
                container.settingsStore.setSmartSearchEnabled(true)
            }
            container.smartSearch.startModelDownloadIfNeeded(forceOnCellular = forceOnCellular)
        }
    }

    fun indexSmartSearchNow(showToastMessage: Boolean = true) {
        viewModelScope.launch {
            if (!smartSearchEnabled.value) {
                container.settingsStore.setSmartSearchEnabled(true)
            }
            if (!container.smartSearch.areModelsPresent()) {
                container.smartSearch.startModelDownloadIfNeeded()
                if (showToastMessage) showToast("Downloading AI model first…")
                return@launch
            }
            if (showToastMessage) showToast("Scanning full library for indexing…")
            // Paginate the ENTIRE library (photos AND videos via poster thumbnails) so older items are all indexed!
            val allItems = ArrayList<MediaItem>()
            val seen = HashSet<String>()
            var cursor: String? = null
            var pages = 0
            while (pages < 40) {
                pages++
                val res = runCatching { container.api.listMedia(cursor = cursor, limit = 250) }.getOrNull() ?: break
                for (it in res.items) {
                    smartSearchItemCache[it.id] = it
                    if ((!it.isVideo || it.hasThumb) && seen.add(it.id)) {
                        allItems.add(it)
                    }
                }
                val next = res.nextCursor
                if (next.isNullOrBlank() || res.items.isEmpty()) break
                cursor = next
            }
            if (allItems.isEmpty()) {
                allItems.addAll(smartSearchItemCache.values.filter { !it.isVideo || it.hasThumb })
            }
            container.smartSearch.indexLibrary(allItems)
        }
    }

    fun setMaxSearchIndexSizeMb(mb: Int) {
        viewModelScope.launch {
            container.settingsStore.setMaxSearchIndexSizeMb(mb)
            container.smartSearch.enforceIndexStorageLimit()
        }
    }

    fun rebuildSmartSearchIndex() {
        viewModelScope.launch {
            container.smartSearch.clearLocalIndexOnly()
            indexSmartSearchNow(showToastMessage = true)
        }
    }

    fun deleteSmartSearchModelAndIndex() {
        viewModelScope.launch {
            container.settingsStore.setSmartSearchEnabled(false)
            smartSearchJob?.cancel()
            _state.update { it.copy(smartSearchHits = emptyList()) }
            container.smartSearch.deleteModelAndIndex(alsoClearServer = true)
            showToast("Smart Search model and index deleted")
        }
    }

    fun recordRecentSearch(q: String) {
        viewModelScope.launch { container.settingsStore.recordRecentSearch(q) }
    }

    fun removeRecentSearch(q: String) {
        viewModelScope.launch { container.settingsStore.removeRecentSearch(q) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { container.settingsStore.clearRecentSearches() }
    }

    fun applyQuickSearchFilter(kind: String) {
        when (kind) {
            "favorites" -> {
                _state.update {
                    it.copy(
                        section = NavSection.FAVORITES,
                        selectedAlbumId = null,
                        typeFilter = "all",
                        encFilter = "all",
                    )
                }
                fetchMediaPage(null)
            }
            "photo" -> {
                _state.update {
                    it.copy(
                        section = NavSection.PHOTOS,
                        selectedAlbumId = null,
                        typeFilter = "photo",
                        encFilter = "all",
                    )
                }
                fetchMediaPage(null)
            }
            "video" -> {
                _state.update {
                    it.copy(
                        section = NavSection.PHOTOS,
                        selectedAlbumId = null,
                        typeFilter = "video",
                        encFilter = "all",
                    )
                }
                fetchMediaPage(null)
            }
            "encrypted" -> {
                _state.update {
                    it.copy(
                        section = NavSection.PHOTOS,
                        selectedAlbumId = null,
                        typeFilter = "all",
                        encFilter = "true",
                    )
                }
                fetchMediaPage(null)
            }
        }
    }

    fun setAlbumSortMode(mode: AlbumSortMode) {
        viewModelScope.launch { container.settingsStore.setAlbumSortMode(mode) }
    }

    fun setTypeFilter(type: String) {
        _state.update { it.copy(typeFilter = type) }
        fetchMediaPage(null)
    }

    fun setEncFilter(enc: String) {
        _state.update { it.copy(encFilter = enc) }
        fetchMediaPage(null)
    }

    fun setDateRange(from: String, to: String) {
        _state.update { it.copy(dateFrom = from, dateTo = to) }
        fetchMediaPage(null)
    }

    fun resetFilters() {
        _state.update { it.copy(typeFilter = "all", encFilter = "all", dateFrom = "", dateTo = "") }
        fetchMediaPage(null)
    }

    // --- Media Loading ---

    fun refreshLibrary() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            loadAlbums()
            refreshUserProfile()
            fetchMediaPageSuspend(null)
            loadMemories()
            _state.update { it.copy(refreshing = false) }
        }
    }

    // --- Memories ("On This Day") & Places (Map) ---

    fun loadMemories() {
        viewModelScope.launch {
            val today = LocalDate.now()
            try {
                val res = container.api.getMemories(
                    month = today.monthValue,
                    day = today.dayOfMonth,
                    year = today.year,
                )
                val nonEmpty = res.years.filter { it.items.isNotEmpty() }
                _state.update { it.copy(memories = nonEmpty) }
                if (container.vaultManager.isUnlocked()) {
                    val encItems = nonEmpty.flatMap { it.items }.filter { it.isEncrypted }
                    if (encItems.isNotEmpty()) {
                        container.vaultManager.warmDecryptedMetadata(encItems)
                    }
                }
            } catch (_: Exception) {
                // Graceful client-side fallback for older server builds
                val fallback = MemoriesHelper.buildMemoriesFromItems(_state.value.items, today)
                _state.update { it.copy(memories = fallback) }
            }
        }
    }

    fun loadPlaces() {
        viewModelScope.launch {
            _state.update { it.copy(placesLoading = true) }
            try {
                val items = container.api.getPlacesMedia()
                _state.update { it.copy(placesItems = items, placesLoading = false) }
                if (container.vaultManager.isUnlocked()) {
                    val encItems = items.filter { it.isEncrypted }
                    if (encItems.isNotEmpty()) {
                        container.vaultManager.warmDecryptedMetadata(encItems)
                    }
                }
            } catch (_: Exception) {
                // Fallback to currently loaded library items if server doesn't support /api/media/places yet
                _state.update { it.copy(placesItems = it.items, placesLoading = false) }
            }
        }
    }

    fun loadMoreMedia() {
        val cursor = _state.value.nextCursor ?: return
        if (_state.value.loadingMedia) return
        fetchMediaPage(cursor)
    }

    private fun fetchMediaPage(cursor: String?, debounceMs: Long = 0L) {
        mediaFetchJob?.cancel()
        mediaFetchJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            fetchMediaPageSuspend(cursor)
        }
    }

    private suspend fun fetchMediaPageSuspend(cursor: String?) {
        val s = _state.value
        val isGallery = s.section == NavSection.PHOTOS ||
            s.section == NavSection.RECENT ||
            s.section == NavSection.FAVORITES ||
            s.section == NavSection.SEARCH ||
            s.section == NavSection.TRASH ||
            (s.section == NavSection.ALBUMS && (s.selectedAlbumId != null || s.activeSmartAlbum != null))
        if (!isGallery) return

        val isFavoritesQuery = s.section == NavSection.FAVORITES ||
            (s.section == NavSection.ALBUMS && s.activeSmartAlbum == SmartAlbumKind.FAVORITES)
        val isRecentUploadsQuery = s.section == NavSection.RECENT ||
            (s.section == NavSection.ALBUMS && s.activeSmartAlbum == SmartAlbumKind.RECENTLY_UPLOADED)

        _state.update { it.copy(loadingMedia = true) }
        try {
            val res = container.api.listMedia(
                cursor = cursor,
                limit = 120,
                type = s.typeFilter.takeIf { it != "all" },
                encrypted = s.encFilter.takeIf { it != "all" },
                favorite = isFavoritesQuery,
                trash = s.section == NavSection.TRASH,
                albumId = if (s.section == NavSection.ALBUMS && s.activeSmartAlbum == null) s.selectedAlbumId else null,
                query = s.searchQuery.trim().takeIf { it.isNotEmpty() },
                from = s.dateFrom.takeIf { it.isNotBlank() }?.let { "${it}T00:00:00.000Z" },
                to = s.dateTo.takeIf { it.isNotBlank() }?.let { "${it}T23:59:59.999Z" },
                sort = if (isRecentUploadsQuery) "uploaded" else null,
            )
            val curAfter = _state.value
            if (curAfter.section != s.section || curAfter.selectedAlbumId != s.selectedAlbumId) {
                return
            }
            _state.update { cur ->
                cur.copy(
                    items = if (cursor != null) cur.items + res.items else res.items,
                    nextCursor = res.nextCursor,
                    totalCount = res.totalCount,
                    loadingMedia = false,
                    serverUnreachable = false,
                )
            }
            // Batch-warm encrypted metadata for client-side search filtering with a single UI update
            if (s.searchQuery.isNotBlank() && container.vaultManager.isUnlocked()) {
                val encItems = res.items.filter { it.isEncrypted }
                if (encItems.isNotEmpty()) {
                    viewModelScope.launch { container.vaultManager.warmDecryptedMetadata(encItems) }
                }
            }
            res.items.forEach { smartSearchItemCache[it.id] = it }
            if (cursor == null && s.searchQuery.isBlank() && smartSearchEnabled.value && s.section != NavSection.TRASH) {
                if (container.smartSearch.areModelsPresent()) {
                    container.smartSearch.indexLibrary(res.items)
                } else {
                    container.smartSearch.startModelDownloadIfNeeded()
                }
            }
            container.diagnostics.log(
                "Media",
                "Loaded ${res.items.size} items (section=${s.section.name}, total=${res.totalCount})",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            container.diagnostics.log("Media", "Load error: ${e.message ?: e::class.simpleName}")
            val isUnreachable = (e is ApiException && e.status >= 500) || (e is IOException && e !is ApiException)
            _state.update {
                it.copy(
                    loadingMedia = false,
                    serverUnreachable = if (isUnreachable) true else it.serverUnreachable,
                )
            }
            if (!isUnreachable || _state.value.isOnline) {
                showToast(e.message ?: "Failed to load media")
            }
        }
    }

    // --- Selection & Media Actions ---

    fun toggleSelect(mediaId: String) {
        _state.update { cur ->
            val next = if (mediaId in cur.selectedIds) cur.selectedIds - mediaId else cur.selectedIds + mediaId
            cur.copy(selectedIds = next)
        }
    }

    fun setSelectedIds(ids: Set<String>) {
        _state.update { it.copy(selectedIds = ids) }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedIds = emptySet()) }
    }

    fun openLightbox(index: Int) {
        _state.update { it.copy(lightboxIndex = index, customLightboxItems = null) }
        container.vaultManager.touchActivity()
    }

    fun openCustomLightbox(items: List<MediaItem>, index: Int) {
        if (items.isEmpty()) return
        _state.update {
            it.copy(
                customLightboxItems = items,
                lightboxIndex = index.coerceIn(0, items.lastIndex),
            )
        }
        container.vaultManager.touchActivity()
    }

    fun closeLightbox() {
        _state.update { it.copy(lightboxIndex = null, customLightboxItems = null) }
    }

    // --- In-App Photo Editor ---

    fun openPhotoEditor(item: MediaItem) {
        if (item.isVideo) return
        _state.update { it.copy(editingMedia = item) }
        container.vaultManager.touchActivity()
    }

    fun closePhotoEditor() {
        _state.update { it.copy(editingMedia = null) }
    }

    fun saveEditedPhotoToDevice(filename: String, editedFile: File) {
        viewModelScope.launch {
            try {
                val saved = container.mediaDownloader.saveLocalFileToDownloads(
                    sourceFile = editedFile,
                    filename = filename,
                    mimeType = "image/jpeg",
                )
                showToast("Saved $saved to Downloads/Piks")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to save edited photo")
            }
        }
    }

    fun uploadEditedPhotoCopy(sourceItem: MediaItem, editedFile: File) {
        viewModelScope.launch {
            val user = _state.value.user
            val bk = container.settingsStore.getBackupSettings()
            val shouldEncrypt = sourceItem.isEncrypted || (user?.encryptByDefault == true)
            if (shouldEncrypt && !container.vaultManager.isUnlocked()) {
                showToast("Unlock your Vault to save an encrypted copy")
                return@launch
            }
            val uri = android.net.Uri.fromFile(editedFile)
            val count = container.uploadScheduler.enqueueManualUris(
                uris = listOf(uri),
                encrypt = shouldEncrypt,
                uploadQuality = bk.uploadQuality,
                storageSaverTarget = bk.storageSaverTarget,
                albumId = _state.value.selectedAlbumId,
                origin = UploadOrigin.MANUAL,
                copyToCache = true,
            )
            if (count > 0) {
                showToast("Uploading edited copy to Piks…")
            } else {
                showToast("Could not queue edited copy")
            }
        }
    }

    fun toggleFavorite(item: MediaItem) {
        val nextFav = !item.isFavorite
        _state.update { cur ->
            val updated = cur.items.map { if (it.id == item.id) it.copy(isFavorite = nextFav) else it }
            val updatedCustom = cur.customLightboxItems?.map {
                if (it.id == item.id) it.copy(isFavorite = nextFav) else it
            }
            val updatedMemories = cur.memories.map { group ->
                group.copy(items = group.items.map { if (it.id == item.id) it.copy(isFavorite = nextFav) else it })
            }
            val updatedPlaces = cur.placesItems.map {
                if (it.id == item.id) it.copy(isFavorite = nextFav) else it
            }
            cur.copy(
                items = if (cur.section == NavSection.FAVORITES && !nextFav) {
                    updated.filterNot { it.id == item.id }
                } else {
                    updated
                },
                customLightboxItems = updatedCustom,
                memories = updatedMemories,
                placesItems = updatedPlaces,
            )
        }
        viewModelScope.launch {
            try {
                container.api.updateMedia(item.id, isFavorite = nextFav)
                showToast(if (nextFav) "Added to Favorites" else "Removed from Favorites")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update favorite")
                fetchMediaPage(null)
            }
        }
    }

    fun updateMediaTags(item: MediaItem, newTags: List<String>) {
        viewModelScope.launch {
            try {
                val previousLower = if (item.isEncrypted) {
                    container.vaultManager.getCachedMetadata(item.id)?.tags.orEmpty().map { it.lowercase() }.toSet()
                } else {
                    item.tags.map { it.lowercase() }.toSet()
                }
                val addedTags = newTags.filter { it.lowercase() !in previousLower }
                if (addedTags.isNotEmpty()) {
                    container.settingsStore.recordRecentTags(addedTags)
                }

                if (item.isEncrypted) {
                    val fileKey = container.vaultManager.unwrapItemFileKey(item)
                        ?: throw IllegalStateException("Unlock vault to edit encrypted tags")
                    try {
                        val existing = container.vaultManager.getDecryptedMetadata(item)
                            ?: EncryptedMediaMetadata(
                                filename = "encrypted",
                                mimeType = "application/octet-stream",
                                originalSize = item.sizeBytes,
                            )
                        val updatedMeta = existing.copy(tags = newTags)
                        val (encMeta, metaIv) = PiksCryptoEngine.encryptMetadata(fileKey, updatedMeta)
                        val updatedItem = container.api.updateMedia(
                            id = item.id,
                            encryptedMetadataB64 = encMeta,
                            metadataIvB64 = metaIv,
                        )
                        container.vaultManager.putCachedMetadata(item.id, updatedMeta)
                        replaceItem(updatedItem)
                    } finally {
                        fileKey.fill(0)
                    }
                } else {
                    // Optimistically update in-memory item so UI responds immediately
                    replaceItem(item.copy(tags = newTags))
                    val updatedItem = container.api.updateMedia(id = item.id, tags = newTags)
                    replaceItem(updatedItem)
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update tags")
            }
        }
    }

    fun bulkAddTag(ids: List<String>, rawTag: String) {
        val tag = rawTag.trim().removePrefix("#").trim()
        if (ids.isEmpty() || tag.isEmpty()) return
        viewModelScope.launch {
            container.settingsStore.recordRecentTags(listOf(tag))
            val targetItems = _state.value.items.filter { it.id in ids }
            var updatedCount = 0
            var skippedLocked = 0
            for (item in targetItems) {
                try {
                    if (item.isEncrypted) {
                        val fileKey = container.vaultManager.unwrapItemFileKey(item)
                        if (fileKey == null) {
                            skippedLocked++
                            continue
                        }
                        try {
                            val existing = container.vaultManager.getDecryptedMetadata(item)
                                ?: EncryptedMediaMetadata(
                                    filename = "encrypted",
                                    mimeType = "application/octet-stream",
                                    originalSize = item.sizeBytes,
                                )
                            if (existing.tags.any { it.equals(tag, ignoreCase = true) }) {
                                updatedCount++
                                continue
                            }
                            val nextTags = existing.tags + tag
                            val updatedMeta = existing.copy(tags = nextTags)
                            val (encMeta, metaIv) = PiksCryptoEngine.encryptMetadata(fileKey, updatedMeta)
                            val updatedItem = container.api.updateMedia(
                                id = item.id,
                                encryptedMetadataB64 = encMeta,
                                metadataIvB64 = metaIv,
                            )
                            container.vaultManager.putCachedMetadata(item.id, updatedMeta)
                            replaceItem(updatedItem)
                            updatedCount++
                        } finally {
                            fileKey.fill(0)
                        }
                    } else {
                        if (item.tags.any { it.equals(tag, ignoreCase = true) }) {
                            updatedCount++
                            continue
                        }
                        val nextTags = item.tags + tag
                        replaceItem(item.copy(tags = nextTags))
                        val updatedItem = container.api.updateMedia(id = item.id, tags = nextTags)
                        replaceItem(updatedItem)
                        updatedCount++
                    }
                } catch (_: Exception) {
                }
            }
            if (skippedLocked > 0) {
                showToast("Tagged $updatedCount items ($skippedLocked locked skipped)")
            } else if (updatedCount > 0) {
                showToast("Added #$tag to $updatedCount ${if (updatedCount == 1) "item" else "items"}")
            }
        }
    }

    private fun replaceItem(updated: MediaItem) {
        _state.update { cur ->
            cur.copy(
                items = cur.items.map { if (it.id == updated.id) updated else it },
                customLightboxItems = cur.customLightboxItems?.map { if (it.id == updated.id) updated else it },
                placesItems = cur.placesItems.map { if (it.id == updated.id) updated else it },
                memories = cur.memories.map { g ->
                    if (g.items.any { it.id == updated.id }) {
                        g.copy(items = g.items.map { if (it.id == updated.id) updated else it })
                    } else {
                        g
                    }
                },
            )
        }
    }

    private val downloadSemaphore = Semaphore(3)
    private val downloadJobs = ConcurrentHashMap<String, Job>()
    private val downloadWaveSaved = AtomicInteger(0)
    private val downloadWaveFailed = AtomicInteger(0)
    @Volatile
    private var downloadWaveLastSavedName: String? = null

    fun downloadItem(item: MediaItem) {
        enqueueDownloads(listOf(item))
    }

    fun enqueueDownloads(targetItems: List<MediaItem>) {
        if (targetItems.isEmpty()) return
        val unlocked = container.vaultManager.isUnlocked()
        val downloadable = targetItems.filter { item ->
            if (!item.isEncrypted || unlocked) {
                true
            } else {
                val key = container.vaultManager.unwrapItemFileKey(item)
                if (key != null) {
                    key.fill(0)
                    true
                } else {
                    false
                }
            }
        }
        val skippedLocked = targetItems.size - downloadable.size
        if (downloadable.isEmpty()) {
            showToast("Unlock your Vault to download encrypted items")
            openVaultUnlock()
            return
        }

        if (_state.value.downloadQueue.none { it.status.isActive }) {
            downloadWaveSaved.set(0)
            downloadWaveFailed.set(0)
            downloadWaveLastSavedName = null
        }

        val created = downloadable.map { item ->
            val name = if (item.isEncrypted) {
                container.vaultManager.getCachedMetadata(item.id)?.filename
                    ?: "Encrypted ${if (item.isVideo) "video" else "photo"}"
            } else {
                item.filename ?: "piks_${item.id.take(8)}"
            }
            DownloadTaskItem(
                item = item,
                displayName = name,
                fileSize = item.sizeBytes,
            )
        }

        _state.update { cur ->
            cur.copy(downloadQueue = created + cur.downloadQueue)
        }

        if (created.size == 1) {
            showToast("Downloading ${created[0].displayName}…")
        } else {
            val suffix = if (skippedLocked > 0) " ($skippedLocked locked skipped)" else ""
            showToast("Queued ${created.size} downloads$suffix")
        }

        created.forEach { entry ->
            launchDownloadWorker(entry.id, entry.item, entry.displayName)
        }
    }

    private fun launchDownloadWorker(taskId: String, item: MediaItem, displayName: String) {
        downloadJobs.remove(taskId)?.cancel()
        val job = viewModelScope.launch {
            try {
                downloadSemaphore.withPermit {
                    updateDownloadTask(taskId, DownloadTaskStatus.DOWNLOADING, "Starting…", 0)
                    val savedName = container.mediaDownloader.downloadToDevice(item) { stage, pct ->
                        val lower = stage.lowercase()
                        val nextStatus = when {
                            lower.contains("decrypt") -> DownloadTaskStatus.DECRYPTING
                            lower.contains("sav") -> DownloadTaskStatus.SAVING
                            else -> DownloadTaskStatus.DOWNLOADING
                        }
                        val clamped = pct?.coerceIn(0, 99)
                        updateDownloadTask(taskId, nextStatus, stage, clamped)
                        _state.update { cur ->
                            cur.copy(activeDownload = DownloadProgressState(item.id, stage, pct))
                        }
                    }
                    updateDownloadTask(taskId, DownloadTaskStatus.COMPLETED, "Saved to Downloads/Piks", 100)
                    downloadWaveSaved.incrementAndGet()
                    downloadWaveLastSavedName = savedName.ifBlank { displayName }
                }
            } catch (_: CancellationException) {
                updateDownloadTask(taskId, DownloadTaskStatus.CANCELLED, "Cancelled", null)
            } catch (e: Exception) {
                updateDownloadTask(
                    taskId,
                    DownloadTaskStatus.FAILED,
                    "Failed",
                    null,
                    errorMessage = e.message ?: "Download failed",
                )
                downloadWaveFailed.incrementAndGet()
            } finally {
                downloadJobs.remove(taskId)
                _state.update { cur ->
                    if (cur.activeDownload?.mediaId == item.id) cur.copy(activeDownload = null) else cur
                }
                checkDownloadWaveCompleted()
            }
        }
        downloadJobs[taskId] = job
    }

    private fun updateDownloadTask(
        taskId: String,
        status: DownloadTaskStatus,
        stage: String,
        progress: Int?,
        errorMessage: String? = null,
    ) {
        _state.update { cur ->
            val idx = cur.downloadQueue.indexOfFirst { it.id == taskId }
            if (idx < 0) return@update cur
            val existing = cur.downloadQueue[idx]
            if (existing.status == DownloadTaskStatus.CANCELLED && status != DownloadTaskStatus.QUEUED) {
                return@update cur
            }
            val nextProg = progress ?: existing.progress
            if (existing.status == status &&
                existing.stage == stage &&
                kotlin.math.abs(existing.progress - nextProg) < 2 &&
                nextProg < 100 &&
                errorMessage == null
            ) {
                return@update cur
            }
            val updated = cur.downloadQueue.toMutableList()
            updated[idx] = existing.copy(
                status = status,
                stage = stage,
                progress = nextProg,
                errorMessage = errorMessage,
            )
            cur.copy(downloadQueue = updated)
        }
    }

    private fun checkDownloadWaveCompleted() {
        if (_state.value.downloadQueue.any { it.status.isActive }) return
        val saved = downloadWaveSaved.getAndSet(0)
        val failed = downloadWaveFailed.getAndSet(0)
        val singleName = if (saved == 1 && failed == 0) downloadWaveLastSavedName else null
        downloadWaveLastSavedName = null
        if (saved > 0 || failed > 0) {
            UploadNotifications.notifyDownloadSummary(
                context = container.appContext,
                saved = saved,
                failed = failed,
                singleFilename = singleName,
            )
            when {
                saved > 0 && failed > 0 -> showToast("Saved $saved to Downloads/Piks ($failed failed)")
                saved == 1 && !singleName.isNullOrBlank() -> showToast("Saved $singleName to Downloads/Piks")
                saved > 0 -> showToast("Saved $saved items to Downloads/Piks")
                else -> showToast("$failed download${if (failed == 1) "" else "s"} failed")
            }
        }
    }

    fun cancelDownloadTask(taskId: String) {
        downloadJobs.remove(taskId)?.cancel()
        updateDownloadTask(taskId, DownloadTaskStatus.CANCELLED, "Cancelled", null)
    }

    fun retryDownloadTask(taskId: String) {
        val target = _state.value.downloadQueue.firstOrNull { it.id == taskId } ?: return
        _state.update { cur ->
            cur.copy(
                downloadQueue = cur.downloadQueue.map {
                    if (it.id == taskId) {
                        it.copy(status = DownloadTaskStatus.QUEUED, stage = "Queued", progress = 0, errorMessage = null)
                    } else {
                        it
                    }
                },
            )
        }
        launchDownloadWorker(target.id, target.item, target.displayName)
    }

    fun retryFailedDownloads() {
        val ids = _state.value.downloadQueue
            .filter { it.status == DownloadTaskStatus.FAILED || it.status == DownloadTaskStatus.CANCELLED }
            .map { it.id }
        ids.forEach(::retryDownloadTask)
    }

    fun clearCompletedDownloads() {
        _state.update { cur ->
            cur.copy(downloadQueue = cur.downloadQueue.filterNot { it.status.isFinished })
        }
    }

    fun deleteItem(item: MediaItem, permanent: Boolean) {
        val unlocked = container.vaultManager.isUnlocked()
        if (item.isEncrypted && !unlocked) {
            _state.update {
                it.copy(
                    passwordPrompt = PasswordPromptRequest(
                        title = if (permanent) "Permanently delete encrypted item?" else "Move encrypted item to Trash?",
                        description = if (permanent) {
                            "This permanently erases the encrypted file from storage and cannot be undone. Enter your account password to authorize."
                        } else {
                            "This item is protected by zero-knowledge encryption. Enter your account password to move it to Trash."
                        },
                        confirmLabel = if (permanent) "Delete forever" else "Move to Trash",
                        onVerify = { pw ->
                            container.api.deleteMedia(item.id, permanent, pw)
                            onItemRemoved(item.id, permanent)
                        },
                    ),
                    passwordPromptError = null,
                )
            }
            return
        }

        viewModelScope.launch {
            try {
                container.api.deleteMedia(item.id, permanent, vaultUnlocked = unlocked)
                onItemRemoved(item.id, permanent)
            } catch (e: Exception) {
                showToast(e.message ?: "Delete failed")
            }
        }
    }

    private fun animateAndApplyRemoval(ids: Set<String>, apply: () -> Unit) {
        if (ids.isEmpty()) {
            apply()
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(deletingIds = it.deletingIds + ids) }
            delay(215L)
            apply()
            _state.update { it.copy(deletingIds = it.deletingIds - ids) }
        }
    }

    private fun onItemRemoved(id: String, permanent: Boolean) {
        val prevItems = _state.value.items
        val prevTotal = _state.value.totalCount
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { container.database.backedUpMediaDao().deleteByServerMediaIds(listOf(id)) }
        }
        animateAndApplyRemoval(setOf(id)) {
            _state.update { cur ->
                val nextList = cur.items.filterNot { it.id == id }
                val nextCustom = cur.customLightboxItems?.filterNot { it.id == id }
                val activeList = nextCustom ?: nextList
                val nextLb = cur.lightboxIndex?.let { idx ->
                    if (activeList.isEmpty()) null else idx.coerceAtMost(activeList.lastIndex)
                }
                cur.copy(
                    items = nextList,
                    customLightboxItems = nextCustom?.takeIf { it.isNotEmpty() },
                    memories = cur.memories.mapNotNull { g ->
                        val filtered = g.items.filterNot { it.id == id }
                        if (filtered.isEmpty()) null else g.copy(items = filtered)
                    },
                    placesItems = cur.placesItems.filterNot { it.id == id },
                    lightboxIndex = nextLb,
                    totalCount = maxOf(0, cur.totalCount - 1),
                )
            }
        }
        if (permanent) {
            showToast("Permanently deleted")
        } else {
            showUndoToast(
                message = "Moved to Trash",
                durationMs = 5000L,
                onUndo = { undoTrash(listOf(id), prevItems, prevTotal) },
            )
        }
        refreshUserProfile()
        viewModelScope.launch { loadAlbums() }
    }

    fun restoreItem(item: MediaItem) {
        viewModelScope.launch {
            try {
                container.api.bulkMediaAction(listOf(item.id), "restore")
                _state.update { cur ->
                    cur.copy(
                        items = cur.items.filterNot { it.id == item.id },
                        lightboxIndex = null,
                    )
                }
                showToast("Restored to library")
                loadAlbums()
            } catch (e: Exception) {
                showToast(e.message ?: "Restore failed")
            }
        }
    }

    fun runBulkAction(action: String) {
        val ids = _state.value.selectedIds.toList()
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val encCount = _state.value.items.count { it.id in idSet && it.isEncrypted }
        val isDelete = action == "trash" || action == "delete_permanent"
        val unlocked = container.vaultManager.isUnlocked()

        fun applyOptimistic(cur: MainUiState): MainUiState {
            val nextItems = when (action) {
                "favorite" -> cur.items.map { if (it.id in idSet) it.copy(isFavorite = true) else it }
                "unfavorite" -> {
                    val updated = cur.items.map { if (it.id in idSet) it.copy(isFavorite = false) else it }
                    if (cur.section == NavSection.FAVORITES) updated.filterNot { it.id in idSet } else updated
                }
                "trash", "restore", "delete_permanent" -> cur.items.filterNot { it.id in idSet }
                else -> cur.items
            }
            val removed = (cur.items.size - nextItems.size).coerceAtLeast(0)
            return cur.copy(
                items = nextItems,
                totalCount = (cur.totalCount - removed).coerceAtLeast(0),
                selectedIds = emptySet(),
            )
        }

        fun toastLabel(): String = when (action) {
            "favorite" -> "Added ${ids.size} to Favorites"
            "unfavorite" -> "Removed ${ids.size} from Favorites"
            "trash" -> "Moved ${ids.size} to Trash"
            "restore" -> "Restored ${ids.size} items"
            "delete_permanent" -> "Deleted ${ids.size} items forever"
            else -> "Updated ${ids.size} items"
        }

        if (isDelete && encCount > 0 && !unlocked) {
            val prevItems = _state.value.items
            val prevTotal = _state.value.totalCount
            _state.update {
                it.copy(
                    passwordPrompt = PasswordPromptRequest(
                        title = if (action == "delete_permanent") "Permanently delete ${ids.size} items?" else "Move ${ids.size} items to Trash?",
                        description = "$encCount encrypted item(s) included. Enter your account password to authorize.",
                        confirmLabel = if (action == "delete_permanent") "Delete forever" else "Move to Trash",
                        onVerify = { pw ->
                            container.api.bulkMediaAction(ids, action, pw)
                            if (isDelete) {
                                withContext(Dispatchers.IO) {
                                    runCatching { container.database.backedUpMediaDao().deleteByServerMediaIds(ids) }
                                }
                            }
                            animateAndApplyRemoval(idSet) {
                                _state.update(::applyOptimistic)
                            }
                            if (action == "trash") {
                                showUndoToast(
                                    message = toastLabel(),
                                    durationMs = 5000L,
                                    onUndo = { undoTrash(ids, prevItems, prevTotal) },
                                )
                            } else {
                                showToast(toastLabel())
                            }
                            viewModelScope.launch {
                                loadAlbums()
                                refreshUserProfile()
                            }
                        },
                    ),
                    passwordPromptError = null,
                )
            }
            return
        }

        // Optimistic UI response with bubble-shrink disappear animation for removals
        val prevItems = _state.value.items
        val prevTotal = _state.value.totalCount
        val removesFromGrid = action == "trash" || action == "restore" || action == "delete_permanent" ||
            (action == "unfavorite" && _state.value.section == NavSection.FAVORITES)
        if (removesFromGrid) {
            _state.update { it.copy(selectedIds = emptySet()) }
            animateAndApplyRemoval(idSet) {
                _state.update(::applyOptimistic)
            }
        } else {
            _state.update(::applyOptimistic)
        }
        if (action == "trash") {
            showUndoToast(
                message = toastLabel(),
                durationMs = 5000L,
                onUndo = { undoTrash(ids, prevItems, prevTotal) },
            )
        } else {
            showToast(toastLabel())
        }

        viewModelScope.launch {
            try {
                container.api.bulkMediaAction(ids, action, vaultUnlocked = unlocked)
                if (isDelete) {
                    withContext(Dispatchers.IO) {
                        runCatching { container.database.backedUpMediaDao().deleteByServerMediaIds(ids) }
                    }
                }
                if (action == "trash" || action == "restore" || action == "delete_permanent") {
                    loadAlbums()
                    refreshUserProfile()
                }
            } catch (e: Exception) {
                _state.update { it.copy(items = prevItems, totalCount = prevTotal) }
                showToast(e.message ?: "Action failed")
            }
        }
    }

    fun checkEmptyTrashStatus() {
        viewModelScope.launch {
            try {
                val job = container.api.getEmptyTrashStatus()
                if (job != null && job.isRunning) {
                    _state.update { it.copy(emptyTrashJob = job) }
                    startEmptyTrashPolling()
                }
            } catch (_: Exception) {
                // Older server or offline — ignore silently
            }
        }
    }

    private fun startEmptyTrashPolling() {
        emptyTrashPollJob?.cancel()
        emptyTrashPollJob = viewModelScope.launch {
            while (true) {
                delay(600L)
                try {
                    val job = container.api.getEmptyTrashStatus()
                    if (job == null) {
                        _state.update { it.copy(emptyTrashJob = null) }
                        refreshLibrary()
                        break
                    }
                    _state.update { it.copy(emptyTrashJob = job) }
                    if (!job.isRunning) {
                        if (job.status == "completed") {
                            val freedPart = if (job.freedBytes > 0L) " · Freed ${FormatUtils.formatBytes(job.freedBytes)}" else ""
                            showToast(
                                if (job.failed > 0) {
                                    "Deleted ${job.deleted} of ${job.total} items (${job.failed} failed)"
                                } else {
                                    "Deleted ${job.deleted} ${if (job.deleted == 1) "item" else "items"} permanently$freedPart"
                                },
                            )
                        } else {
                            showToast(job.error ?: "Failed to empty trash")
                        }
                        _state.update { it.copy(emptyTrashJob = null) }
                        refreshLibrary()
                        break
                    }
                } catch (_: Exception) {
                    // Transient network error; retry on next tick
                }
            }
        }
    }

    private fun animateTrashEmptyClear(onDone: () -> Unit) {
        val trashIds = if (_state.value.section == NavSection.TRASH) {
            _state.value.items.map { it.id }.toSet()
        } else {
            emptySet()
        }
        if (trashIds.isEmpty()) {
            onDone()
            return
        }
        animateAndApplyRemoval(trashIds) {
            _state.update { cur ->
                if (cur.section == NavSection.TRASH) {
                    cur.copy(items = emptyList(), totalCount = 0, nextCursor = null, selectedIds = emptySet())
                } else {
                    cur
                }
            }
            onDone()
        }
    }

    private fun handleStartedEmptyTrashJob(job: EmptyTrashJobStatus) {
        if (job.isRunning) {
            _state.update { it.copy(emptyTrashJob = job) }
            animateTrashEmptyClear {
                startEmptyTrashPolling()
            }
        } else {
            val freedPart = if (job.freedBytes > 0L) " · Freed ${FormatUtils.formatBytes(job.freedBytes)}" else ""
            showToast("Deleted ${job.deleted} ${if (job.deleted == 1) "item" else "items"} permanently$freedPart")
            _state.update { it.copy(emptyTrashJob = null) }
            animateTrashEmptyClear {
                refreshLibrary()
            }
        }
    }

    fun emptyTrash() {
        if (_state.value.emptyTrashJob?.isRunning == true) return
        val hasEnc = _state.value.items.any { it.isEncrypted }
        val unlocked = container.vaultManager.isUnlocked()
        if (hasEnc && !unlocked) {
            promptEmptyTrashWithPassword()
            return
        }
        viewModelScope.launch {
            try {
                val job = container.api.startEmptyTrash(vaultUnlocked = unlocked)
                handleStartedEmptyTrashJob(job)
            } catch (e: ApiException) {
                if (e.code == "PASSWORD_REQUIRED") {
                    promptEmptyTrashWithPassword()
                } else if (e.status == 404) {
                    // Fallback for older servers without /trash/empty/start
                    try {
                        val res = container.api.emptyTrash(vaultUnlocked = unlocked)
                        showToast("Deleted ${res.deleted} items permanently")
                        refreshLibrary()
                    } catch (legacyErr: Exception) {
                        showToast(legacyErr.message ?: "Failed to empty trash")
                    }
                } else {
                    showToast(e.message)
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to empty trash")
            }
        }
    }

    private fun promptEmptyTrashWithPassword() {
        val count = _state.value.user?.trashCount?.takeIf { it > 0 } ?: _state.value.totalCount
        val bytes = _state.value.user?.trashSizeBytes ?: 0L
        val summary = if (count > 0) {
            "$count ${if (count == 1) "item" else "items"}" +
                if (bytes > 0L) " (${FormatUtils.formatBytes(bytes)})" else ""
        } else {
            "all trashed items"
        }
        _state.update {
            it.copy(
                passwordPrompt = PasswordPromptRequest(
                    title = "Empty Trash?",
                    description = "Trash contains encrypted items. Enter your account password to permanently erase $summary.",
                    confirmLabel = "Empty Trash",
                    onVerify = { pw ->
                        try {
                            val job = container.api.startEmptyTrash(password = pw)
                            handleStartedEmptyTrashJob(job)
                        } catch (e: ApiException) {
                            if (e.status == 404) {
                                val res = container.api.emptyTrash(pw)
                                showToast("Deleted ${res.deleted} items permanently")
                                refreshLibrary()
                            } else {
                                throw e
                            }
                        }
                    },
                ),
                passwordPromptError = null,
            )
        }
    }

    fun bulkDownloadItems(ids: List<String>) {
        if (ids.isEmpty()) return
        val selected = _state.value.items.filter { it.id in ids }
        _state.update { it.copy(selectedIds = emptySet()) }
        enqueueDownloads(selected)
    }

    fun bulkShareItems(ids: List<String>, onPrepared: (List<PreparedShareFile>) -> Unit) {
        if (ids.isEmpty() || _state.value.bulkTransferProgress != null) return
        val unlocked = container.vaultManager.isUnlocked()
        val itemsById = _state.value.items.associateBy { it.id }
        val selected = ids.mapNotNull { id ->
            itemsById[id] ?: _state.value.smartSearchExtraItems[id] ?: smartSearchItemCache[id]
        }
        val shareable = selected.filter { !it.isEncrypted || unlocked }.take(30)
        val skippedLocked = selected.count { it.isEncrypted && !unlocked }
        if (shareable.isEmpty()) {
            showToast("Unlock your Vault to share encrypted items")
            openVaultUnlock()
            return
        }
        if (selected.size > 30) {
            showToast("Sharing first 30 selected items")
        }
        _state.update { it.copy(selectedIds = emptySet()) }
        viewModelScope.launch {
            val prepared = mutableListOf<PreparedShareFile>()
            try {
                shareable.forEachIndexed { idx, item ->
                    val name = if (item.isEncrypted) {
                        container.vaultManager.getCachedMetadata(item.id)?.filename ?: "Encrypted item"
                    } else {
                        item.filename ?: "Media item"
                    }
                    _state.update {
                        it.copy(
                            bulkTransferProgress = BulkTransferProgress(
                                label = "Preparing ${shareable.size} ${if (shareable.size == 1) "item" else "items"} to share",
                                processed = idx,
                                total = shareable.size,
                                currentFileName = name,
                                isShare = true,
                            ),
                        )
                    }
                    try {
                        prepared += container.mediaDownloader.prepareShareFile(item)
                    } catch (_: Exception) {
                    }
                }
            } finally {
                _state.update { it.copy(bulkTransferProgress = null) }
            }
            if (prepared.isNotEmpty()) {
                if (skippedLocked > 0) {
                    showToast("Skipped $skippedLocked locked items")
                }
                onPrepared(prepared)
            } else {
                showToast("Unable to prepare selected items for sharing")
            }
        }
    }

    fun submitPasswordPrompt(password: String) {
        val prompt = _state.value.passwordPrompt ?: return
        viewModelScope.launch {
            _state.update { it.copy(passwordPromptSubmitting = true, passwordPromptError = null) }
            try {
                prompt.onVerify(password)
                _state.update {
                    it.copy(
                        passwordPrompt = null,
                        passwordPromptSubmitting = false,
                        passwordPromptError = null,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        passwordPromptSubmitting = false,
                        passwordPromptError = e.message ?: "Incorrect password",
                    )
                }
            }
        }
    }

    fun dismissPasswordPrompt() {
        _state.update { it.copy(passwordPrompt = null, passwordPromptError = null, passwordPromptSubmitting = false) }
    }

    // --- Albums ---

    fun refreshAlbums() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            loadAlbums()
            _state.update { it.copy(refreshing = false) }
        }
    }

    suspend fun loadAlbums() {
        try {
            val res = container.api.listAlbumsWithShared()
            val recentSummary = runCatching { container.api.listMedia(limit = 1, sort = "uploaded") }.getOrNull()
            val favSummary = runCatching { container.api.listMedia(limit = 1, favorite = true) }.getOrNull()
            _state.update {
                it.copy(
                    albums = res.albums,
                    sharedAlbums = res.sharedAlbums,
                    recentlyUploadedCover = recentSummary?.items?.firstOrNull() ?: it.recentlyUploadedCover,
                    recentlyUploadedCount = recentSummary?.totalCount ?: it.recentlyUploadedCount,
                    favoritesCover = favSummary?.items?.firstOrNull(),
                    favoritesCount = favSummary?.totalCount ?: it.favoritesCount,
                )
            }
            if (container.vaultManager.isUnlocked()) {
                resolveAllAlbumShareKeys(res.albums + res.sharedAlbums)
                autoSyncSharedAlbumKeys(res.albums)
            }
        } catch (_: Exception) {
        }
    }

    private fun autoSyncSharedAlbumKeys(ownedAlbums: List<AlbumSummary> = _state.value.albums) {
        if (!container.vaultManager.isUnlocked()) return
        val pending = ownedAlbums.filter { it.needsKeySync && autoSyncingAlbumIds.add(it.id) }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            var anySynced = false
            for (album in pending) {
                try {
                    val synced = ensureAskAndWrapAlbumItems(album.id, rotate = false, reloadAfter = false)
                    if (synced != null) {
                        synced.first.fill(0)
                        anySynced = true
                    }
                } catch (_: Exception) {
                    // non-fatal background sync
                } finally {
                    autoSyncingAlbumIds.remove(album.id)
                }
            }
            if (anySynced) {
                loadAlbums()
            }
        }
    }

    private fun resolveAllAlbumShareKeys(allAlbums: List<AlbumSummary> = _state.value.albums + _state.value.sharedAlbums) {
        if (!container.vaultManager.isUnlocked()) return
        val withAsk = allAlbums.filter { !it.ownerWrappedAskB64.isNullOrBlank() || it.recipientWrappedAsk != null }
        if (withAsk.isEmpty()) return
        viewModelScope.launch {
            withAsk.forEach { album ->
                container.vaultManager.resolveAlbumShareKey(album)
            }
        }
    }

    fun leaveSharedAlbum(albumId: String) {
        viewModelScope.launch {
            try {
                container.api.leaveSharedAlbum(albumId)
                if (_state.value.selectedAlbumId == albumId) {
                    _state.update { it.copy(selectedAlbumId = null) }
                }
                loadAlbums()
                showToast("Left shared album")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to leave shared album")
            }
        }
    }

    // --- Album Sharing ---

    suspend fun searchShareableUsers(query: String): List<ShareableUser> =
        container.api.searchShareableUsers(query)

    // --- Shared Album Conversations & Member Notifications ---

    /** Chat events (new/edited/deleted messages) from the process-wide live connection. */
    val realtimeEvents: SharedFlow<RealtimeServerEvent> = container.realtimeHub.events

    private var realtimeObserversJob: Job? = null
    private var notificationPollJob: Job? = null
    @Volatile
    private var notificationsEndpointUnsupported: Boolean = false

    fun onNotificationPermissionGranted() {
        viewModelScope.launch {
            pollNotificationsOnce()
        }
    }

    fun startRealtimeStream() {
        val hub = container.realtimeHub
        hub.currentUserId = _state.value.user?.id
        hub.acquire(UI_REALTIME_HOLDER)
        container.syncMessageListener(allowStart = true)
        if (realtimeObserversJob?.isActive == true) return
        realtimeObserversJob = viewModelScope.launch {
            launch {
                hub.connected.collect { live -> _state.update { it.copy(sseConnected = live) } }
            }
            launch {
                hub.events.collect { evt ->
                    if (evt.type == "notification") {
                        evt.notification?.let { applyIncomingNotification(it) }
                    }
                }
            }
            launch {
                _state.map { it.chatTargetAlbum?.id }.distinctUntilChanged().collect { albumId ->
                    hub.activeChatAlbumId = albumId
                }
            }
        }
    }

    private fun stopRealtimeStream() {
        realtimeObserversJob?.cancel()
        realtimeObserversJob = null
        container.realtimeHub.releaseAll()
        MessageListenerService.stop(container.appContext)
        _state.update { it.copy(sseConnected = false) }
    }

    /** Updates unread badges; the system notification itself is posted by [RealtimeMessageHub]. */
    private fun applyIncomingNotification(notif: AlbumActivityNotification) {
        val currentUser = _state.value.user ?: return
        if (notif.isRead || notif.type == "system_test" || notif.albumId.isBlank()) return
        if (notif.actorUserId == currentUser.id) return
        if (_state.value.chatTargetAlbum?.id == notif.albumId) return
        _state.update { cur ->
            val next = cur.unreadAlbumCommentCounts.toMutableMap()
            next[notif.albumId] = (next[notif.albumId] ?: 0) + 1
            cur.copy(unreadAlbumCommentCounts = next)
        }
    }

    fun setInstantMessagesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setInstantMessagesEnabled(enabled)
            container.syncMessageListener(allowStart = true)
        }
    }

    /**
     * Settings → Message Notifications → Send test. Asks the server to push a notification through the
     * live connection; falls back to a local notification so permission problems are still visible.
     */
    suspend fun sendTestNotification(): String {
        val canPost = UploadNotifications.canPostNotifications(container.appContext)
        if (!canPost) {
            return "Notifications are blocked for Piks. Allow them in system settings, then try again."
        }
        return try {
            val res = container.api.sendTestNotification()
            if (res.liveConnections > 0 && _state.value.sseConnected) {
                "Sent through the live connection — a Piks notification should appear within a second."
            } else {
                UploadNotifications.notifyTest(
                    container.appContext,
                    "Local test only — this phone is not connected live to your server right now.",
                )
                "This phone is not connected live to the server, so messages may be delayed. " +
                    "Check your connection, then try again."
            }
        } catch (e: ApiException) {
            UploadNotifications.notifyTest(container.appContext, "Local test notification from Piks")
            if (e.status == 404) {
                "Your server is older than v0.1.11. Update it to test live delivery (a local test notification was shown)."
            } else {
                "Server test failed (${e.message}). A local test notification was shown."
            }
        } catch (e: Exception) {
            UploadNotifications.notifyTest(container.appContext, "Local test notification from Piks")
            "Couldn't reach the server (${e.message ?: "offline"}). A local test notification was shown."
        }
    }
    fun openAlbumChat(album: AlbumSummary, media: MediaItem? = null) {
        _state.update {
            it.copy(
                lightboxIndex = null,
                customLightboxItems = null,
                chatTargetAlbum = album,
                chatAttachedMedia = media,
            )
        }
        markAlbumCommentsRead(album.id)
    }

    fun openAlbumChatById(albumId: String) {
        val current = _state.value
        val existing = current.albums.firstOrNull { it.id == albumId }
            ?: current.sharedAlbums.firstOrNull { it.id == albumId }
        if (existing != null) {
            openAlbum(existing.id)
            openAlbumChat(existing)
            return
        }
        viewModelScope.launch {
            loadAlbums()
            val refreshed = _state.value
            val found = refreshed.albums.firstOrNull { it.id == albumId }
                ?: refreshed.sharedAlbums.firstOrNull { it.id == albumId }
            if (found != null) {
                openAlbum(found.id)
                openAlbumChat(found)
            }
        }
    }

    fun closeAlbumChat() {
        _state.update { it.copy(chatTargetAlbum = null, chatAttachedMedia = null) }
    }

    fun openMediaFromChat(album: AlbumSummary, mediaId: String) {
        _state.update { it.copy(chatTargetAlbum = null, chatAttachedMedia = null) }
        val current = _state.value
        if (current.section == NavSection.ALBUMS && current.selectedAlbumId == album.id) {
            val idx = current.items.indexOfFirst { it.id == mediaId }
            if (idx >= 0) {
                openLightbox(idx)
                return
            }
        }
        viewModelScope.launch {
            try {
                val res = container.api.listMedia(albumId = album.id, limit = 100)
                val idx = res.items.indexOfFirst { it.id == mediaId }
                if (idx >= 0) {
                    openCustomLightbox(res.items, idx)
                } else {
                    openAlbum(album.id)
                }
            } catch (_: Exception) {
                openAlbum(album.id)
            }
        }
    }

    /** Last loaded conversation per album, so reopening a chat shows messages instantly. */
    private val chatCache = java.util.concurrent.ConcurrentHashMap<String, AlbumCommentsResponse>()

    fun cachedAlbumComments(albumId: String): AlbumCommentsResponse? = chatCache[albumId]

    suspend fun loadAlbumComments(albumId: String): AlbumCommentsResponse =
        container.api.listAlbumComments(albumId).also { chatCache[albumId] = it }

    fun sendTyping(albumId: String, typing: Boolean) {
        viewModelScope.launch {
            runCatching { container.api.sendTyping(albumId, typing) }
        }
    }

    suspend fun postAlbumComment(
        albumId: String,
        body: String,
        parentId: String?,
        mediaId: String?,
    ): AlbumComment = container.api.postAlbumComment(albumId, body, parentId, mediaId)

    suspend fun deleteAlbumComment(albumId: String, commentId: String) {
        container.api.deleteAlbumComment(albumId, commentId)
    }

    suspend fun toggleCommentReaction(
        albumId: String,
        commentId: String,
        emoji: String,
    ): AlbumComment = container.api.toggleCommentReaction(albumId, commentId, emoji)

    fun startNotificationPolling() {
        notificationPollJob?.cancel()
        notificationsEndpointUnsupported = false
        NotificationSyncWorker.schedule(container.appContext)
        startRealtimeStream()
        notificationPollJob = viewModelScope.launch {
            pollNotificationsOnce()
            while (true) {
                delay(20_000L)
                if (notificationsEndpointUnsupported) break
                // In the background the live connection + listener service handle delivery
                if (!container.realtimeHub.appInForeground) continue
                pollNotificationsOnce()
            }
        }
    }

    private fun stopNotificationPolling() {
        stopRealtimeStream()
        notificationPollJob?.cancel()
        notificationPollJob = null
        chatCache.clear()
        NotificationSyncWorker.cancel(container.appContext)
        UploadNotifications.clearSeenNotifications(container.appContext)
        _state.update { it.copy(unreadAlbumCommentCounts = emptyMap(), chatTargetAlbum = null, chatAttachedMedia = null) }
    }

    private suspend fun pollNotificationsOnce() {
        val currentUser = _state.value.user ?: return
        if (notificationsEndpointUnsupported || !container.cookieJar.hasSessionCookie()) return
        try {
            val res = container.api.listNotifications(unreadOnly = true, limit = 50)
            val counts = mutableMapOf<String, Int>()
            val activeChatAlbumId = _state.value.chatTargetAlbum?.id
                ?.takeIf { container.realtimeHub.appInForeground }
            for (notif in res.notifications) {
                if (!notif.isRead) {
                    counts[notif.albumId] = (counts[notif.albumId] ?: 0) + 1
                }
            }
            for (notif in res.notifications.asReversed()) {
                UploadNotifications.deliverAlbumActivity(
                    context = container.appContext,
                    notif = notif,
                    selfUserId = currentUser.id,
                    suppressForOpenChat = activeChatAlbumId == notif.albumId,
                )
            }
            _state.update { it.copy(unreadAlbumCommentCounts = counts) }
        } catch (e: ApiException) {
            if (e.status == 404) {
                notificationsEndpointUnsupported = true
            }
        } catch (_: Exception) {
            // Silent retry on next poll
        }
    }

    fun markAlbumCommentsRead(albumId: String) {
        _state.update { it.copy(unreadAlbumCommentCounts = it.unreadAlbumCommentCounts - albumId) }
        if (notificationsEndpointUnsupported) return
        viewModelScope.launch {
            runCatching { container.api.markNotificationsRead(albumId = albumId) }
        }
    }

    suspend fun getAlbumShares(albumId: String): AlbumShareDetails =
        container.api.getAlbumShares(albumId)

    /**
     * Ensures an Album Share Key (ASK) exists in RAM & on the server, wraps all encrypted items
     * in the album under ASK, and optionally rotates ASK.
     */
    suspend fun ensureAskAndWrapAlbumItems(
        albumId: String,
        rotate: Boolean = false,
        reloadAfter: Boolean = true,
    ): Pair<ByteArray, AlbumShareDetails>? {
        val mk = container.vaultManager.getMasterKeyCopy()
        if (mk == null) {
            showToast("Unlock your Vault first to share encrypted items")
            openVaultUnlock()
            return null
        }
        return try {
            val current = container.api.getAlbumShares(albumId)
            var ownerWrapped = current.ownerWrappedAskB64
            var ownerIv = current.ownerAskIvB64
            var needOwnerWrite = false

            val ask = if (!rotate && !ownerWrapped.isNullOrBlank() && !ownerIv.isNullOrBlank() && current.askVersion > 0) {
                withContext(Dispatchers.Default) {
                    PiksCryptoEngine.unwrapAlbumShareKeyForOwner(mk, ownerWrapped!!, ownerIv!!)
                }
            } else {
                val freshAsk = PiksCryptoEngine.generateAlbumShareKey()
                val (w, iv) = withContext(Dispatchers.Default) {
                    PiksCryptoEngine.wrapAlbumShareKeyForOwner(mk, freshAsk)
                }
                ownerWrapped = w
                ownerIv = iv
                needOwnerWrite = true
                freshAsk
            }

            // Collect & wrap FEKs of encrypted items in this album
            val itemKeys = mutableListOf<Triple<String, String, String>>()
            var cursor: String? = null
            for (page in 0 until 10) {
                val res = container.api.listMedia(cursor = cursor, limit = 300, albumId = albumId)
                withContext(Dispatchers.Default) {
                    for (item in res.items) {
                        if (!item.isEncrypted) continue
                        val fek = container.vaultManager.unwrapItemFileKey(item) ?: continue
                        try {
                            val (wf, iv) = PiksCryptoEngine.wrapFileKeyForAlbum(ask, fek)
                            itemKeys.add(Triple(item.id, wf, iv))
                        } finally {
                            fek.fill(0)
                        }
                    }
                }
                cursor = res.nextCursor
                if (cursor.isNullOrBlank()) break
            }

            // Re-wrap ASK for existing recipients who have includeEncrypted enabled
            val recipientKeys = withContext(Dispatchers.Default) {
                current.recipients.mapNotNull { r ->
                    if (r.includeEncrypted && !r.sharePublicKeyB64.isNullOrBlank() && (rotate || !r.hasWrappedAsk)) {
                        r.userId to PiksCryptoEngine.wrapAlbumShareKeyForRecipient(r.sharePublicKeyB64, ask)
                    } else {
                        null
                    }
                }
            }

            val updatedDetails = if (needOwnerWrite || itemKeys.isNotEmpty() || recipientKeys.isNotEmpty()) {
                container.api.putAlbumShareKey(
                    albumId = albumId,
                    ownerWrappedAskB64 = if (needOwnerWrite) ownerWrapped else null,
                    ownerAskIvB64 = if (needOwnerWrite) ownerIv else null,
                    rotate = rotate,
                    itemKeys = itemKeys,
                    recipientKeys = recipientKeys,
                )
            } else {
                current
            }

            container.vaultManager.registerAlbumShareKey(albumId, ask)
            if (reloadAfter) loadAlbums()
            ask to updatedDetails
        } finally {
            mk.fill(0)
        }
    }

    suspend fun upsertAlbumUserShare(
        albumId: String,
        user: ShareableUser,
        canUpload: Boolean,
        allowDownload: Boolean,
        includeEncrypted: Boolean,
    ): AlbumShareDetails? {
        var wrappedAsk: PiksCryptoEngine.RecipientWrappedAsk? = null
        if (includeEncrypted) {
            if (user.sharePublicKeyB64.isNullOrBlank()) {
                showToast("${user.displayName} hasn't set up/unlocked Vault yet — sharing standard items first")
            } else {
                val prepared = ensureAskAndWrapAlbumItems(albumId, rotate = false) ?: return null
                wrappedAsk = withContext(Dispatchers.Default) {
                    PiksCryptoEngine.wrapAlbumShareKeyForRecipient(user.sharePublicKeyB64, prepared.first)
                }
                prepared.first.fill(0)
            }
        }
        val details = container.api.upsertAlbumUserShare(
            albumId = albumId,
            userId = user.id,
            canUpload = canUpload,
            allowDownload = allowDownload,
            includeEncrypted = includeEncrypted,
            wrappedAsk = wrappedAsk,
        )
        loadAlbums()
        showToast("Shared with ${user.displayName}")
        return details
    }

    suspend fun updateAlbumUserShare(
        albumId: String,
        targetUserId: String,
        targetDisplayName: String,
        targetSharePublicKeyB64: String?,
        canUpload: Boolean? = null,
        allowDownload: Boolean? = null,
        includeEncrypted: Boolean? = null,
        syncKeyOnly: Boolean = false,
    ): AlbumShareDetails? {
        var wrappedAsk: PiksCryptoEngine.RecipientWrappedAsk? = null
        if (includeEncrypted == true || syncKeyOnly) {
            if (targetSharePublicKeyB64.isNullOrBlank()) {
                showToast("$targetDisplayName needs to enable & unlock their Vault first")
            } else {
                val prepared = ensureAskAndWrapAlbumItems(albumId, rotate = false) ?: return null
                wrappedAsk = withContext(Dispatchers.Default) {
                    PiksCryptoEngine.wrapAlbumShareKeyForRecipient(targetSharePublicKeyB64, prepared.first)
                }
                prepared.first.fill(0)
            }
        }
        val details = container.api.updateAlbumUserShare(
            albumId = albumId,
            targetUserId = targetUserId,
            canUpload = canUpload,
            allowDownload = allowDownload,
            includeEncrypted = if (syncKeyOnly) true else includeEncrypted,
            wrappedAsk = wrappedAsk,
        )
        loadAlbums()
        if (syncKeyOnly) showToast("Synced encrypted key to $targetDisplayName")
        return details
    }

    suspend fun removeAlbumUserShare(albumId: String, targetUserId: String, displayName: String): AlbumShareDetails {
        val details = container.api.removeAlbumUserShare(albumId, targetUserId)
        loadAlbums()
        showToast("Removed $displayName from album")
        return details
    }

    suspend fun createAlbumPublicLink(
        albumId: String,
        label: String?,
        password: String?,
        expiresAt: String?,
        allowDownload: Boolean,
        includeEncrypted: Boolean,
    ): Pair<String, AlbumShareDetails>? {
        var preparedAsk: ByteArray? = null
        if (includeEncrypted) {
            val prepared = ensureAskAndWrapAlbumItems(albumId, rotate = false) ?: return null
            preparedAsk = prepared.first
        }
        return try {
            val res = container.api.createAlbumPublicLink(
                albumId = albumId,
                label = label,
                password = password,
                expiresAt = expiresAt,
                allowDownload = allowDownload,
                includeEncrypted = includeEncrypted,
            )
            loadAlbums()
            val base = container.api.baseUrl()
            val url = if (includeEncrypted && preparedAsk != null) {
                "$base/s/${res.link.token}#k=${PiksCryptoEngine.toBase64Url(preparedAsk)}"
            } else {
                "$base/s/${res.link.token}"
            }
            url to res.shares
        } finally {
            preparedAsk?.fill(0)
        }
    }

    suspend fun buildPublicLinkUrl(albumId: String, link: AlbumPublicLink): String? {
        val base = container.api.baseUrl()
        if (!link.includeEncrypted) return "$base/s/${link.token}"
        val prepared = ensureAskAndWrapAlbumItems(albumId, rotate = false) ?: return null
        return try {
            "$base/s/${link.token}#k=${PiksCryptoEngine.toBase64Url(prepared.first)}"
        } finally {
            prepared.first.fill(0)
        }
    }

    suspend fun deleteAlbumPublicLink(albumId: String, linkId: String): AlbumShareDetails {
        val details = container.api.deleteAlbumPublicLink(albumId, linkId)
        loadAlbums()
        showToast("Public link revoked")
        return details
    }

    suspend fun loadAlbumPickerMedia(cursor: String?): Pair<List<MediaItem>, String?> {
        return try {
            val res = container.api.listMedia(cursor = cursor, limit = 90)
            res.items to res.nextCursor
        } catch (_: Exception) {
            emptyList<MediaItem>() to null
        }
    }

    fun createAlbum(name: String, description: String = "", mediaIds: List<String> = emptyList()) {
        viewModelScope.launch {
            try {
                container.api.createAlbum(name, description, mediaIds)
                loadAlbums()
                showToast("Created album \"$name\"")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to create album")
            }
        }
    }

    fun renameAlbum(albumId: String, name: String, description: String) {
        viewModelScope.launch {
            try {
                container.api.updateAlbum(albumId, name = name, description = description)
                loadAlbums()
                showToast("Album updated")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update album")
            }
        }
    }

    fun setAlbumCover(albumId: String, coverMediaId: String?) {
        viewModelScope.launch {
            try {
                val updated = container.api.updateAlbum(
                    id = albumId,
                    coverMediaId = coverMediaId,
                    clearCover = coverMediaId == null,
                )
                _state.update { cur ->
                    cur.copy(albums = cur.albums.map { if (it.id == albumId) updated else it })
                }
                showToast(if (coverMediaId == null) "Album cover reset" else "Album cover updated")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update album cover")
            }
        }
    }

    fun deleteAlbum(albumId: String) {
        viewModelScope.launch {
            try {
                container.api.deleteAlbum(albumId)
                if (_state.value.selectedAlbumId == albumId) {
                    _state.update { it.copy(selectedAlbumId = null) }
                }
                loadAlbums()
                showToast("Album deleted")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to delete album")
            }
        }
    }

    fun openAlbumPicker(mediaIds: List<String>) {
        _state.update { it.copy(albumPickerTargetIds = mediaIds) }
    }

    fun closeAlbumPicker() {
        _state.update { it.copy(albumPickerTargetIds = null) }
    }

    fun addItemsToAlbum(albumId: String, mediaIds: List<String>) {
        val uniqueIds = mediaIds.distinct()
        if (uniqueIds.isEmpty()) return
        val addedSet = uniqueIds.toSet()
        val prevItems = _state.value.items
        val prevCustom = _state.value.customLightboxItems
        val byId = (prevItems + prevCustom.orEmpty()).associateBy { it.id }
        val selectedMeta = uniqueIds.mapNotNull { mid ->
            val m = byId[mid] ?: return@mapNotNull null
            AlbumAddFeedbackFormatter.SelectedItem(
                id = m.id,
                mediaType = m.mediaType,
                alreadyInAlbumLocally = albumId in m.albumIds.orEmpty(),
            )
        }

        // Optimistic instant update so album picker closes & badges appear immediately
        _state.update { cur ->
            fun attach(list: List<MediaItem>): List<MediaItem> = list.map { m ->
                if (m.id in addedSet) {
                    val existing = m.albumIds.orEmpty()
                    if (albumId in existing) m else m.copy(albumIds = existing + albumId)
                } else {
                    m
                }
            }
            cur.copy(
                items = attach(cur.items),
                customLightboxItems = cur.customLightboxItems?.let(::attach),
                albumPickerTargetIds = null,
                selectedIds = emptySet(),
            )
        }

        viewModelScope.launch {
            try {
                val targetAlbum = (_state.value.albums + _state.value.sharedAlbums).firstOrNull { it.id == albumId }
                val sharedKeys = mutableListOf<Triple<String, String, String>>()
                if (targetAlbum != null && targetAlbum.askVersion > 0 && container.vaultManager.isUnlocked()) {
                    val ask = container.vaultManager.resolveAlbumShareKey(targetAlbum)
                    if (ask != null) {
                        try {
                            withContext(Dispatchers.Default) {
                                for (mid in uniqueIds) {
                                    val m = byId[mid] ?: continue
                                    if (!m.isEncrypted) continue
                                    val fek = container.vaultManager.unwrapItemFileKey(m) ?: continue
                                    try {
                                        val (wf, iv) = PiksCryptoEngine.wrapFileKeyForAlbum(ask, fek)
                                        sharedKeys.add(Triple(mid, wf, iv))
                                    } finally {
                                        fek.fill(0)
                                    }
                                }
                            }
                        } finally {
                            ask.fill(0)
                        }
                    }
                }
                val resp = container.api.addAlbumItems(albumId, uniqueIds, sharedKeys)
                val msg = AlbumAddFeedbackFormatter.format(
                    albumName = resp.album.name.ifBlank { targetAlbum?.name.orEmpty() },
                    selectedItems = selectedMeta,
                    totalRequested = uniqueIds.size,
                    serverAdded = resp.added,
                    serverAddedIds = resp.addedIds,
                )
                showToast(msg)
                loadAlbums()
            } catch (e: Exception) {
                _state.update { it.copy(items = prevItems, customLightboxItems = prevCustom) }
                showToast(e.message ?: "Failed to add to album")
            }
        }
    }

    fun removeFromCurrentAlbum(mediaIds: List<String>) {
        val albumId = _state.value.selectedAlbumId ?: return
        if (_state.value.sharedAlbums.any { it.id == albumId }) {
            showToast("Removing items is not allowed on a shared album")
            return
        }
        val idSet = mediaIds.toSet()
        val prevItems = _state.value.items
        val prevTotal = _state.value.totalCount

        _state.update { cur ->
            val next = cur.items.filterNot { it.id in idSet }
            cur.copy(
                items = next,
                totalCount = (cur.totalCount - (cur.items.size - next.size).coerceAtLeast(0)).coerceAtLeast(0),
                selectedIds = emptySet(),
            )
        }
        showToast("Removed from album")

        viewModelScope.launch {
            try {
                container.api.removeAlbumItems(albumId, mediaIds)
                loadAlbums()
            } catch (e: Exception) {
                _state.update { it.copy(items = prevItems, totalCount = prevTotal) }
                showToast(e.message ?: "Failed to remove from album")
            }
        }
    }

    // --- Vault ---

    fun onVaultToolbarClick() {
        val hasAppLock = appLockSettings.value.enabled && container.appLockManager.hasPin()
        when (vaultStatus.value) {
            VaultStatus.UNLOCKED -> {
                if (hasAppLock) {
                    lockAppNow()
                } else {
                    container.vaultManager.lockVault()
                    showToast("Vault locked")
                }
            }
            VaultStatus.LOCKED -> {
                if (hasAppLock && container.vaultManager.hasPersistedDeviceVaultKey()) {
                    _isAppLocked.value = true
                } else {
                    _state.update { it.copy(showVaultUnlock = true) }
                }
            }
            VaultStatus.NOT_SETUP -> _state.update { it.copy(showVaultSetup = true) }
            VaultStatus.LOADING -> {}
        }
    }

    fun openVaultSetup() = _state.update { it.copy(showVaultSetup = true) }
    fun closeVaultSetup() = _state.update { it.copy(showVaultSetup = false) }
    fun openVaultUnlock() = _state.update { it.copy(showVaultUnlock = true) }
    fun closeVaultUnlock() = _state.update { it.copy(showVaultUnlock = false) }
    fun openRotatePassphrase() = _state.update { it.copy(showRotatePassphrase = true) }
    fun closeRotatePassphrase() = _state.update { it.copy(showRotatePassphrase = false) }

    suspend fun setupVault(passphrase: String): String {
        val recoveryKey = container.vaultManager.setupVault(passphrase)
        refreshUserProfile()
        return recoveryKey
    }

    suspend fun unlockVaultWithPassphrase(passphrase: String, enableBiometrics: Boolean = false) {
        container.vaultManager.unlockWithPassphrase(passphrase)
        // Finish deferred v0 -> v1 Split-Key migration if user had a separate legacy Vault passphrase
        val legacyPw = pendingLegacyMigrationPassword
        val currentUser = _state.value.user
        if (legacyPw != null && currentUser != null && currentUser.hasPassword && currentUser.authKeyVersion == 0) {
            pendingLegacyMigrationPassword = null
            val mk = container.vaultManager.getMasterKeyCopy()
            if (mk != null) {
                try {
                    val newSalt = PiksCryptoEngine.randomBytes(16)
                    val derived = withContext(Dispatchers.Default) {
                        PiksCryptoEngine.deriveSplitKeys(legacyPw, newSalt)
                    }
                    try {
                        val rotate = withContext(Dispatchers.Default) {
                            PiksCryptoEngine.rewrapMasterKeyWithKek(mk, derived.vaultKek, newSalt)
                        }
                        val updatedUser = container.api.migrateSplitKey(
                            currentPassword = legacyPw,
                            newPassword = derived.authKeyB64,
                            authKdfSaltB64 = PiksCryptoEngine.toBase64(newSalt),
                            vaultRotate = rotate,
                        )
                        _state.update { it.copy(user = updatedUser) }
                        container.vaultManager.refreshFromServer(updatedUser.autoLockMinutes)
                    } finally {
                        derived.wipe()
                    }
                } catch (_: Exception) {
                    // Non-fatal: vault is unlocked; migration can retry on next login
                } finally {
                    mk.fill(0)
                }
            }
        }
        if (backgroundKeyPersisted.value || backupSettings.value.encryptAutoBackup) {
            container.vaultManager.enableBackgroundKeyPersistence()
        }
        if (enableBiometrics || pendingEnableBiometricVault || biometricVaultEnabled.value) {
            pendingEnableBiometricVault = false
            container.vaultManager.enableBiometricVaultUnlock()
        }
        if (pendingEnableVaultAppLockLink || appLockSettings.value.linkVaultUnlock) {
            pendingEnableVaultAppLockLink = false
            if (container.vaultManager.enableAppLockVaultLink()) {
                container.settingsStore.updateAppLockSettings { it.copy(linkVaultUnlock = true) }
            }
        }
        _state.update { it.copy(showVaultUnlock = false) }
        resolveAllAlbumShareKeys()
        autoSyncSharedAlbumKeys()
        container.uploadScheduler.resumeVaultPausedIfUnlocked()
        if (_state.value.section == NavSection.PLACES) {
            loadPlaces()
        }
        showToast(if (enableBiometrics) "Vault unlocked · Biometrics enabled" else "Vault unlocked")
    }

    suspend fun unlockVaultWithRecovery(recoveryKey: String) {
        container.vaultManager.unlockWithRecoveryKey(recoveryKey)
        if (backgroundKeyPersisted.value || backupSettings.value.encryptAutoBackup) {
            container.vaultManager.enableBackgroundKeyPersistence()
        }
        if (pendingEnableBiometricVault || biometricVaultEnabled.value) {
            pendingEnableBiometricVault = false
            container.vaultManager.enableBiometricVaultUnlock()
        }
        if (pendingEnableVaultAppLockLink || appLockSettings.value.linkVaultUnlock) {
            pendingEnableVaultAppLockLink = false
            if (container.vaultManager.enableAppLockVaultLink()) {
                container.settingsStore.updateAppLockSettings { it.copy(linkVaultUnlock = true) }
            }
        }
        _state.update { it.copy(showVaultUnlock = false) }
        resolveAllAlbumShareKeys()
        autoSyncSharedAlbumKeys()
        container.uploadScheduler.resumeVaultPausedIfUnlocked()
        if (_state.value.section == NavSection.PLACES) {
            loadPlaces()
        }
        showToast("Vault unlocked with Recovery Key")
    }

    suspend fun rotateVaultPassphrase(newPassphrase: String) {
        container.vaultManager.rotatePassphrase(newPassphrase)
        showToast("Vault passphrase updated")
    }

    fun setBackgroundKeyPersistence(enabled: Boolean) {
        if (enabled) {
            val ok = container.vaultManager.enableBackgroundKeyPersistence()
            if (ok) {
                showToast("Background encrypted backup key enabled")
                viewModelScope.launch { container.uploadScheduler.resumeVaultPausedIfUnlocked() }
            } else {
                _state.update { it.copy(showVaultUnlock = true) }
                showToast("Unlock your Vault first to enable background encrypted backup")
            }
        } else {
            container.vaultManager.disableBackgroundKeyPersistence()
            showToast("Removed background key from Android Keystore")
        }
    }

    // --- Manual / Share Uploads & Background Auto-Backup ---

    fun openUploadSheet() = _state.update {
        it.copy(showUploadSheet = true, activeTransfersTab = TransfersTab.UPLOADS)
    }
    fun openDownloadsSheet() = _state.update {
        it.copy(showUploadSheet = true, activeTransfersTab = TransfersTab.DOWNLOADS)
    }
    fun setActiveTransfersTab(tab: TransfersTab) = _state.update { it.copy(activeTransfersTab = tab) }
    fun closeUploadSheet() = _state.update { it.copy(showUploadSheet = false) }

    fun enqueueManualUploads(
        uris: List<Uri>,
        encrypt: Boolean,
        uploadQuality: UploadQuality = backupSettings.value.uploadQuality,
        storageSaverTarget: StorageSaverTarget = backupSettings.value.storageSaverTarget,
        albumId: String?,
        origin: String = UploadOrigin.MANUAL,
        onAccepted: (() -> Unit)? = null,
    ) {
        if (uris.isEmpty()) return
        if (encrypt && container.vaultManager.getBackgroundKeys() == null) {
            _state.update { it.copy(showVaultUnlock = true) }
            showToast("Unlock your Vault to upload encrypted files")
            return
        }
        onAccepted?.invoke()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isStagingUploads = true,
                    stagingUploadsLabel = "Preparing ${uris.size} ${if (uris.size == 1) "item" else "items"}…",
                )
            }
            try {
                val added = container.uploadScheduler.enqueueManualUris(
                    uris = uris,
                    encrypt = encrypt,
                    uploadQuality = uploadQuality,
                    storageSaverTarget = storageSaverTarget,
                    albumId = albumId,
                    origin = origin,
                    onProgress = { current, total ->
                        _state.update {
                            it.copy(
                                isStagingUploads = true,
                                stagingUploadsLabel = "Preparing item $current of $total…",
                            )
                        }
                    },
                )
                if (added > 0 && added == uris.size) {
                    showToast("Queued $added ${if (added == 1) "item" else "items"} for background upload")
                } else if (added > 0) {
                    val skipped = uris.size - added
                    showToast("Queued $added ${if (added == 1) "item" else "items"} ($skipped unsupported or unreadable)")
                } else {
                    showToast("Could not read selected media for upload")
                }
            } finally {
                _state.update {
                    it.copy(isStagingUploads = false, stagingUploadsLabel = null)
                }
            }
        }
    }

    fun retryFailedUploads() {
        viewModelScope.launch {
            container.uploadScheduler.retryAllFailedAndPaused()
            showToast("Retrying failed uploads…")
        }
    }

    fun retrySingleUpload(taskId: Long) {
        viewModelScope.launch {
            container.database.uploadQueueDao().retryTask(taskId)
            container.uploadScheduler.enqueueUploadWorker(respectBackupConstraints = false)
        }
    }

    fun cancelSingleUpload(taskId: Long) {
        viewModelScope.launch {
            container.database.uploadQueueDao().cancelTask(taskId)
        }
    }

    fun clearCompletedUploads() {
        viewModelScope.launch {
            container.database.uploadQueueDao().clearCompleted()
        }
    }

    private suspend fun reconcileBackedUpMediaWithServer() {
        try {
            val allEntries = withContext(Dispatchers.IO) {
                container.database.backedUpMediaDao().getAllEntries()
            }
            val withServerId = allEntries.filter { !it.serverMediaId.isNullOrBlank() }
            if (withServerId.isEmpty()) return

            val staleMediaStoreIds = mutableListOf<Long>()
            for (chunk in withServerId.chunked(500)) {
                val idsToCheck = chunk.mapNotNull { it.serverMediaId }.distinct()
                val activeSet = container.api.checkMediaExists(idsToCheck)
                for (row in chunk) {
                    val sid = row.serverMediaId ?: continue
                    if (sid !in activeSet) {
                        staleMediaStoreIds += row.mediaStoreId
                    }
                }
            }
            if (staleMediaStoreIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    for (batch in staleMediaStoreIds.chunked(500)) {
                        container.database.backedUpMediaDao().deleteByMediaStoreIds(batch)
                    }
                }
            }
        } catch (_: Exception) {
            // Offline or older server without /api/media/check-exists — leave local table untouched
        }
    }

    fun loadDeviceFolders() {
        viewModelScope.launch {
            _state.update { it.copy(loadingFolders = true) }
            reconcileBackedUpMediaWithServer()
            val (folders, idsByFolder) = withContext(Dispatchers.IO) {
                val localFavIds = container.database.localFavoriteDao().getAllIds().toSet()
                container.mediaScanner.listDeviceFolders(extraFavoriteIds = localFavIds) to
                    container.mediaScanner.listMediaStoreIdsByFolder(extraFavoriteIds = localFavIds)
            }
            _state.update {
                it.copy(
                    deviceFolders = folders,
                    onDeviceFolderItemIds = idsByFolder,
                    loadingFolders = false,
                )
            }
        }
    }

    fun selectPhotosTab(tab: PhotosSourceTab) {
        _state.update { it.copy(photosTab = tab) }
        if (tab == PhotosSourceTab.ON_DEVICE) {
            loadDeviceFolders()
            val selected = _state.value.selectedOnDeviceFolder
            if (selected != null) {
                openOnDeviceFolder(selected)
            }
        }
    }

    fun openOnDeviceFolder(folder: DeviceMediaFolder) {
        _state.update {
            it.copy(
                section = NavSection.LIBRARY,
                selectedAlbumId = null,
                activeSmartAlbum = null,
                selectedOnDeviceFolder = folder,
                loadingOnDeviceFolderItems = true,
            )
        }
        viewModelScope.launch {
            reconcileBackedUpMediaWithServer()
            val entries = withContext(Dispatchers.IO) {
                val localFavIds = container.database.localFavoriteDao().getAllIds().toSet()
                container.mediaScanner.listMediaInFolder(
                    bucketId = folder.bucketId,
                    includeVideos = true,
                    extraFavoriteIds = localFavIds,
                )
            }
            _state.update {
                it.copy(
                    selectedOnDeviceFolder = folder.copy(itemCount = entries.size),
                    onDeviceFolderItems = entries,
                    loadingOnDeviceFolderItems = false,
                )
            }
        }
    }

    fun closeOnDeviceFolder() {
        _state.update { it.copy(selectedOnDeviceFolder = null, onDeviceFolderItems = emptyList()) }
        loadDeviceFolders()
    }

    suspend fun loadLargestFiles(): List<MediaItem> = runCatching {
        val resp = container.api.listMedia(limit = 20, sort = "largest")
        if (container.vaultManager.isUnlocked()) {
            container.vaultManager.warmDecryptedMetadata(resp.items)
        }
        resp.items
    }.getOrElse {
        showToast("Failed to load largest files")
        emptyList()
    }

    suspend fun trashMediaIdsFromLibrary(ids: List<String>): Boolean {
        if (ids.isEmpty()) return false
        return try {
            container.api.bulkMediaAction(
                ids = ids,
                action = "trash",
                vaultUnlocked = container.vaultManager.isUnlocked(),
            )
            val idSet = ids.toSet()
            _state.update {
                it.copy(
                    items = it.items.filterNot { m -> m.id in idSet },
                    placesItems = it.placesItems.filterNot { m -> m.id in idSet },
                )
            }
            showToast("Moved ${ids.size} ${if (ids.size == 1) "item" else "items"} to Trash")
            refreshUserProfile()
            true
        } catch (e: Exception) {
            showToast(e.message ?: "Failed to move items to Trash")
            false
        }
    }

    fun toggleLocalFavorite(entry: DeviceMediaEntry) {
        viewModelScope.launch {
            val currentFavs = container.database.localFavoriteDao().getAllIds().toSet()
            val willBeFavorite = entry.mediaStoreId !in currentFavs
            withContext(Dispatchers.IO) {
                if (willBeFavorite) {
                    container.database.localFavoriteDao().upsert(LocalFavoriteEntity(entry.mediaStoreId))
                } else {
                    container.database.localFavoriteDao().delete(entry.mediaStoreId)
                }
            }
            if (willBeFavorite) {
                val favAutoSyncEnabled = container.database.backupFolderDao()
                    .getEnabledBucketIds()
                    .contains(DeviceMediaScanner.FAVORITES_BUCKET_ID)
                if (favAutoSyncEnabled) {
                    syncOnDeviceEntriesToPiks(listOf(entry))
                } else {
                    showToast("Added to Device Favorites")
                }
            } else {
                showToast("Removed from Device Favorites")
            }
            // Refresh open Favorites folder view if currently viewing it
            val openFolder = _state.value.selectedOnDeviceFolder
            if (openFolder?.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID) {
                openOnDeviceFolder(openFolder)
            }
            loadDeviceFolders()
        }
    }

    fun setOnDeviceFolderAutoSync(folder: DeviceMediaFolder, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                container.database.backupFolderDao().upsert(
                    BackupFolderEntity(
                        bucketId = folder.bucketId,
                        displayName = folder.displayName,
                        relativePath = folder.relativePath,
                        enabled = true,
                    ),
                )
                if (!backupSettings.value.autoBackupEnabled) {
                    updateBackupSettings { it.copy(autoBackupEnabled = true, encryptAutoBackup = true) }
                } else {
                    container.uploadScheduler.triggerImmediateBackupScan()
                }
                showToast("Syncing \"${folder.displayName}\" to Piks")
            } else {
                container.database.backupFolderDao().delete(folder.bucketId)
                showToast("Stopped auto-sync for \"${folder.displayName}\"")
            }
        }
    }

    fun syncOnDeviceFolderToPiks(folder: DeviceMediaFolder) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                val localFavIds = container.database.localFavoriteDao().getAllIds().toSet()
                container.mediaScanner.listMediaInFolder(
                    bucketId = folder.bucketId,
                    includeVideos = true,
                    extraFavoriteIds = localFavIds,
                )
            }
            syncOnDeviceEntriesToPiks(entries, label = folder.displayName)
        }
    }

    fun syncOnDeviceEntriesToPiks(entries: List<DeviceMediaEntry>, label: String? = null) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val user = _state.value.user
            val shouldEncrypt = (user?.requireEncryption ?: true) || (user?.encryptByDefault ?: true) || backupSettings.value.encryptAutoBackup
            if (shouldEncrypt && !container.vaultManager.isUnlocked()) {
                if (!container.vaultManager.unlockFromAppLockLink()) {
                    _state.update { it.copy(showVaultUnlock = true) }
                    showToast("Unlock your Vault to sync encrypted media to Piks")
                    return@launch
                }
            }

            reconcileBackedUpMediaWithServer()
            val backedUpIds = container.database.backedUpMediaDao().getAllBackedUpIds().toSet()
            val queueDao = container.database.uploadQueueDao()
            val bk = backupSettings.value
            val now = System.currentTimeMillis()
            val toInsert = mutableListOf<UploadTaskEntity>()
            withContext(Dispatchers.IO) {
                for (entry in entries) {
                    if (entry.mediaStoreId in backedUpIds) continue
                    if (queueDao.isMediaStoreIdQueued(entry.mediaStoreId)) continue
                    toInsert += UploadTaskEntity(
                        uriString = entry.uri.toString(),
                        displayName = entry.displayName,
                        mimeType = entry.mimeType,
                        mediaType = entry.mediaType,
                        fileSize = entry.fileSize,
                        mediaStoreId = entry.mediaStoreId,
                        dateModifiedSec = entry.dateModifiedSec,
                        encrypt = shouldEncrypt,
                        compress = bk.shouldCompress(entry.mediaType),
                        albumId = null,
                        origin = UploadOrigin.MANUAL,
                        status = UploadTaskStatus.QUEUED,
                        totalBytes = entry.fileSize,
                        createdAtMs = now,
                        updatedAtMs = now,
                    )
                }
                if (toInsert.isNotEmpty()) {
                    queueDao.insertAll(toInsert)
                }
            }
            if (toInsert.isEmpty()) {
                showToast(if (label != null) "\"$label\" is already synced to Piks" else "Already synced to Piks")
            } else {
                container.uploadScheduler.wakeUploadWorkerIfIdle(
                    respectBackupConstraints = false,
                    forceImmediate = true,
                )
                showToast("Syncing ${toInsert.size} item${if (toInsert.size == 1) "" else "s"} to Piks…")
            }
        }
    }

    fun toggleBackupFolder(folder: DeviceMediaFolder, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                container.database.backupFolderDao().upsert(
                    BackupFolderEntity(
                        bucketId = folder.bucketId,
                        displayName = folder.displayName,
                        relativePath = folder.relativePath,
                        enabled = true,
                    ),
                )
                if (backupSettings.value.autoBackupEnabled) {
                    container.uploadScheduler.triggerImmediateBackupScan()
                }
            } else {
                container.database.backupFolderDao().delete(folder.bucketId)
            }
        }
    }

    fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings) {
        viewModelScope.launch {
            try {
                val previous = container.settingsStore.getBackupSettings()
                container.settingsStore.updateBackupSettings(transform)
                val updated = container.settingsStore.getBackupSettings()
                _conditionRefreshTick.value += 1L

                container.syncLiveBackupMonitors(
                    autoBackupEnabled = updated.autoBackupEnabled,
                    includeVideos = updated.includeVideos,
                    alwaysOnMonitor = updated.alwaysOnMonitor,
                    allowStartForegroundService = true,
                )

                val observerConfigChanged = previous.autoBackupEnabled != updated.autoBackupEnabled ||
                    previous.includeVideos != updated.includeVideos
                container.uploadScheduler.syncAutoBackupSchedules(
                    settings = updated,
                    resetContentObserver = observerConfigChanged,
                )

                if (updated.autoBackupEnabled) {
                    val conditionsRelaxed = (previous.wifiOnly && !updated.wifiOnly) ||
                        (previous.chargingOnly && !updated.chargingOnly) ||
                        (!previous.autoBackupEnabled && updated.autoBackupEnabled)
                    if (conditionsRelaxed) {
                        container.uploadScheduler.wakeUploadWorkerIfIdle(
                            respectBackupConstraints = true,
                            forceImmediate = false,
                        )
                    }
                    if (!previous.autoBackupEnabled || previous.includeVideos != updated.includeVideos) {
                        container.uploadScheduler.triggerImmediateBackupScan()
                    }
                }
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update backup settings")
            }
        }
    }

    fun triggerBackupNow() {
        container.uploadScheduler.triggerImmediateBackupScan()
        showToast("Scanning selected folders for new photos & videos…")
    }

    // --- Profile & Settings ---

    fun updateProfile(displayName: String? = null, encryptByDefault: Boolean? = null, autoLockMinutes: Int? = null) {
        viewModelScope.launch {
            try {
                val updated = container.api.updateProfile(displayName, encryptByDefault, autoLockMinutes)
                _state.update { it.copy(user = updated) }
                autoLockMinutes?.let { container.vaultManager.updateAutoLockMinutes(it) }
                showToast("Profile updated")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update profile")
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                val user = _state.value.user
                if (user != null && user.authKeyVersion == 1 && !user.authKdfSaltB64.isNullOrBlank()) {
                    val currentSalt = PiksCryptoEngine.fromBase64(user.authKdfSaltB64)
                    val currentDerived = withContext(Dispatchers.Default) {
                        PiksCryptoEngine.deriveSplitKeys(currentPassword, currentSalt)
                    }
                    val newSalt = PiksCryptoEngine.randomBytes(16)
                    val nextDerived = withContext(Dispatchers.Default) {
                        PiksCryptoEngine.deriveSplitKeys(newPassword, newSalt)
                    }
                    try {
                        var mk = container.vaultManager.getMasterKeyCopy()
                        if (mk == null) {
                            val bundle = container.vaultManager.bundle.value ?: container.api.getVaultKeyBundle()
                            if (bundle != null) {
                                mk = withContext(Dispatchers.Default) {
                                    PiksCryptoEngine.unwrapMasterKeyWithKek(bundle, currentDerived.vaultKek)
                                }
                            }
                        }
                        val vaultRotate = mk?.let { key ->
                            try {
                                withContext(Dispatchers.Default) {
                                    PiksCryptoEngine.rewrapMasterKeyWithKek(key, nextDerived.vaultKek, newSalt)
                                }
                            } finally {
                                key.fill(0)
                            }
                        }
                        val updated = container.api.changePassword(
                            currentPassword = currentDerived.authKeyB64,
                            newPassword = nextDerived.authKeyB64,
                            authKeyVersion = 1,
                            authKdfSaltB64 = PiksCryptoEngine.toBase64(newSalt),
                            vaultRotate = vaultRotate,
                        )
                        if (updated != null) {
                            _state.update { it.copy(user = updated) }
                            container.vaultManager.refreshFromServer(updated.autoLockMinutes)
                        }
                    } finally {
                        currentDerived.wipe()
                        nextDerived.wipe()
                    }
                } else {
                    val mk = container.vaultManager.getMasterKeyCopy()
                    if (mk != null) {
                        val newSalt = PiksCryptoEngine.randomBytes(16)
                        val nextDerived = withContext(Dispatchers.Default) {
                            PiksCryptoEngine.deriveSplitKeys(newPassword, newSalt)
                        }
                        try {
                            val vaultRotate = withContext(Dispatchers.Default) {
                                PiksCryptoEngine.rewrapMasterKeyWithKek(mk, nextDerived.vaultKek, newSalt)
                            }
                            val updated = container.api.changePassword(
                                currentPassword = currentPassword,
                                newPassword = nextDerived.authKeyB64,
                                authKeyVersion = 1,
                                authKdfSaltB64 = PiksCryptoEngine.toBase64(newSalt),
                                vaultRotate = vaultRotate,
                            )
                            if (updated != null) {
                                _state.update { it.copy(user = updated) }
                                container.vaultManager.refreshFromServer(updated.autoLockMinutes)
                            }
                        } finally {
                            nextDerived.wipe()
                            mk.fill(0)
                        }
                    } else {
                        container.api.changePassword(currentPassword, newPassword)
                    }
                }
                showToast("Password & Vault key updated")
                onSuccess()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to change password")
            }
        }
    }

    // --- Administration ---

    fun loadAdminData() {
        viewModelScope.launch {
            _state.update { it.copy(adminLoading = true) }
            try {
                val overview = try {
                    container.api.adminGetOverview()
                } catch (_: Exception) {
                    null
                }
                val users = container.api.adminListUsers()
                val storage = container.api.adminGetStorage()
                val settings = container.api.adminGetSettings()
                _state.update {
                    it.copy(
                        adminOverview = overview,
                        adminUsers = users,
                        adminStorage = storage,
                        adminSettings = settings,
                        adminLoading = false,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(adminLoading = false) }
                showToast(e.message ?: "Failed to load admin dashboard")
            }
        }
    }

    fun adminRetrySync() {
        viewModelScope.launch {
            try {
                val queued = container.api.adminRetrySync()
                showToast("Queued $queued items for storage sync")
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Retry sync failed")
            }
        }
    }

    fun adminUpdateSettings(
        allowRegistration: Boolean?,
        defaultQuotaBytes: Long?,
        trashRetentionDays: Int?,
        requireEncryption: Boolean? = null,
    ) {
        viewModelScope.launch {
            try {
                val updated = container.api.adminUpdateSettings(
                    allowRegistration = allowRegistration,
                    defaultUserQuotaBytes = defaultQuotaBytes,
                    trashRetentionDays = trashRetentionDays,
                    requireEncryption = requireEncryption,
                )
                _state.update { it.copy(adminSettings = updated) }
                if (requireEncryption != null) {
                    refreshUserProfile()
                }
                showToast("System settings saved")
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to save system settings")
            }
        }
    }

    fun adminCreateUser(
        username: String,
        displayName: String?,
        password: String,
        role: String,
        quotaBytes: Long,
        hideFromShareSearch: Boolean = false,
    ) {
        viewModelScope.launch {
            try {
                container.api.adminCreateUser(username, displayName, password, role, quotaBytes, hideFromShareSearch)
                showToast("Created user @$username")
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to create user")
            }
        }
    }

    fun adminToggleUserShareHidden(user: AdminUserSummary) {
        viewModelScope.launch {
            try {
                val next = !user.hideFromShareSearch
                container.api.adminUpdateUser(user.id, hideFromShareSearch = next)
                showToast(
                    if (next) "Hidden @${user.username} from album share search"
                    else "@${user.username} is now visible in album share search",
                )
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update user")
            }
        }
    }

    fun adminToggleUserDisabled(user: AdminUserSummary) {
        viewModelScope.launch {
            try {
                container.api.adminUpdateUser(user.id, isDisabled = !user.isDisabled)
                showToast(if (user.isDisabled) "Enabled @${user.username}" else "Disabled @${user.username}")
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to update user")
            }
        }
    }

    fun adminUpdateUser(
        userId: String,
        displayName: String? = null,
        role: String? = null,
        quotaBytes: Long? = null,
        isDisabled: Boolean? = null,
        hideFromShareSearch: Boolean? = null,
        setupWizardCompleted: Boolean? = null,
        newPassword: String? = null,
        onComplete: (String?) -> Unit = {},
    ) {
        viewModelScope.launch {
            try {
                container.api.adminUpdateUser(
                    id = userId,
                    displayName = displayName,
                    role = role,
                    quotaBytes = quotaBytes,
                    isDisabled = isDisabled,
                    hideFromShareSearch = hideFromShareSearch,
                    setupWizardCompleted = setupWizardCompleted,
                    newPassword = newPassword,
                )
                if (setupWizardCompleted != null && _state.value.user?.id == userId) {
                    _state.update { s ->
                        s.copy(user = s.user?.copy(setupWizardCompleted = setupWizardCompleted))
                    }
                }
                showToast("User account updated")
                loadAdminData()
                onComplete(null)
            } catch (e: Exception) {
                val msg = e.message ?: "Failed to update user"
                showToast(msg)
                onComplete(msg)
            }
        }
    }

    fun adminRevokeUserSessions(user: AdminUserSummary) {
        viewModelScope.launch {
            try {
                val revoked = container.api.adminRevokeUserSessions(user.id)
                showToast(
                    if (revoked > 0) {
                        "Signed @${user.username} out of $revoked ${if (revoked == 1) "session" else "sessions"}"
                    } else {
                        "@${user.username} has no active sessions"
                    },
                )
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to sign out devices")
            }
        }
    }

    fun adminDeleteUser(user: AdminUserSummary) {
        viewModelScope.launch {
            try {
                container.api.adminDeleteUser(user.id)
                showToast("Deleted @${user.username}")
                loadAdminData()
            } catch (e: Exception) {
                showToast(e.message ?: "Failed to delete user")
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PiksViewModel(container) as T
    }
}
