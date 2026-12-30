package com.piks.android

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import coil3.ImageLoader
import com.piks.android.crypto.AndroidKeyStoreHelper
import com.piks.android.crypto.AppLockManager
import com.piks.android.crypto.VaultManager
import com.piks.android.data.DiagnosticLogger
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.api.SessionCookieJar
import com.piks.android.data.db.PiksDatabase
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.realtime.MessageListenerService
import com.piks.android.data.realtime.RealtimeMessageHub
import com.piks.android.data.upload.AlwaysOnBackupService
import com.piks.android.data.upload.BackgroundUploadScheduler
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.data.upload.LiveMediaObserver
import com.piks.android.data.upload.LocalSpaceCleaner
import com.piks.android.data.upload.UploadPipeline
import com.piks.android.media.FaceClusteringEngine
import com.piks.android.media.MediaDownloader
import com.piks.android.media.MediaPrefetcher
import com.piks.android.media.PiksMediaCache
import com.piks.android.media.PlaceNameResolver
import com.piks.android.media.SmartSearchEngine
import com.piks.android.media.buildPiksImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val keyStore = AndroidKeyStoreHelper(appContext)
    val diagnostics = DiagnosticLogger()
    val settingsStore = SettingsStore(appContext)
    val cookieJar = SessionCookieJar(keyStore)
    val appLockManager = AppLockManager(appContext, keyStore)

    @Volatile
    private var cachedServerUrl: String = ""

    @Volatile
    private var cachedMaxCacheBytes: Long = SettingsStore.DEFAULT_MAX_CACHE_MB * 1024L * 1024L

    @Volatile
    private var cachedMaxThumbCacheBytes: Long = SettingsStore.DEFAULT_MAX_THUMB_CACHE_MB * 1024L * 1024L

    val mediaCache = PiksMediaCache(
        rootDir = File(appContext.cacheDir, "piks_media_cache"),
        maxBytesProvider = { cachedMaxCacheBytes },
        maxThumbBytesProvider = { cachedMaxThumbCacheBytes },
    )

    /**
     * In-memory decoded HD bitmap cache (~44 MB) so recently viewed Lightbox photos reopen
     * in 0ms without re-decoding full JPEG bytes from disk or flashing "Loading HD".
     */
    val hdBitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(44 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    init {
        appScope.launch {
            settingsStore.serverUrlFlow.collect { url ->
                cachedServerUrl = url
            }
        }
        appScope.launch {
            settingsStore.maxCacheSizeMbFlow.collect { sizeMb ->
                val limit = sizeMb.toLong() * 1024L * 1024L
                cachedMaxCacheBytes = limit
                mediaCache.trimToLimit(limit)
            }
        }
        appScope.launch {
            settingsStore.maxThumbCacheSizeMbFlow.collect { sizeMb ->
                val limit = sizeMb.toLong() * 1024L * 1024L
                cachedMaxThumbCacheBytes = limit
                mediaCache.trimThumbToLimit(limit)
            }
        }
    }

    fun updateCachedServerUrl(url: String) {
        cachedServerUrl = SettingsStore.normalizeServerUrl(url)
    }

    /**
     * Ensures serverUrl is loaded from DataStore before background workers inspect api.baseUrl().
     */
    suspend fun ensureServerUrlLoaded(): String {
        if (cachedServerUrl.isNotBlank()) return cachedServerUrl
        val loaded = settingsStore.getServerUrl()
        cachedServerUrl = loaded
        return loaded
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            },
        )
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val api = PiksApiClient(okHttpClient) { cachedServerUrl }

    /** Single live connection shared by the chat UI and the background message listener service. */
    val realtimeHub = RealtimeMessageHub(
        appContext = appContext,
        api = api,
        cookieJar = cookieJar,
        settingsStore = settingsStore,
        diagnostics = diagnostics,
        scope = appScope,
    )

    /** Starts or stops the background message listener to match the setting and sign-in state. */
    fun syncMessageListener(allowStart: Boolean) {
        appScope.launch {
            val enabled = settingsStore.getInstantMessagesEnabled()
            MessageListenerService.sync(
                context = appContext,
                shouldRun = enabled && cookieJar.hasSessionCookie(),
                allowStart = allowStart,
            )
        }
    }
    val vaultManager = VaultManager(
        api = api,
        keyStore = keyStore,
        scope = appScope,
        onClearVaultDiskCache = {
            hdBitmapCache.evictAll()
            mediaCache.clearVaultCache()
        },
    )
    val database = PiksDatabase.build(appContext)
    val mediaScanner = DeviceMediaScanner(appContext)
    val localSpaceCleaner = LocalSpaceCleaner(appContext, database)
    val uploadPipeline = UploadPipeline(appContext, api, vaultManager, database)
    val uploadScheduler = BackgroundUploadScheduler(appContext, database, settingsStore)
    val liveMediaObserver = LiveMediaObserver(appContext, appScope) {
        if (cookieJar.hasSessionCookie()) {
            uploadScheduler.triggerIncrementalBackupScan()
        }
    }

    fun syncLiveBackupMonitors(
        autoBackupEnabled: Boolean,
        includeVideos: Boolean,
        alwaysOnMonitor: Boolean,
        allowStartForegroundService: Boolean = false,
    ) {
        val active = autoBackupEnabled && cookieJar.hasSessionCookie()
        if (active) {
            liveMediaObserver.start(includeVideos = includeVideos)
        } else {
            liveMediaObserver.stop()
        }
        AlwaysOnBackupService.sync(
            context = appContext,
            shouldRun = active && alwaysOnMonitor,
            allowStart = allowStartForegroundService,
        )
    }
    val mediaDownloader = MediaDownloader(appContext, api, vaultManager, mediaCache, diagnostics)
    val mediaPrefetcher = MediaPrefetcher(api, vaultManager, mediaCache, hdBitmapCache)
    val placeNameResolver = PlaceNameResolver(appContext, api)
    val smartSearch = SmartSearchEngine(
        context = appContext,
        okHttpClient = okHttpClient,
        api = api,
        vaultManager = vaultManager,
        mediaCache = mediaCache,
        db = database,
        settings = settingsStore,
        diagnostics = diagnostics,
        scope = appScope,
    )
    val faceClustering = FaceClusteringEngine(
        context = appContext,
        api = api,
        vaultManager = vaultManager,
        smartSearch = smartSearch,
        settingsStore = settingsStore,
        scope = appScope,
    )
    val imageLoader: ImageLoader = buildPiksImageLoader(appContext, api, vaultManager, mediaCache, diagnostics)

    private val _libraryRefreshEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val libraryRefreshEvents: SharedFlow<Unit> = _libraryRefreshEvents.asSharedFlow()

    fun notifyMediaLibraryChanged() {
        _libraryRefreshEvents.tryEmit(Unit)
    }
}
