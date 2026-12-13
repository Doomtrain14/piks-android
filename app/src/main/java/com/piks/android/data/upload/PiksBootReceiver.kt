package com.piks.android.data.upload

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.piks.android.PiksApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Re-arms Piks auto-backup schedules and resumes any pending background upload queue items
 * after a device reboot or app update without requiring the user to reopen the app.
 */
class PiksBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val app = context.applicationContext as? PiksApplication ?: return
        val pendingResult = goAsync()
        app.container.appScope.launch {
            try {
                app.container.ensureServerUrlLoaded()
                if (!app.container.cookieJar.hasSessionCookie()) return@launch
                // Boot/update broadcasts may start the specialUse message listener from the background
                app.container.syncMessageListener(allowStart = true)
                val backupSettings = app.container.settingsStore.backupSettingsFlow.first()
                app.container.syncLiveBackupMonitors(
                    autoBackupEnabled = backupSettings.autoBackupEnabled,
                    includeVideos = backupSettings.includeVideos,
                    alwaysOnMonitor = backupSettings.alwaysOnMonitor,
                    allowStartForegroundService = false,
                )
                if (backupSettings.autoBackupEnabled) {
                    app.container.uploadScheduler.syncAutoBackupSchedules(
                        settings = backupSettings,
                        resetContentObserver = false,
                    )
                }
                if (app.container.database.uploadQueueDao().getRunnableTasks().isNotEmpty()) {
                    app.container.uploadScheduler.wakeUploadWorkerIfIdle(
                        respectBackupConstraints = true,
                        forceImmediate = false,
                    )
                }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
