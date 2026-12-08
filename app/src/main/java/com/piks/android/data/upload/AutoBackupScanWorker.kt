package com.piks.android.data.upload

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.piks.android.PiksApplication
import com.piks.android.data.db.UploadOrigin
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus

/**
 * Scans user-selected MediaStore folders for newly captured photos and videos,
 * filters out items already backed up or queued, enqueues new UploadTaskEntity items,
 * and schedules UploadQueueWorker.
 */
class AutoBackupScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as PiksApplication).container
        val settings = container.settingsStore.getBackupSettings()
        val forceImmediate = inputData.getBoolean(KEY_FORCE_IMMEDIATE, false)
        val fromContentTrigger = inputData.getBoolean(KEY_FROM_CONTENT_TRIGGER, false)

        container.ensureServerUrlLoaded()
        val queueDao = container.database.uploadQueueDao()

        try {
            if (!container.cookieJar.hasSessionCookie() || container.api.baseUrl().isBlank()) {
                return Result.success()
            }

            if (!settings.autoBackupEnabled && !forceImmediate) {
                if (queueDao.getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.ensureUploadWorkerRunning(respectBackupConstraints = false)
                }
                return Result.success()
            }

            val enabledBuckets = container.database.backupFolderDao().getEnabledBucketIds().toSet()
            if (enabledBuckets.isEmpty()) {
                if (queueDao.getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.ensureUploadWorkerRunning(respectBackupConstraints = !forceImmediate)
                }
                return Result.success()
            }

            val backedUpById = container.database.backedUpMediaDao().getAllEntries()
                .associateBy { it.mediaStoreId }
            val entries = container.mediaScanner.scanEnabledFolders(
                enabledBucketIds = enabledBuckets,
                includeVideos = settings.includeVideos,
            )

            val toInsert = mutableListOf<UploadTaskEntity>()
            val now = System.currentTimeMillis()
            for (entry in entries) {
                val existing = backedUpById[entry.mediaStoreId]
                if (existing != null &&
                    existing.fileSize == entry.fileSize &&
                    (existing.dateModifiedSec == 0L || existing.dateModifiedSec == entry.dateModifiedSec)
                ) {
                    continue
                }
                if (queueDao.isMediaStoreIdQueued(entry.mediaStoreId)) continue
                toInsert += UploadTaskEntity(
                    uriString = entry.uri.toString(),
                    displayName = entry.displayName,
                    mimeType = entry.mimeType,
                    mediaType = entry.mediaType,
                    fileSize = entry.fileSize,
                    mediaStoreId = entry.mediaStoreId,
                    dateModifiedSec = entry.dateModifiedSec,
                    encrypt = settings.encryptAutoBackup,
                    compress = settings.shouldCompress(entry.mediaType),
                    albumId = settings.targetAlbumId.takeIf { it.isNotBlank() },
                    origin = UploadOrigin.AUTO_BACKUP,
                    status = UploadTaskStatus.QUEUED,
                    totalBytes = entry.fileSize,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
            }

            if (toInsert.isNotEmpty()) {
                queueDao.insertAll(toInsert)
            }

            container.settingsStore.setLastScanEpochMs(now)

            if (toInsert.isNotEmpty() || queueDao.getRunnableTasks().isNotEmpty()) {
                container.uploadScheduler.ensureUploadWorkerRunning(
                    respectBackupConstraints = !forceImmediate,
                )
            }

            return Result.success()
        } finally {
            // Always re-arm the MediaStore ContentUriTrigger observer so transient errors never drop it
            if (settings.autoBackupEnabled && fromContentTrigger) {
                container.uploadScheduler.scheduleContentUriObserver(settings)
            }
        }
    }

    companion object {
        const val KEY_FORCE_IMMEDIATE = "force_immediate"
        const val KEY_FROM_CONTENT_TRIGGER = "from_content_trigger"
    }
}
