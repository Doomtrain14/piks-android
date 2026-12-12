package com.piks.android

import android.app.Application
import com.piks.android.data.upload.UploadNotifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PiksApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UploadNotifications.ensureChannels(this)

        // Warm cached server URL, re-arm auto-backup schedules, and resume any interrupted background uploads
        container.appScope.launch {
            try {
                val url = container.settingsStore.getServerUrl()
                container.updateCachedServerUrl(url)
                if (container.cookieJar.hasSessionCookie()) {
                    val backupSettings = container.settingsStore.backupSettingsFlow.first()
                    container.syncLiveBackupMonitors(
                        autoBackupEnabled = backupSettings.autoBackupEnabled,
                        includeVideos = backupSettings.includeVideos,
                        alwaysOnMonitor = backupSettings.alwaysOnMonitor,
                        allowStartForegroundService = false,
                    )
                    if (backupSettings.autoBackupEnabled) {
                        container.uploadScheduler.syncAutoBackupSchedules(
                            settings = backupSettings,
                            resetContentObserver = false,
                        )
                    }
                    if (container.database.uploadQueueDao().getRunnableTasks().isNotEmpty()) {
                        container.uploadScheduler.wakeUploadWorkerIfIdle(
                            respectBackupConstraints = true,
                            forceImmediate = false,
                        )
                    }
                }
            } catch (_: Throwable) {
                // Never allow background scheduler initialization to crash app startup
            }
        }
    }
}
