package com.piks.android.data.upload

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.piks.android.data.prefs.BackupSettings

enum class MediaPermissionLevel {
    FULL,
    PARTIAL,
    DENIED,
}

enum class BackupConditionBlocker {
    NONE,
    NO_NETWORK,
    WAITING_FOR_WIFI,
    WAITING_FOR_CHARGER,
    LOW_BATTERY,
}

enum class UploadWorkerState {
    IDLE,
    RUNNING,
    ENQUEUED,
    BLOCKED,
}

data class UploadWorkerDiagnostic(
    val state: UploadWorkerState = UploadWorkerState.IDLE,
    val runAttemptCount: Int = 0,
)

enum class BackupDiagnosticSeverity {
    HEALTHY,
    ACTIVE,
    WARNING,
    ERROR,
}

data class BackupDiagnosticBanner(
    val title: String,
    val subtitle: String,
    val severity: BackupDiagnosticSeverity,
)

/**
 * Evaluates device network, battery, and permission conditions for background auto-backup.
 * Explicitly checks TRANSPORT_WIFI / TRANSPORT_ETHERNET alongside NOT_METERED so VPN tunnels
 * (e.g. NetBird, WireGuard, Tailscale) over Wi-Fi are never falsely treated as cellular data.
 */
object BackupConditionEvaluator {

    fun evaluatePure(
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        batteryNotLow: Boolean,
        hasInternet: Boolean,
        hasWifiOrEthernet: Boolean,
        isUnmetered: Boolean,
        isCharging: Boolean,
        isBatteryLow: Boolean,
    ): BackupConditionBlocker {
        if (!hasInternet) return BackupConditionBlocker.NO_NETWORK
        if (wifiOnly && !(hasWifiOrEthernet || isUnmetered)) {
            return BackupConditionBlocker.WAITING_FOR_WIFI
        }
        if (chargingOnly && !isCharging) {
            return BackupConditionBlocker.WAITING_FOR_CHARGER
        }
        if (batteryNotLow && isBatteryLow) {
            return BackupConditionBlocker.LOW_BATTERY
        }
        return BackupConditionBlocker.NONE
    }

    fun evaluate(context: Context, settings: BackupSettings): BackupConditionBlocker {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val activeCaps = active?.let { cm.getNetworkCapabilities(it) }

        val hasInternet = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isUnmetered = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val hasWifiOrEthernet = hasWifiOrEthernetTransport(cm, activeCaps)
        val (charging, batteryLow) = readBatteryState(context)

        return evaluatePure(
            wifiOnly = settings.wifiOnly,
            chargingOnly = settings.chargingOnly,
            batteryNotLow = settings.batteryNotLow,
            hasInternet = hasInternet,
            hasWifiOrEthernet = hasWifiOrEthernet,
            isUnmetered = isUnmetered,
            isCharging = charging,
            isBatteryLow = batteryLow,
        )
    }

