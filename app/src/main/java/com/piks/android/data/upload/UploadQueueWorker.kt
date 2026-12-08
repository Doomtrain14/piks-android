package com.piks.android.data.upload

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.piks.android.PiksApplication
import com.piks.android.data.db.UploadTaskStatus

/**
 * WorkManager CoroutineWorker promoted to a dataSync Foreground Service while uploading.
 * Drains queued manual, Share-sheet, and auto-backup uploads reliably even when Piks is closed.
 */
class UploadQueueWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as PiksApplication).container
        val queueDao = container.database.uploadQueueDao()
        val pipeline = container.uploadPipeline

        container.ensureServerUrlLoaded()
        if (!container.cookieJar.hasSessionCookie() || container.api.baseUrl().isBlank()) {
            return Result.success()
        }

        val initialTasks = queueDao.getRunnableTasks()
        if (initialTasks.isEmpty()) {
            return Result.success()
        }

        var uploadedCount = 0
        var duplicateCount = 0
        var failedCount = 0
        var hadRetryableError = false
        var hadVaultLocked = false

        try {
            setForeground(
                UploadNotifications.buildForegroundInfo(
                    context = applicationContext,
                    title = "Backing up to Piks",
                    subtitle = "Preparing ${initialTasks.size} ${if (initialTasks.size == 1) "item" else "items"}…",
                    progress = 0,
                    indeterminate = true,
                ),
            )
        } catch (_: Throwable) {
            // Continue even if ForegroundInfo cannot be promoted on restricted OEMs / background start
        }

        var processedIndex = 0
        while (!isStopped) {
            val pending = queueDao.getRunnableTasks()
            if (pending.isEmpty()) break

            val task = pending.first()
            processedIndex += 1
            val remainingCount = pending.size
            val totalForRun = processedIndex + remainingCount - 1

            val outcome = pipeline.execute(task) { pct, stage ->
                try {
                    setForeground(
                        UploadNotifications.buildForegroundInfo(
                            context = applicationContext,
                            title = "Backing up $processedIndex of $totalForRun",
                            subtitle = "$stage · ${task.displayName} ($pct%)",
                            progress = pct,
                            indeterminate = false,
                        ),
                    )
                } catch (_: Exception) {
                }
            }

            when (outcome) {
                is UploadOutcome.Uploaded -> uploadedCount += 1
                is UploadOutcome.Duplicate -> duplicateCount += 1
                is UploadOutcome.VaultLocked -> {
                    hadVaultLocked = true
                    // Mark remaining encrypted queued tasks as paused too so worker does not spin
                    queueDao.getRunnableTasks()
                        .filter { it.encrypt }
                        .forEach {
                            queueDao.updateProgress(
                                id = it.id,
                                status = UploadTaskStatus.PAUSED_VAULT_LOCKED,
                                progress = 0,
                                errorMessage = "Unlock Vault or enable background encrypted backup",
                            )
                        }
                }
                is UploadOutcome.RetryableError -> {
                    failedCount += 1
                    hadRetryableError = true
                }
                is UploadOutcome.PermanentError -> {
                    failedCount += 1
                }
            }
        }

        if (hadVaultLocked) {
            UploadNotifications.notifyVaultLocked(applicationContext)
        }
        UploadNotifications.notifySummary(
            context = applicationContext,
            uploaded = uploadedCount,
            skippedDuplicates = duplicateCount,
            failed = failedCount,
        )

        if (uploadedCount > 0) {
            container.notifyMediaLibraryChanged()
        }

        // If the OS stopped/preempted this worker while runnable tasks still remain, retry so the queue never stalls
        val remainingRunnable = queueDao.getRunnableTasks()
        if (isStopped && remainingRunnable.isNotEmpty()) {
            return Result.retry()
        }

        return if (hadRetryableError && runAttemptCount < 4) {
            queueDao.requeueFailedAndPaused()
            Result.retry()
        } else {
            Result.success()
        }
    }
}
