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
            val url = container.settingsStore.getServerUrl()
            container.updateCachedServerUrl(url)
            if (container.cookieJar.hasSessionCookie()) {
                val backupSettings = container.settingsStore.backupSettingsFlow.first()
                if (backupSettings.autoBackupEnabled) {
                    container.uploadScheduler.syncAutoBackupSchedules(backupSettings)
                }
                if (container.database.uploadQueueDao().getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.ensureUploadWorkerRunning(respectBackupConstraints = false)
                }
            }
        }
    }
}