    fun hasWifiOrEthernetTransport(
        cm: ConnectivityManager?,
        activeCaps: NetworkCapabilities? = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) },
    ): Boolean {
        if (activeCaps != null &&
            (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        ) {
            return true
        }
        // When a VPN (NetBird / WireGuard / Tailscale) is active, activeNetwork carries TRANSPORT_VPN
        // and may be marked metered even though the underlying transport is Wi-Fi.
        if (cm != null && activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
            @Suppress("DEPRECATION")
            val networks = try {
                cm.allNetworks
            } catch (_: Throwable) {
                emptyArray()
            }
            for (net in networks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun readBatteryState(context: Context): Pair<Boolean, Boolean> {
        val intent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Throwable) {
            null
        } ?: return false to false

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) (level * 100) / scale else 100
        val isBatteryLow = !isCharging && pct <= 15
        return isCharging to isBatteryLow
    }

    fun getMediaPermissionLevel(context: Context): MediaPermissionLevel {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fullImages = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES,
            ) == PackageManager.PERMISSION_GRANTED
            val fullVideos = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO,
            ) == PackageManager.PERMISSION_GRANTED
            if (fullImages || fullVideos) {
                MediaPermissionLevel.FULL
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                MediaPermissionLevel.PARTIAL
            } else {
                MediaPermissionLevel.DENIED
            }
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) MediaPermissionLevel.FULL else MediaPermissionLevel.DENIED
        }
    }

    fun resolveDiagnosticBanner(
        autoBackupEnabled: Boolean,
        alwaysOnMonitor: Boolean,
        permissionLevel: MediaPermissionLevel,
        enabledFolderCount: Int,
        pendingCount: Int,
        pausedVaultCount: Int,
        failedCount: Int,
        blocker: BackupConditionBlocker,
        worker: UploadWorkerDiagnostic,
    ): BackupDiagnosticBanner {
        if (worker.state == UploadWorkerState.RUNNING && pendingCount > 0) {
            return BackupDiagnosticBanner(
                title = "Uploading $pendingCount ${if (pendingCount == 1) "item" else "items"}",
                subtitle = "Background upload is actively syncing to your Piks server.",
                severity = BackupDiagnosticSeverity.ACTIVE,
            )
        }

        if (pausedVaultCount > 0) {
            return BackupDiagnosticBanner(
                title = "Paused · Vault Locked ($pausedVaultCount)",
                subtitle = "Unlock your Vault or enable Android Keystore background encryption to resume.",
                severity = BackupDiagnosticSeverity.WARNING,
            )
        }

        if (autoBackupEnabled && permissionLevel == MediaPermissionLevel.PARTIAL) {
            return BackupDiagnosticBanner(
                title = "Partial Photo Access Granted",
                subtitle = "Android 'Selected photos' blocks automatic detection of new camera shots. Grant 'Allow all' for Auto-Backup.",
                severity = BackupDiagnosticSeverity.WARNING,
            )
        }

        if (autoBackupEnabled && permissionLevel == MediaPermissionLevel.DENIED) {
            return BackupDiagnosticBanner(
                title = "Media Permission Needed",
                subtitle = "Grant photo & video access so Piks can monitor your folders.",
                severity = BackupDiagnosticSeverity.WARNING,
            )
        }

        if (autoBackupEnabled && enabledFolderCount == 0) {
            return BackupDiagnosticBanner(
                title = "No Device Folders Selected",
                subtitle = "Select at least one folder below (e.g. Camera) to back up automatically.",
                severity = BackupDiagnosticSeverity.WARNING,
            )
        }

        if (pendingCount > 0) {
            return when (blocker) {
                BackupConditionBlocker.NO_NETWORK -> BackupDiagnosticBanner(
                    title = "Waiting for Internet ($pendingCount queued)",
                    subtitle = "Uploads will start automatically as soon as your device reconnects.",
                    severity = BackupDiagnosticSeverity.WARNING,
                )
                BackupConditionBlocker.WAITING_FOR_WIFI -> BackupDiagnosticBanner(
                    title = "Waiting for Wi-Fi ($pendingCount queued)",
                    subtitle = "Wi-Fi only is enabled. Tap Back Up Now to upload over cellular, or connect to Wi-Fi.",
                    severity = BackupDiagnosticSeverity.WARNING,
                )
                BackupConditionBlocker.WAITING_FOR_CHARGER -> BackupDiagnosticBanner(
                    title = "Waiting for Charger ($pendingCount queued)",
                    subtitle = "Only while charging is enabled. Plug in your phone or tap Back Up Now.",
                    severity = BackupDiagnosticSeverity.WARNING,
                )
                BackupConditionBlocker.LOW_BATTERY -> BackupDiagnosticBanner(
                    title = "Paused · Low Battery ($pendingCount queued)",
                    subtitle = "Waiting for battery level to recover or charger to be connected.",
                    severity = BackupDiagnosticSeverity.WARNING,
                )
                BackupConditionBlocker.NONE -> {
                    val retryNote = if (worker.runAttemptCount > 0) {
                        "Retrying automatically (attempt ${worker.runAttemptCount + 1})…"
                    } else {
                        "Scheduled with Android — starting shortly."
                    }
                    BackupDiagnosticBanner(
                        title = "$pendingCount ${if (pendingCount == 1) "item" else "items"} queued",
                        subtitle = retryNote,
                        severity = BackupDiagnosticSeverity.ACTIVE,
                    )
                }
            }
        }

        if (failedCount > 0) {
            return BackupDiagnosticBanner(
                title = "$failedCount ${if (failedCount == 1) "upload" else "uploads"} failed",
                subtitle = "Open Upload Queue to inspect errors or retry failed items.",
                severity = BackupDiagnosticSeverity.ERROR,
            )
        }

        if (!autoBackupEnabled) {
            return BackupDiagnosticBanner(
                title = "Auto-Backup is Off",
                subtitle = "Manual and Share-sheet uploads still run reliably in the background.",
                severity = BackupDiagnosticSeverity.HEALTHY,
            )
        }

        val monitorLabel = if (alwaysOnMonitor) "Always-On instant monitor active" else "Watching $enabledFolderCount ${if (enabledFolderCount == 1) "folder" else "folders"}"
        val conditionHint = when (blocker) {
            BackupConditionBlocker.WAITING_FOR_WIFI -> " · Waiting for Wi-Fi for next shot"
            BackupConditionBlocker.WAITING_FOR_CHARGER -> " · Waiting for charger"
            BackupConditionBlocker.NO_NETWORK -> " · Offline"
            else -> ""
        }
        return BackupDiagnosticBanner(
            title = "Up to Date",
            subtitle = "$monitorLabel$conditionHint",
            severity = BackupDiagnosticSeverity.HEALTHY,
        )
    }
}
