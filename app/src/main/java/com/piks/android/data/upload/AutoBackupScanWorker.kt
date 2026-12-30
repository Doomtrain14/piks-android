package com.piks.android.data.upload

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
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

    override suspend fun getForegroundInfo(): ForegroundInfo =
        UploadNotifications.buildForegroundInfo(
            context = applicationContext,
            title = "Scanning device folders",
            subtitle = "Checking for new photos & videos…",
            progress = 0,
            indeterminate = true,
        )

    override suspend fun doWork(): Result {
        val container = (applicationContext as PiksApplication).container
        val settings = container.settingsStore.getBackupSettings()
        val forceImmediate = inputData.getBoolean(KEY_FORCE_IMMEDIATE, false)
        val fromContentTrigger = inputData.getBoolean(KEY_FROM_CONTENT_TRIGGER, false)
        val incrementalScan = inputData.getBoolean(KEY_INCREMENTAL_SCAN, false)

        container.ensureServerUrlLoaded()
        val queueDao = container.database.uploadQueueDao()

        try {
            if (!container.cookieJar.hasSessionCookie() || container.api.baseUrl().isBlank()) {
                return Result.success()
            }

            if (!settings.autoBackupEnabled && !forceImmediate) {
                if (queueDao.getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.wakeUploadWorkerIfIdle(
                        respectBackupConstraints = false,
                        forceImmediate = false,
                    )
                }
                return Result.success()
            }

            val enabledBuckets = container.database.backupFolderDao().getEnabledBucketIds().toSet()
            if (enabledBuckets.isEmpty()) {
                if (queueDao.getRunnableTasks().isNotEmpty()) {
                    container.uploadScheduler.wakeUploadWorkerIfIdle(
                        respectBackupConstraints = !forceImmediate,
                        forceImmediate = forceImmediate,
                    )
                }
                return Result.success()
            }

            val backedUpById = container.database.backedUpMediaDao().getAllEntries()
                .associateBy { it.mediaStoreId }

            // Use a fast incremental window for ContentUri / LiveObserver / foreground triggers
            // while periodic 15-min sweeps and manual Back Up Now perform full reconciliation.
            val minDateAddedSec = if (incrementalScan && !forceImmediate && settings.lastScanEpochMs > 0L) {
                ((settings.lastScanEpochMs / 1000L) - INCREMENTAL_OVERLAP_SEC).coerceAtLeast(0L)
            } else {
                null
            }

            val localFavIds = container.database.localFavoriteDao().getAllIds().toSet()
            val entries = container.mediaScanner.scanEnabledFolders(
                enabledBucketIds = enabledBuckets,
                includeVideos = settings.includeVideos,
                minDateAddedSec = minDateAddedSec,
                extraFavoriteIds = localFavIds,
            )

            val cachedUser = container.settingsStore.getCachedUserProfile(container.api.baseUrl())
            val effectiveEncrypt = (cachedUser?.requireEncryption ?: true) || settings.encryptAutoBackup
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
                    encrypt = effectiveEncrypt,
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
                container.uploadScheduler.wakeUploadWorkerIfIdle(
                    respectBackupConstraints = !forceImmediate,
                    forceImmediate = forceImmediate,
                )
            }

            return Result.success()
        } finally {
            // Re-arm ContentUriTrigger after trigger fires (REPLACE) AND keep it alive on periodic/other scans (KEEP)
            if (settings.autoBackupEnabled) {
                container.uploadScheduler.scheduleContentUriObserver(
                    settings = settings,
                    replace = fromContentTrigger,
                )
            }
        }
    }

    companion object {
        const val KEY_FORCE_IMMEDIATE = "force_immediate"
        const val KEY_FROM_CONTENT_TRIGGER = "from_content_trigger"
        const val KEY_INCREMENTAL_SCAN = "incremental_scan"
        private const val INCREMENTAL_OVERLAP_SEC = 300L
    }
}
