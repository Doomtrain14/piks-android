package com.piks.android.data.realtime

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.piks.android.data.DiagnosticLogger
import com.piks.android.data.api.AlbumActivityNotification
import com.piks.android.data.api.ApiException
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.api.RealtimeServerEvent
import com.piks.android.data.api.SessionCookieJar
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.upload.UploadNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Process-wide connection to `GET /api/events/stream`.
 *
 * The chat UI and [MessageListenerService] share this one connection ("holders"), and every incoming
 * notification is posted to the system tray from here exactly once. Missed notifications are caught up
 * on every (re)connect, and a network switch triggers an immediate reconnect instead of waiting for
 * the old socket to time out.
 */
class RealtimeMessageHub(
    private val appContext: Context,
    private val api: PiksApiClient,
    private val cookieJar: SessionCookieJar,
    private val settingsStore: SettingsStore,
    private val diagnostics: DiagnosticLogger,
    private val scope: CoroutineScope,
) {
    private val _events = MutableSharedFlow<RealtimeServerEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeServerEvent> = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    @Volatile
    var currentUserId: String? = null

    /** Album whose chat sheet is open; its messages are not alerted while the app is in the foreground. */
    @Volatile
    var activeChatAlbumId: String? = null

    @Volatile
    var appInForeground: Boolean = false

    private val lock = Any()
    private val holders = mutableSetOf<String>()
    private var streamJob: Job? = null

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var networkPrimed = false
    @Volatile private var lastNetwork: Network? = null

    fun acquire(holder: String) {
        synchronized(lock) {
            holders.add(holder)
            if (streamJob?.isActive != true) {
                streamJob = scope.launch { runLoop() }
            }
        }
        registerNetworkCallback()
    }

    fun release(holder: String) {
        synchronized(lock) {
            holders.remove(holder)
            if (holders.isNotEmpty()) return
            streamJob?.cancel()
            streamJob = null
        }
        _connected.value = false
        unregisterNetworkCallback()
    }

    fun releaseAll() {
        synchronized(lock) {
            holders.clear()
            streamJob?.cancel()
            streamJob = null
        }
        _connected.value = false
        currentUserId = null
        unregisterNetworkCallback()
    }

    /** Drops the current socket and reconnects right away, skipping any backoff delay. */
    fun reconnectNow() {
        synchronized(lock) {
            if (holders.isEmpty()) return
            streamJob?.cancel()
            streamJob = scope.launch { runLoop() }
        }
    }

    private suspend fun runLoop() {
        var backoffMs = 2_000L
        while (currentCoroutineContext().isActive) {
            if (!cookieJar.hasSessionCookie()) {
                _connected.value = false
                delay(15_000L)
                continue
            }
            resolveCurrentUserId()
            catchUpMissed()
            try {
                diagnostics.log("SSE", "Connecting to /api/events/stream")
                api.streamRealtimeEvents { evt ->
                    when (evt.type) {
                        "connected" -> {
                            backoffMs = 2_000L
                            _connected.value = true
                            diagnostics.log("SSE", "Connected live")
                        }
                        "notification" -> {
                            _connected.value = true
                            evt.notification?.let { deliver(it) }
                            _events.tryEmit(evt)
                        }
                        else -> {
                            _connected.value = true
                            _events.tryEmit(evt)
                        }
                    }
                }
                diagnostics.log("SSE", "Stream closed by server")
            } catch (e: CancellationException) {
                _connected.value = false
                throw e
            } catch (e: ApiException) {
                _connected.value = false
                diagnostics.log("SSE", "Stream rejected (HTTP ${e.status})")
                if (e.status == 401 || e.status == 403 || e.status == 404) {
                    delay(60_000L)
                    continue
                }
            } catch (e: Throwable) {
                diagnostics.log("SSE", "Disconnected (${e.javaClass.simpleName}), retrying in ${backoffMs / 1000}s")
            }
            _connected.value = false
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
        }
    }

    private suspend fun resolveCurrentUserId() {
        if (!currentUserId.isNullOrBlank()) return
        runCatching {
            val serverUrl = settingsStore.getServerUrl()
            if (serverUrl.isNotBlank()) {
                currentUserId = settingsStore.getCachedUserProfile(serverUrl)?.id
            }
        }
    }

    /** Posts anything that arrived while the stream was down (oldest first). */
    private suspend fun catchUpMissed() {
        runCatching {
            val res = api.listNotifications(unreadOnly = true, limit = 30)
            res.notifications.asReversed().forEach { deliver(it) }
        }
    }

    private fun deliver(notif: AlbumActivityNotification) {
        val openChat = activeChatAlbumId
        val suppress = appInForeground && openChat != null && openChat == notif.albumId
        UploadNotifications.deliverAlbumActivity(
            context = appContext,
            notif = notif,
            selfUserId = currentUserId,
            suppressForOpenChat = suppress,
        )
    }

    private fun registerNetworkCallback() {
        synchronized(lock) {
            if (networkCallback != null) return
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (!networkPrimed) {
                        networkPrimed = true
                        lastNetwork = network
                        return
                    }
                    if (network != lastNetwork || !_connected.value) {
                        lastNetwork = network
                        diagnostics.log("SSE", "Network changed, reconnecting")
                        reconnectNow()
                    }
                }
            }
            try {
                cm.registerDefaultNetworkCallback(cb)
                networkCallback = cb
            } catch (_: Throwable) {
            }
        }
    }

    private fun unregisterNetworkCallback() {
        synchronized(lock) {
            val cb = networkCallback ?: return
            networkCallback = null
            networkPrimed = false
            lastNetwork = null
            try {
                val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Throwable) {
            }
        }
    }
}
