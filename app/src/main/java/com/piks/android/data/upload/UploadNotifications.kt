package com.piks.android.data.upload

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.piks.android.MainActivity

object UploadNotifications {
    const val CHANNEL_PROGRESS = "piks_upload_progress"
    const val CHANNEL_ALERTS = "piks_upload_alerts"
    const val CHANNEL_DOWNLOADS = "piks_downloads"
    const val CHANNEL_SOCIAL = "piks_shared_album_chat"
    const val CHANNEL_MONITOR = "piks_backup_monitor"
    const val NOTIFICATION_ID_PROGRESS = 4201
    const val NOTIFICATION_ID_SUMMARY = 4202
    const val NOTIFICATION_ID_VAULT_LOCKED = 4203
    const val NOTIFICATION_ID_MONITOR = 4204
    const val NOTIFICATION_ID_DOWNLOAD_SUMMARY = 4205
    const val NOTIFICATION_ID_CHAT_BASE = 4300

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            "Background Uploads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows active progress while Piks uploads photos and videos in the background"
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Backup Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts for completed backups or encrypted uploads waiting for Vault unlock"
        }

        val downloadsChannel = NotificationChannel(
            CHANNEL_DOWNLOADS,
            "Downloads",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications when photo and video downloads finish saving to device"
        }

        val socialChannel = NotificationChannel(
            CHANNEL_SOCIAL,
            "Shared Album Messages",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifications when members comment, reply, or react in shared albums"
        }

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Instant Backup Monitor",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Silent persistent monitor for instant photo & video backup detection"
            setShowBadge(false)
        }

        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(alertsChannel)
        manager.createNotificationChannel(downloadsChannel)
        manager.createNotificationChannel(socialChannel)
        manager.createNotificationChannel(monitorChannel)
    }

    fun buildMonitorNotification(context: Context, subtitle: String): Notification {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_upload_queue", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Piks Instant Backup")
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .build()
    }

    fun buildForegroundInfo(
        context: Context,
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean = false,
    ): ForegroundInfo {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_upload_queue", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progress.coerceIn(0, 100), indeterminate)
            .setContentIntent(openIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    fun notifySummary(context: Context, uploaded: Int, skippedDuplicates: Int, failed: Int) {
        if (uploaded == 0 && failed == 0) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_upload_queue", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            failed > 0 && uploaded > 0 -> "Backed up $uploaded, $failed failed"
            failed > 0 -> "$failed upload${if (failed == 1) "" else "s"} failed"
            else -> "Backed up $uploaded ${if (uploaded == 1) "item" else "items"} to Piks"
        }
        val subtitle = buildList {
            if (uploaded > 0) add("$uploaded uploaded")
            if (skippedDuplicates > 0) add("$skippedDuplicates duplicates skipped")
            if (failed > 0) add("$failed failed — tap to retry")
        }.joinToString(" · ")

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(
                if (failed > 0) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_upload_done,
            )
            .setContentTitle(title)
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            manager.notify(NOTIFICATION_ID_SUMMARY, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    fun notifyVaultLocked(context: Context) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_vault_unlock", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Encrypted backup paused")
            .setContentText("Unlock your Piks Vault or enable background encrypted backup in Settings.")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            manager.notify(NOTIFICATION_ID_VAULT_LOCKED, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    fun notifyDownloadSummary(
        context: Context,
        saved: Int,
        failed: Int,
        singleFilename: String? = null,
    ) {
        if (saved == 0 && failed == 0) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = PendingIntent.getActivity(
            context,
            4,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_downloads_queue", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            failed > 0 && saved > 0 -> "Downloaded $saved, $failed failed"
            failed > 0 -> "$failed download${if (failed == 1) "" else "s"} failed"
            saved == 1 -> "Download complete"
            else -> "Downloaded $saved items to Piks"
        }
        val subtitle = when {
            saved == 1 && failed == 0 && !singleFilename.isNullOrBlank() -> "$singleFilename saved to Downloads/Piks"
            else -> buildList {
                if (saved > 0) add("$saved saved to Downloads/Piks")
                if (failed > 0) add("$failed failed — tap to retry")
            }.joinToString(" · ")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(
                if (failed > 0) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_download_done,
            )
            .setContentTitle(title)
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            manager.notify(NOTIFICATION_ID_DOWNLOAD_SUMMARY, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    private const val PREFS_SEEN_NOTIFS = "piks_seen_social_notifs"
    private const val KEY_SEEN_IDS = "seen_ids_csv"
    private const val MAX_SEEN_IDS = 200
    private val seenLock = Any()

    fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun hasSeen(context: Context, id: String): Boolean {
        if (id.isBlank()) return true
        synchronized(seenLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_SEEN_NOTIFS, Context.MODE_PRIVATE)
            return prefs.getString(KEY_SEEN_IDS, "")
                .orEmpty()
                .split(',')
                .contains(id)
        }
    }

    /**
     * Persistently marks a server notification ID as seen across foreground polling,
     * WorkManager background sync, and AlwaysOnBackupService. Returns true only on first sight.
     */
    fun markSeenIfNew(context: Context, id: String): Boolean {
        if (id.isBlank()) return false
        synchronized(seenLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_SEEN_NOTIFS, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_SEEN_IDS, "")
                .orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .toMutableList()
            if (existing.contains(id)) return false
            existing.add(id)
            while (existing.size > MAX_SEEN_IDS) {
                existing.removeAt(0)
            }
            prefs.edit().putString(KEY_SEEN_IDS, existing.joinToString(",")).apply()
            return true
        }
    }

    fun clearSeenNotifications(context: Context) {
        synchronized(seenLock) {
            context.applicationContext
                .getSharedPreferences(PREFS_SEEN_NOTIFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_SEEN_IDS)
                .apply()
        }
    }

    /**
     * Posts a high-priority system notification for a shared album message/reply/reaction.
     * Returns true only when permission is granted and the OS accepted the notification.
     */
    fun notifyAlbumComment(
        context: Context,
        albumId: String,
        albumName: String,
        senderName: String,
        messagePreview: String,
        isReply: Boolean = false,
        notificationId: String? = null,
    ): Boolean {
        if (!canPostNotifications(context)) return false
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = NOTIFICATION_ID_CHAT_BASE + (albumId.hashCode() and 0x7FFF) % 200

        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_album_chat_id", albumId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (isReply) "$senderName replied in $albumName" else "$senderName in $albumName"
        val body = messagePreview.ifBlank { "New message in shared album" }

        val notification = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        return try {
            manager.notify(notifId, notification)
            if (!notificationId.isNullOrBlank()) {
                markSeenIfNew(context, notificationId)
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
