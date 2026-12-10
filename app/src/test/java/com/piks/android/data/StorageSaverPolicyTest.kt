package com.piks.android.data

import com.piks.android.data.api.AdminUserSummary
import com.piks.android.data.db.UploadQueueOrdering
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.StorageSaverPolicy
import com.piks.android.data.upload.UploadQueueWorker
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
}
