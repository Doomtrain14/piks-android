package com.piks.android.data.upload

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.piks.android.PiksApplication
import com.piks.android.data.api.ApiException
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager job that checks for unread shared album chat messages/replies/reactions
 * even when Piks is backgrounded or closed, posting native Android system notifications.
 */
class NotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PiksApplication ?: return Result.success()
        val container = app.container
        container.ensureServerUrlLoaded()
        if (!container.cookieJar.hasSessionCookie()) return Result.success()
        val serverUrl = container.settingsStore.getServerUrl()
        if (serverUrl.isBlank()) return Result.success()
        val currentUserId = container.settingsStore.getCachedUserProfile(serverUrl)?.id

        try {
            val res = container.api.listNotifications(unreadOnly = true, limit = 30)
            for (notif in res.notifications.asReversed()) {
                UploadNotifications.deliverAlbumActivity(
                    context = applicationContext,
                    notif = notif,
                    selfUserId = currentUserId,
                    suppressForOpenChat = false,
                )
            }
        } catch (_: ApiException) {
            // Ignore 401/404 or server errors until next cycle
        } catch (_: Throwable) {
            // Ignore transient offline errors
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "piks_social_notification_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<NotificationSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
