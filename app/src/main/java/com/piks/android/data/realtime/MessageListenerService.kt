package com.piks.android.data.realtime

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.piks.android.PiksApplication
import com.piks.android.data.upload.UploadNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the [RealtimeMessageHub] connection alive while Piks is in the
 * background. Without it Android freezes the cached app process within seconds, and shared album
 * messages only show up on the next 15-minute background sync. A self-hosted server has no Google
 * push (FCM), so this is the same approach ntfy and other self-hosted messengers use.
 *
 * Runs as `specialUse` on Android 14+ (no daily runtime cap, unlike `dataSync` on Android 15+).
 */
class MessageListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusJob: Job? = null
    private var holdingHub = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val app = applicationContext as? PiksApplication
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val hub = app.container.realtimeHub
        if (!enterForeground(hub.connected.value)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!holdingHub) {
            hub.acquire(HOLDER)
            holdingHub = true
        }
        if (statusJob?.isActive != true) {
            statusJob = serviceScope.launch {
                var last: Boolean? = null
                hub.connected.collect { connected ->
                    if (connected != last) {
                        last = connected
                        updateStatus(connected)
                    }
                }
            }
        }
        serviceScope.launch {
            app.container.ensureServerUrlLoaded()
            val enabled = app.container.settingsStore.getInstantMessagesEnabled()
            if (!enabled || !app.container.cookieJar.hasSessionCookie()) {
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun enterForeground(connected: Boolean): Boolean {
        val notification = UploadNotifications.buildListenerNotification(this, connected)
        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> startForeground(
                    UploadNotifications.NOTIFICATION_ID_LISTENER,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> startForeground(
                    UploadNotifications.NOTIFICATION_ID_LISTENER,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
                else -> startForeground(UploadNotifications.NOTIFICATION_ID_LISTENER, notification)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun updateStatus(connected: Boolean) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(
                UploadNotifications.NOTIFICATION_ID_LISTENER,
                UploadNotifications.buildListenerNotification(this, connected),
            )
        } catch (_: Throwable) {
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        if (holdingHub) {
            (applicationContext as? PiksApplication)?.container?.realtimeHub?.release(HOLDER)
            holdingHub = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val HOLDER = "message_listener_service"
        private const val ACTION_START = "com.piks.android.action.START_MESSAGE_LISTENER"
        private const val ACTION_STOP = "com.piks.android.action.STOP_MESSAGE_LISTENER"

        fun sync(context: Context, shouldRun: Boolean, allowStart: Boolean = true) {
            if (shouldRun) {
                if (allowStart) start(context)
            } else {
                stop(context)
            }
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, MessageListenerService::class.java).setAction(ACTION_START)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                // Background start not allowed right now; the next app open or boot starts it
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, MessageListenerService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
