package com.piks.android.data.upload

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.piks.android.PiksApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Opt-in lightweight foreground monitor service for aggressive OEM phones (Xiaomi, Samsung, OnePlus, etc.).
 * Keeps MediaStore ContentObserver and Wi-Fi reconnect detection alive 24/7 so new photos upload
 * immediately even when Piks is closed or swiped away from recents.
 */
class AlwaysOnBackupService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var mediaObserver: LiveMediaObserver? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var notificationLoopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = UploadNotifications.buildMonitorNotification(
            context = this,
            subtitle = "Watching device folders for new photos & videos",
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    UploadNotifications.NOTIFICATION_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(UploadNotifications.NOTIFICATION_ID_MONITOR, notification)
            }
        } catch (_: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = applicationContext as? PiksApplication
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            val container = app.container
            container.ensureServerUrlLoaded()
            val settings = container.settingsStore.backupSettingsFlow.first()
            if (!container.cookieJar.hasSessionCookie() ||
                !settings.autoBackupEnabled ||
                !settings.alwaysOnMonitor
            ) {
                stopSelf()
                return@launch
            }

            if (mediaObserver == null) {
                mediaObserver = LiveMediaObserver(
                    context = applicationContext,
                    scope = serviceScope,
                    onMediaChanged = {
                        container.uploadScheduler.triggerIncrementalBackupScan()
                    },
                )
            }
            mediaObserver?.start(includeVideos = settings.includeVideos)
            registerWifiWakeup(container)
            startNotificationLoop(container)
        }

        return START_STICKY
    }

    private fun startNotificationLoop(container: com.piks.android.AppContainer) {
        if (notificationLoopJob?.isActive == true) return
        notificationLoopJob = serviceScope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                if (!container.cookieJar.hasSessionCookie()) {
                    delay(15_000L)
                    continue
                }
                val serverUrl = container.settingsStore.getServerUrl()
                val selfId = if (serverUrl.isNotBlank()) {
                    container.settingsStore.getCachedUserProfile(serverUrl)?.id
                } else {
                    null
                }
                // Deliver any missed notifications first
                runCatching {
                    val res = container.api.listNotifications(unreadOnly = true, limit = 30)
                    for (notif in res.notifications) {
                        if (notif.isRead) continue
                        if (selfId != null && notif.actorUserId == selfId) continue
                        if (!UploadNotifications.hasSeen(applicationContext, notif.id)) {
                            UploadNotifications.notifyAlbumComment(
                                context = applicationContext,
                                albumId = notif.albumId,
                                albumName = notif.albumName.ifBlank { "Shared album" },
                                senderName = notif.actorDisplayName.ifBlank { "Member" },
                                messagePreview = notif.messagePreview,
                                isReply = notif.type == "album_reply" || notif.type == "reply",
                                notificationId = notif.id,
                            )
                        }
                    }
                }
                // Then hold a real-time SSE stream for instant background delivery
                try {
                    container.api.streamRealtimeEvents { evt ->
                        if (evt.type == "connected") {
                            backoffMs = 2_000L
                        } else if (evt.type == "notification") {
                            val notif = evt.notification ?: return@streamRealtimeEvents
                            if (notif.isRead) return@streamRealtimeEvents
                            if (selfId != null && notif.actorUserId == selfId) return@streamRealtimeEvents
                            if (!UploadNotifications.hasSeen(applicationContext, notif.id)) {
                                UploadNotifications.notifyAlbumComment(
                                    context = applicationContext,
                                    albumId = notif.albumId,
                                    albumName = notif.albumName.ifBlank { "Shared album" },
                                    senderName = notif.actorDisplayName.ifBlank { "Member" },
                                    messagePreview = notif.messagePreview,
                                    isReply = notif.type == "album_reply" || notif.type == "reply",
                                    notificationId = notif.id,
                                )
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Reconnect with backoff
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            }
        }
    }

    private fun registerWifiWakeup(container: com.piks.android.AppContainer) {
        if (networkCallback != null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            connectivityManager = cm
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    wakeIfEligible(container)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    ) {
                        wakeIfEligible(container)
                    }
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Throwable) {
        }
    }

    private fun wakeIfEligible(container: com.piks.android.AppContainer) {
        serviceScope.launch {
            val settings = container.settingsStore.getBackupSettings()
            if (!settings.autoBackupEnabled || !container.cookieJar.hasSessionCookie()) return@launch
            val pending = container.database.uploadQueueDao().getRunnableTasks()
            if (pending.isNotEmpty() &&
                BackupConditionEvaluator.evaluate(applicationContext, settings) == BackupConditionBlocker.NONE
            ) {
                container.uploadScheduler.wakeUploadWorkerIfIdle(
                    respectBackupConstraints = true,
                    forceImmediate = false,
                )
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 (API 35) enforces a dataSync FGS time limit; stop cleanly so OS never raises RemoteServiceException
        stopSelf()
    }

    override fun onDestroy() {
        mediaObserver?.stop()
        mediaObserver = null
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (_: Throwable) {
        }
        networkCallback = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.piks.android.action.START_ALWAYS_ON_MONITOR"
        private const val ACTION_STOP = "com.piks.android.action.STOP_ALWAYS_ON_MONITOR"

        fun sync(context: Context, shouldRun: Boolean, allowStart: Boolean = true) {
            if (shouldRun) {
                if (allowStart) start(context)
            } else {
                stop(context)
            }
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, AlwaysOnBackupService::class.java).setAction(ACTION_START)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                // On Android 12+ background start restrictions, fall back gracefully to WorkManager ContentUriTrigger
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AlwaysOnBackupService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
