package com.piks.android.data

import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.StorageSaverPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageSaverPolicyTest {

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
}
