package com.piks.android.data

import com.piks.android.data.api.AdminUserSummary
import com.piks.android.data.api.AlbumAddFeedbackFormatter
import com.piks.android.data.db.UploadQueueOrdering
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.BackupConditionBlocker
import com.piks.android.data.upload.BackupConditionEvaluator
import com.piks.android.data.upload.BackupDiagnosticSeverity
import com.piks.android.data.upload.BackgroundUploadScheduler
import com.piks.android.data.upload.MediaMetadataExtractor
import com.piks.android.data.upload.MediaPermissionLevel
import com.piks.android.data.upload.StorageSaverPolicy
import com.piks.android.data.upload.UploadQueueWorker
import com.piks.android.data.upload.UploadWorkerDiagnostic
import com.piks.android.data.upload.UploadWorkerState
import com.piks.android.ui.screens.AdminDashboardMetrics
import com.piks.android.ui.screens.AdminUserFilter
import com.piks.android.ui.screens.AdminUserSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageSaverPolicyTest {

    @Test
    fun defaultBackupSettingsUseStorageSaverImagesOnly() {
        val defaults = BackupSettings()
        assertEquals(UploadQuality.STORAGE_SAVER, defaults.uploadQuality)
        assertEquals(StorageSaverTarget.IMAGES_ONLY, defaults.storageSaverTarget)
        assertTrue(defaults.shouldCompress("photo"))
        assertFalse(defaults.shouldCompress("video"))
    }

    @Test
    fun uploadQueueOrderingMovesCompletedToBottomAndPreservesActiveOrder() {
        fun task(id: Long, status: String) = UploadTaskEntity(
            id = id,
            uriString = "file:///tmp/$id.jpg",
            displayName = "item_$id.jpg",
            mimeType = "image/jpeg",
            mediaType = "photo",
            fileSize = 1024L,
            status = status,
        )

        val input = listOf(
            task(1, UploadTaskStatus.DONE),
            task(2, UploadTaskStatus.UPLOADING),
            task(3, UploadTaskStatus.DUPLICATE),
            task(4, UploadTaskStatus.QUEUED),
            task(5, UploadTaskStatus.FAILED),
            task(6, UploadTaskStatus.CANCELLED),
            task(7, UploadTaskStatus.PAUSED_VAULT_LOCKED),
        )

        val sorted = UploadQueueOrdering.sortForDisplay(input)
        assertEquals(listOf(2L, 4L, 5L, 7L, 1L, 3L, 6L), sorted.map { it.id })
    }

    @Test
    fun uploadWorkerConcurrencyIsParallelWithinBounds() {
        assertTrue(UploadQueueWorker.MAX_CONCURRENT_UPLOADS in 3..5)
    }

    @Test
    fun backupSettingsRespectsQualityAndMediaTarget() {
        val original = BackupSettings(uploadQuality = UploadQuality.ORIGINAL, storageSaverTarget = StorageSaverTarget.BOTH)
        assertFalse(original.shouldCompress("photo"))
        assertFalse(original.shouldCompress("video"))

        val both = BackupSettings(uploadQuality = UploadQuality.STORAGE_SAVER, storageSaverTarget = StorageSaverTarget.BOTH)
        assertTrue(both.shouldCompress("photo"))
        assertTrue(both.shouldCompress("video"))

        val imagesOnly = BackupSettings(uploadQuality = UploadQuality.STORAGE_SAVER, storageSaverTarget = StorageSaverTarget.IMAGES_ONLY)
        assertTrue(imagesOnly.shouldCompress("photo"))
        assertFalse(imagesOnly.shouldCompress("video"))

        val videosOnly = BackupSettings(uploadQuality = UploadQuality.STORAGE_SAVER, storageSaverTarget = StorageSaverTarget.VIDEOS_ONLY)
        assertFalse(videosOnly.shouldCompress("photo"))
        assertTrue(videosOnly.shouldCompress("video"))
    }

    @Test
    fun photoDimensionsDownscaleAbove16MpAndKeepSmallerUntouched() {
        // 12MP photo (4000x3000) stays untouched
        assertEquals(4000 to 3000, StorageSaverPolicy.computeTargetPhotoDimensions(4000, 3000))

        // 50MP photo (8160x6120) scales down cleanly within 16MP and 4096 long edge
        val (w, h) = StorageSaverPolicy.computeTargetPhotoDimensions(8160, 6120)
        assertTrue("Expected <= 4096, got $w", w <= 4096)
        assertTrue("Expected <= 16MP, got ${w.toLong() * h.toLong()}", w.toLong() * h.toLong() <= 16_000_000L)
        // Preserves 4:3 aspect ratio closely
        assertEquals(4.0 / 3.0, w.toDouble() / h.toDouble(), 0.01)

        // Ultra-wide panorama capped at 4096 long edge
        val (pw, ph) = StorageSaverPolicy.computeTargetPhotoDimensions(8000, 1500)
        assertEquals(4096, pw)
        assertEquals(768, ph)
    }

    @Test
    fun videoTranscodeDecisionChecksResolutionAndBitrate() {
        // 4K video always transcodes
        assertTrue(StorageSaverPolicy.shouldTranscodeVideo(3840, 2160, 10.0, 20_000_000L))
        // 1080p high-bitrate (20 Mbps) transcodes
        assertTrue(StorageSaverPolicy.shouldTranscodeVideo(1920, 1080, 10.0, 25_000_000L))
        // 1080p compact (3 Mbps) skips transcoding
        assertFalse(StorageSaverPolicy.shouldTranscodeVideo(1920, 1080, 10.0, 3_750_000L))
        // 720p small clip skips transcoding
        assertFalse(StorageSaverPolicy.shouldTranscodeVideo(1280, 720, 15.0, 4_000_000L))

        // Even-aligned scaling for both landscape and portrait 4K raw frames
        assertEquals(1920 to 1080, StorageSaverPolicy.computeTargetVideoDimensions(3840, 2160))
        assertEquals(1080 to 1920, StorageSaverPolicy.computeTargetVideoDimensions(2160, 3840))
        assertEquals(1920 to 1080, StorageSaverPolicy.computeTargetVideoDimensions(1920, 1080))

        // Bitrate caps handle both portrait & landscape 4K/1080p/720p/SD safely
        assertEquals(StorageSaverPolicy.VIDEO_TARGET_BITRATE_1080P_BPS, StorageSaverPolicy.computeTargetVideoBitrateBps(2160, 3840))
        assertEquals(StorageSaverPolicy.VIDEO_TARGET_BITRATE_1080P_BPS, StorageSaverPolicy.computeTargetVideoBitrateBps(1080, 1920))
        assertEquals(StorageSaverPolicy.VIDEO_TARGET_BITRATE_720P_BPS, StorageSaverPolicy.computeTargetVideoBitrateBps(720, 1280))
        assertEquals(StorageSaverPolicy.VIDEO_TARGET_BITRATE_SD_BPS, StorageSaverPolicy.computeTargetVideoBitrateBps(480, 854))

        // Timeout bounds prevent infinite hangs while allowing longer recordings to finish
        assertEquals(90_000L, StorageSaverPolicy.computeVideoMaxTimeoutMs(5.0))
        assertEquals(10 * 60_000L, StorageSaverPolicy.computeVideoMaxTimeoutMs(600.0))
    }

    @Test
    fun replaceExtensionSwapsHeicAndMovCleanly() {
        assertEquals("IMG_001.jpg", StorageSaverPolicy.replaceExtension("IMG_001.heic", "jpg"))
        assertEquals("VID_002.mp4", StorageSaverPolicy.replaceExtension("VID_002.MOV", "mp4"))
        assertEquals("photo.jpg", StorageSaverPolicy.replaceExtension("photo", "jpg"))
    }

    @Test
    fun adminDashboardMetricsFormatsUptimeAndFiltersUsers() {
        assertEquals("1m", AdminDashboardMetrics.formatUptime(15L))
        assertEquals("2h 5m", AdminDashboardMetrics.formatUptime(7_500L))
        assertEquals("3d 4h", AdminDashboardMetrics.formatUptime(3L * 86_400L + 4L * 3_600L))
        assertEquals("Dec 10", AdminDashboardMetrics.formatShortUtcDate("2026-12-10"))

        val users = listOf(
            AdminUserSummary(id = "1", username = "alice", displayName = "Alice", role = "admin", usedBytes = 500L, mediaCount = 10, hasVault = true),
            AdminUserSummary(id = "2", username = "bob", displayName = "Bob", role = "user", usedBytes = 2_000L, mediaCount = 40, isDisabled = true),
            AdminUserSummary(id = "3", username = "carol", displayName = "Carol", role = "user", usedBytes = 1_000L, mediaCount = 25, hasVault = true),
        )

        assertEquals(
            listOf("2", "3", "1"),
            AdminDashboardMetrics.filterAndSortUsers(users, "", AdminUserFilter.ALL, AdminUserSort.STORAGE).map { it.id },
        )
        assertEquals(
            listOf("3", "1"),
            AdminDashboardMetrics.filterAndSortUsers(users, "", AdminUserFilter.VAULT, AdminUserSort.MEDIA).map { it.id },
        )
        assertEquals(
            listOf("2"),
            AdminDashboardMetrics.filterAndSortUsers(users, "bob", AdminUserFilter.DISABLED, AdminUserSort.NAME).map { it.id },
        )
    }

    @Test
    fun backupConditionEvaluatorAllowsWifiBehindMeteredVpnAndBlocksCellular() {
        // Wi-Fi + VPN (reported as metered by Android) must pass Wi-Fi-only check
        assertEquals(
            BackupConditionBlocker.NONE,
            BackupConditionEvaluator.evaluatePure(
                wifiOnly = true,
                chargingOnly = false,
                batteryNotLow = true,
                hasInternet = true,
                hasWifiOrEthernet = true,
                isUnmetered = false,
                isCharging = false,
                isBatteryLow = false,
            ),
        )

        // Cellular metered must wait for Wi-Fi when wifiOnly=true
        assertEquals(
            BackupConditionBlocker.WAITING_FOR_WIFI,
            BackupConditionEvaluator.evaluatePure(
                wifiOnly = true,
                chargingOnly = false,
                batteryNotLow = true,
                hasInternet = true,
                hasWifiOrEthernet = false,
                isUnmetered = false,
                isCharging = false,
                isBatteryLow = false,
            ),
        )

        // Charging-only blocks when unplugged
        assertEquals(
            BackupConditionBlocker.WAITING_FOR_CHARGER,
            BackupConditionEvaluator.evaluatePure(
                wifiOnly = false,
                chargingOnly = true,
                batteryNotLow = true,
                hasInternet = true,
                hasWifiOrEthernet = true,
                isUnmetered = true,
                isCharging = false,
                isBatteryLow = false,
            ),
        )
    }

    @Test
    fun backupDiagnosticBannerExplainsWaitingReasonsClearly() {
        val partialPerm = BackupConditionEvaluator.resolveDiagnosticBanner(
            autoBackupEnabled = true,
            alwaysOnMonitor = false,
            permissionLevel = MediaPermissionLevel.PARTIAL,
            enabledFolderCount = 1,
            pendingCount = 0,
            pausedVaultCount = 0,
            failedCount = 0,
            blocker = BackupConditionBlocker.NONE,
            worker = UploadWorkerDiagnostic(),
        )
        assertEquals(BackupDiagnosticSeverity.WARNING, partialPerm.severity)
        assertTrue(partialPerm.title.contains("Partial", ignoreCase = true))

        val wifiWait = BackupConditionEvaluator.resolveDiagnosticBanner(
            autoBackupEnabled = true,
            alwaysOnMonitor = false,
            permissionLevel = MediaPermissionLevel.FULL,
            enabledFolderCount = 1,
            pendingCount = 4,
            pausedVaultCount = 0,
            failedCount = 0,
            blocker = BackupConditionBlocker.WAITING_FOR_WIFI,
            worker = UploadWorkerDiagnostic(state = UploadWorkerState.ENQUEUED),
        )
        assertEquals(BackupDiagnosticSeverity.WARNING, wifiWait.severity)
        assertTrue(wifiWait.title.contains("Wi-Fi", ignoreCase = true))

        val alwaysOn = BackupConditionEvaluator.resolveDiagnosticBanner(
            autoBackupEnabled = true,
            alwaysOnMonitor = true,
            permissionLevel = MediaPermissionLevel.FULL,
            enabledFolderCount = 2,
            pendingCount = 0,
            pausedVaultCount = 0,
            failedCount = 0,
            blocker = BackupConditionBlocker.NONE,
            worker = UploadWorkerDiagnostic(),
        )
        assertEquals(BackupDiagnosticSeverity.HEALTHY, alwaysOn.severity)
        assertTrue(alwaysOn.subtitle.contains("Always-On", ignoreCase = true))
    }

    @Test
    fun buildUploadWorkRequestNeverCombinesExpeditedWithBatteryOrChargingConstraints() {
        val strictSettings = BackupSettings(
            autoBackupEnabled = true,
            wifiOnly = false,
            chargingOnly = true,
            batteryNotLow = true,
        )

        // Expedited when conditions are met: must strip battery/charging constraints so WorkManager does not throw
        val expeditedAuto = BackgroundUploadScheduler.buildUploadWorkRequest(
            settings = strictSettings,
            respectBackupConstraints = true,
            forceImmediate = false,
            conditionsMetNow = true,
        )
        assertTrue(expeditedAuto.workSpec.expedited)
        assertFalse(expeditedAuto.workSpec.constraints.requiresCharging())
        assertFalse(expeditedAuto.workSpec.constraints.requiresBatteryNotLow())

        // Deferred when conditions are NOT met: must NOT be expedited and preserves OS charging/battery triggers
        val deferredAuto = BackgroundUploadScheduler.buildUploadWorkRequest(
            settings = strictSettings,
            respectBackupConstraints = true,
            forceImmediate = false,
            conditionsMetNow = false,
        )
        assertFalse(deferredAuto.workSpec.expedited)
        assertTrue(deferredAuto.workSpec.constraints.requiresCharging())
        assertTrue(deferredAuto.workSpec.constraints.requiresBatteryNotLow())

        // Forced / manual: expedited with network-only constraint
        val manualReq = BackgroundUploadScheduler.buildUploadWorkRequest(
            settings = strictSettings,
            respectBackupConstraints = false,
            forceImmediate = true,
            conditionsMetNow = false,
        )
        assertTrue(manualReq.workSpec.expedited)
        assertFalse(manualReq.workSpec.constraints.requiresCharging())
        assertFalse(manualReq.workSpec.constraints.requiresBatteryNotLow())
    }

    @Test
    fun resolveMediaMimeTypeFallsBackFromGenericProviderMimeForSharedVideosAndPhotos() {
        assertEquals(
            "video/mp4",
            MediaMetadataExtractor.resolveMediaMimeType("application/octet-stream", "VID_20261226.mp4"),
        )
        assertEquals(
            "video/quicktime",
            MediaMetadataExtractor.resolveMediaMimeType("*/*", "IMG_1234.MOV"),
        )
        assertEquals(
            "image/heic",
            MediaMetadataExtractor.resolveMediaMimeType(null, "IMG_5678.HEIC"),
        )
        assertEquals(
            "video/mp4",
            MediaMetadataExtractor.resolveMediaMimeType("video/mp4", "clip"),
        )
        assertEquals(
            "application/pdf",
            MediaMetadataExtractor.resolveMediaMimeType("application/pdf", "notes.pdf"),
        )
    }

    @Test
    fun albumAddFeedbackFormatterSeparatesAddedMediaAndDuplicates() {
        val items = listOf(
            AlbumAddFeedbackFormatter.SelectedItem("1", "photo", alreadyInAlbumLocally = false),
            AlbumAddFeedbackFormatter.SelectedItem("2", "photo", alreadyInAlbumLocally = true),
            AlbumAddFeedbackFormatter.SelectedItem("3", "video", alreadyInAlbumLocally = false),
        )

        assertEquals(
            "Added 1 photo and 1 video to \"Trip\" (1 already in album)",
            AlbumAddFeedbackFormatter.format(
                albumName = "Trip",
                selectedItems = items,
                totalRequested = 3,
                serverAdded = 2,
            ),
        )

        assertEquals(
            "Added 2 photos and 1 video to \"Trip\"",
            AlbumAddFeedbackFormatter.format(
                albumName = "Trip",
                selectedItems = items,
                totalRequested = 3,
                serverAdded = 3,
            ),
        )

        assertEquals(
            "3 already in \"Trip\"",
            AlbumAddFeedbackFormatter.format(
                albumName = "Trip",
                selectedItems = items,
                totalRequested = 3,
                serverAdded = 0,
            ),
        )

        assertEquals(
            "Already in \"Trip\"",
            AlbumAddFeedbackFormatter.format(
                albumName = "Trip",
                selectedItems = listOf(items[1]),
                totalRequested = 1,
                serverAdded = 0,
            ),
        )

        val allPhotos = listOf(
            AlbumAddFeedbackFormatter.SelectedItem("p1", "photo", alreadyInAlbumLocally = false),
            AlbumAddFeedbackFormatter.SelectedItem("p2", "photo", alreadyInAlbumLocally = false),
            AlbumAddFeedbackFormatter.SelectedItem("p3", "photo", alreadyInAlbumLocally = false),
        )
        assertEquals(
            "Added 1 photo to \"Family\" (2 already in album)",
            AlbumAddFeedbackFormatter.format(
                albumName = "Family",
                selectedItems = allPhotos,
                totalRequested = 3,
                serverAdded = 1,
            ),
        )
    }
}
