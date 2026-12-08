package com.piks.android.data.upload

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.piks.android.data.db.PiksDatabase
import com.piks.android.data.db.UploadOrigin
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Coordinates manual/Share-sheet background upload queuing and automatic MediaStore folder backup.
 */
class BackgroundUploadScheduler(
    private val context: Context,
    private val db: PiksDatabase,
    private val settingsStore: SettingsStore,
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    suspend fun enqueueManualUris(
        uris: List<Uri>,
        encrypt: Boolean,
        uploadQuality: UploadQuality,
        storageSaverTarget: StorageSaverTarget,
        albumId: String?,
        origin: String = UploadOrigin.MANUAL,
        copyToCache: Boolean = true,
    ): Int = withContext(Dispatchers.IO) {
        val tasks = mutableListOf<UploadTaskEntity>()
        val cacheDir = File(context.cacheDir, "piks_upload_queue").apply { mkdirs() }
        val now = System.currentTimeMillis()

        for (uri in uris) {
            val meta = MediaMetadataExtractor.resolveUriMeta(context, uri) ?: continue
            var targetUriString = uri.toString()
            var actualSize = meta.fileSize
            var isLocalCopy = false

            // Copy transient picker/share URIs into app cache so WorkManager can still read them
            // after the activity closes and temporary URI grants expire.
            if (copyToCache) {
                val safeExt = meta.displayName.substringAfterLast('.', "bin").take(10)
                val dest = File(cacheDir, "${UUID.randomUUID()}.$safeExt")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (dest.exists() && dest.length() > 0L) {
                        targetUriString = Uri.fromFile(dest).toString()
                        actualSize = dest.length()
                        isLocalCopy = true
                    } else {
                        dest.delete()
                    }
                } catch (_: Exception) {
                    dest.delete()
                }
            }

            if (actualSize <= 0L) continue
            val mediaStoreMatch = resolveMediaStoreMatch(
                uri = uri,
                displayName = meta.displayName,
                fileSize = actualSize,
                mediaType = meta.mediaType,
            )
            val shouldCompress = uploadQuality == UploadQuality.STORAGE_SAVER && when (storageSaverTarget) {
                StorageSaverTarget.BOTH -> true
                StorageSaverTarget.IMAGES_ONLY -> meta.mediaType == "photo"
                StorageSaverTarget.VIDEOS_ONLY -> meta.mediaType == "video"
            }
            tasks += UploadTaskEntity(
                uriString = targetUriString,
                displayName = meta.displayName,
                mimeType = meta.mimeType,
                mediaType = meta.mediaType,
                fileSize = actualSize,
                mediaStoreId = mediaStoreMatch?.first,
                dateModifiedSec = mediaStoreMatch?.second ?: 0L,
                encrypt = encrypt,
                compress = shouldCompress,
                albumId = albumId?.takeIf { it.isNotBlank() },
                origin = origin,
                status = UploadTaskStatus.QUEUED,
                totalBytes = actualSize,
                isLocalCacheCopy = isLocalCopy,
                createdAtMs = now,
                updatedAtMs = now,
            )
        }

        if (tasks.isNotEmpty()) {
            db.uploadQueueDao().insertAll(tasks)
            enqueueUploadWorker(respectBackupConstraints = false)
        }
        tasks.size
    }

    suspend fun enqueueUploadWorker(
        respectBackupConstraints: Boolean,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE,
    ) {
        val settings = settingsStore.getBackupSettings()
        val constraints = if (respectBackupConstraints) {
            Constraints.Builder()
                .setRequiredNetworkType(
                    if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
                )
                .setRequiresCharging(settings.chargingOnly)
                .setRequiresBatteryNotLow(settings.batteryNotLow)
                .build()
        } else {
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        }

        val builder = OneTimeWorkRequestBuilder<UploadQueueWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)

        if (!respectBackupConstraints) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        workManager.enqueueUniqueWork(
            WORK_UPLOAD_QUEUE,
            policy,
            builder.build(),
        )
        scheduleQueueWatchdog()
    }

    /**
     * Safe recovery call for Application start, BootReceiver, and AutoBackupScanWorker:
     * keeps any currently active upload worker running while starting one if killed/missing.
     */
    suspend fun ensureUploadWorkerRunning(respectBackupConstraints: Boolean) {
        enqueueUploadWorker(
            respectBackupConstraints = respectBackupConstraints,
            policy = ExistingWorkPolicy.KEEP,
        )
    }

    /**
     * Periodic 15-minute safety net so any upload worker killed by aggressive OEM battery killers
     * automatically resumes draining queued items even when the app stays closed.
     */
    fun scheduleQueueWatchdog() {
        val watchdog = PeriodicWorkRequestBuilder<UploadQueueWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_UPLOAD_WATCHDOG,
            ExistingPeriodicWorkPolicy.KEEP,
            watchdog,
        )
    }

    suspend fun syncAutoBackupSchedules(settings: BackupSettings) {
        if (!settings.autoBackupEnabled) {
            workManager.cancelUniqueWork(WORK_AUTO_SCAN_PERIODIC)
            workManager.cancelUniqueWork(WORK_AUTO_SCAN_CONTENT_TRIGGER)
            return
        }

        // 1. Periodic fallback sweep every 15 minutes
        val periodicConstraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresCharging(settings.chargingOnly)
            .setRequiresBatteryNotLow(settings.batteryNotLow)
            .build()

        val periodicReq = PeriodicWorkRequestBuilder<AutoBackupScanWorker>(
            15,
            TimeUnit.MINUTES,
        )
            .setConstraints(periodicConstraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_AUTO_SCAN_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicReq,
        )

        // 2. Real-time MediaStore ContentUriTrigger so new camera shots upload promptly
        scheduleContentUriObserver(settings)
    }

    fun scheduleContentUriObserver(settings: BackupSettings) {
        if (!settings.autoBackupEnabled) return
        val builder = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(60, TimeUnit.SECONDS)
        if (settings.includeVideos) {
            builder.addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
        }

        val triggerReq = OneTimeWorkRequestBuilder<AutoBackupScanWorker>()
            .setConstraints(builder.build())
            .setInputData(workDataOf(AutoBackupScanWorker.KEY_FROM_CONTENT_TRIGGER to true))
            .build()

        workManager.enqueueUniqueWork(
            WORK_AUTO_SCAN_CONTENT_TRIGGER,
            ExistingWorkPolicy.REPLACE,
            triggerReq,
        )
    }

    fun triggerImmediateBackupScan() {
        val req = OneTimeWorkRequestBuilder<AutoBackupScanWorker>()
            .setInputData(workDataOf(AutoBackupScanWorker.KEY_FORCE_IMMEDIATE to true))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        workManager.enqueueUniqueWork(
            WORK_AUTO_SCAN_NOW,
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }

    suspend fun retryAllFailedAndPaused() {
        val updated = db.uploadQueueDao().requeueFailedAndPaused()
        if (updated > 0) {
            enqueueUploadWorker(respectBackupConstraints = false)
        }
    }

    suspend fun resumeVaultPausedIfUnlocked() {
        val updated = db.uploadQueueDao().resumeVaultPaused()
        if (updated > 0) {
            enqueueUploadWorker(respectBackupConstraints = false)
        }
    }

    fun cancelActiveUploads() {
        workManager.cancelUniqueWork(WORK_UPLOAD_QUEUE)
    }

    /**
     * Resolves a manual picker / Share-sheet URI back to its real MediaStore (_ID, DATE_MODIFIED)
     * so uploaded files are tracked in backed_up_media, skipped by Auto-Backup, and eligible for Free Up Space.
     */
    private fun resolveMediaStoreMatch(
        uri: Uri,
        displayName: String,
        fileSize: Long,
        mediaType: String,
    ): Pair<Long, Long>? {
        val resolver = context.contentResolver
        // 1. Direct MediaStore external URI (e.g. content://media/external/images/media/123)
        if (uri.authority == MediaStore.AUTHORITY && uri.path?.contains("/external/") == true) {
            try {
                val id = ContentUris.parseId(uri)
                if (id > 0L) {
                    var dateModified = 0L
                    resolver.query(
                        uri,
                        arrayOf(MediaStore.MediaColumns.DATE_MODIFIED),
                        null,
                        null,
                        null,
                    )?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) {
                            dateModified = c.getLong(0)
                        }
                    }
                    return Pair(id, dateModified)
                }
            } catch (_: Exception) {
            }
        }

        // 2. Photo Picker / FileProvider / Share URI: look up an unambiguous (DISPLAY_NAME, SIZE) match in MediaStore
        if (displayName.isBlank() || fileSize <= 0L) return null
        val collection = if (mediaType == "video") {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        return try {
            resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_MODIFIED),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.SIZE} = ?",
                arrayOf(displayName, fileSize.toString()),
                null,
            )?.use { c ->
                if (c.count == 1 && c.moveToFirst()) {
                    val id = c.getLong(0)
                    val dateModified = if (!c.isNull(1)) c.getLong(1) else 0L
                    Pair(id, dateModified)
                } else {
                    null
                }
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val WORK_UPLOAD_QUEUE = "piks_upload_queue_worker"
        private const val WORK_UPLOAD_WATCHDOG = "piks_upload_queue_watchdog"
        private const val WORK_AUTO_SCAN_PERIODIC = "piks_auto_backup_periodic"
        private const val WORK_AUTO_SCAN_CONTENT_TRIGGER = "piks_auto_backup_content_trigger"
        private const val WORK_AUTO_SCAN_NOW = "piks_auto_backup_now"
    }
}
