package com.piks.android.media

import com.piks.android.data.api.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PlacesMemoriesEditorTest {

    private fun stubItem(id: String, takenAt: String = "2024-12-07T10:00:00Z") = MediaItem(
        id = id,
        userId = "u1",
        mediaType = "photo",
        isEncrypted = false,
        sizeBytes = 1024L,
        takenAt = takenAt,
        createdAt = takenAt,
    )

    @Test
    fun placeClustererValidatesCoordinatesAndClustersByZoom() {
        assertFalse(PlaceClusterer.isValidCoordinate(0.0, 0.0))
        assertFalse(PlaceClusterer.isValidCoordinate(91.0, 12.0))
        assertFalse(PlaceClusterer.isValidCoordinate(Double.NaN, 12.0))
        assertTrue(PlaceClusterer.isValidCoordinate(14.5995, 120.9842))

        val manila1 = GeotaggedMedia(stubItem("a"), 14.5995, 120.9842)
        val manila2 = GeotaggedMedia(stubItem("b"), 14.6001, 120.9850)
        val tokyo = GeotaggedMedia(stubItem("c"), 35.6762, 139.6503)

        // At low zoom (world view), the two Manila shots merge while Tokyo remains separate
        val lowZoom = PlaceClusterer.cluster(listOf(manila1, manila2, tokyo), zoomLevel = 4.0)
        assertEquals(2, lowZoom.size)
        assertEquals(listOf(1, 2), lowZoom.map { it.count }.sorted())

        // At high street zoom, the two Manila shots separate cleanly
        val highZoom = PlaceClusterer.cluster(listOf(manila1, manila2, tokyo), zoomLevel = 18.0)
        assertEquals(3, highZoom.size)
    }

    @Test
    fun placeClustererComputesBoundedInitialCameraTargetAndColocation() {
        val spotA = GeotaggedMedia(stubItem("a"), 14.5528, 121.0214)
        val spotB = GeotaggedMedia(stubItem("b"), 14.5535, 121.0220)
        val regional = GeotaggedMedia(stubItem("c"), 15.1450, 120.5887) // ~80 km away
        val farAway = GeotaggedMedia(stubItem("d"), 35.6762, 139.6503)  // Tokyo

        // Few nearby spots stay at fixed INITIAL_MAX_ZOOM instead of over-zooming
        val fewTarget = PlaceClusterer.computeCameraTarget(listOf(spotA, spotB), initial = true)!!
        assertEquals(PlaceClusterer.INITIAL_MAX_ZOOM, fewTarget.zoom, 1e-4)

        // Regional multi-area photos fit all within [INITIAL_MIN_ZOOM, INITIAL_MAX_ZOOM]
        val regionalTarget = PlaceClusterer.computeCameraTarget(listOf(spotA, regional), initial = true)!!
        assertTrue(regionalTarget.zoom >= PlaceClusterer.INITIAL_MIN_ZOOM)
        assertTrue(regionalTarget.zoom < PlaceClusterer.INITIAL_MAX_ZOOM)

        // Intercontinental spread focuses on the densest region (Manila) instead of zooming out to world view
        val globalTarget = PlaceClusterer.computeCameraTarget(listOf(spotA, spotB, farAway), initial = true)!!
        assertTrue(globalTarget.zoom >= PlaceClusterer.INITIAL_MIN_ZOOM)
        assertEquals(14.553, globalTarget.latitude, 0.05)

        // Explicit Fit All allows zooming out to reveal every continent
        val fitAllTarget = PlaceClusterer.computeCameraTarget(listOf(spotA, spotB, farAway), initial = false)!!
        assertTrue(fitAllTarget.zoom < PlaceClusterer.INITIAL_MIN_ZOOM)

        // Colocation distinguishes neighborhood/complex POI-safe clusters (~1.6 km) from wide multi-city clusters
        val nearbySpot = GeotaggedMedia(stubItem("n"), 14.5580, 121.0260) // ~750 m away
        val tightCluster = PlaceCluster("tight", 14.554, 121.023, listOf(spotA, spotB, nearbySpot))
        val wideCluster = PlaceCluster("wide", 14.85, 120.80, listOf(spotA, regional))
        assertTrue(PlaceClusterer.isColocated(tightCluster))
        assertFalse(PlaceClusterer.isColocated(wideCluster))

        // Representative coordinate picks the densest spot (spotA/spotB) instead of the outlier or empty midpoint
        val (repLat, repLng) = PlaceClusterer.representativeCoordinate(
            PlaceCluster("rep", 14.554, 121.023, listOf(nearbySpot, spotA, spotB)),
        )
        assertEquals(spotA.latitude, repLat, 0.001)
        assertEquals(spotA.longitude, repLng, 0.001)
    }

    @Test
    fun memoriesHelperGroupsPriorYearsOnSameMonthAndDayDescending() {
        val today = LocalDate.of(2026, 12, 7)
        val items = listOf(
            stubItem("today", "2026-12-07T08:00:00Z"),      // current year -> excluded
            stubItem("y1a", "2025-12-07T14:00:00Z"),        // 1 year ago
            stubItem("y1b", "2025-12-07T09:00:00Z"),        // 1 year ago
            stubItem("otherDay", "2025-12-06T09:00:00Z"),   // different day -> excluded
            stubItem("y3", "2023-12-07T11:30:00Z"),         // 3 years ago
        )

        val groups = MemoriesHelper.buildMemoriesFromItems(items, today = today, zoneId = ZoneOffset.UTC)
        assertEquals(2, groups.size)
        assertEquals(2025, groups[0].year)
        assertEquals(1, groups[0].yearsAgo)
        assertEquals(2, groups[0].items.size)
        assertEquals("1 year ago", MemoriesHelper.formatYearsAgo(groups[0].yearsAgo))

        assertEquals(2023, groups[1].year)
        assertEquals(3, groups[1].yearsAgo)
        assertEquals("3 years ago", MemoriesHelper.formatYearsAgo(groups[1].yearsAgo))
    }

    @Test
    fun photoEditEngineColorMatrixIdentityAndCropMath() {
        // Default params should yield an exact 4x5 identity matrix
        val identity = PhotoEditEngine.buildColorMatrixValues(PhotoEditParams())
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 1e-4f)
        assertEquals(1f, identity[6], 1e-4f)
        assertEquals(1f, identity[12], 1e-4f)
        assertEquals(1f, identity[18], 1e-4f)
        assertEquals(0f, identity[4], 1e-4f)
        assertFalse(PhotoEditParams().hasChanges)

        // Square crop on a 2000x1000 landscape photo centers horizontally to 1000x1000
        val squareCrop = NormalizedCropRect.forAspectRatio(imageAspect = 2f, targetAspect = 1f)
        val pxCrop = PhotoEditEngine.computePixelCrop(2000, 1000, squareCrop)
        assertEquals(500, pxCrop[0])
        assertEquals(0, pxCrop[1])
        assertEquals(1000, pxCrop[2])
        assertEquals(1000, pxCrop[3])

        // Rotation & flip state helpers
        val rotated = PhotoEditParams().rotatedRight().rotatedRight().rotatedLeft()
        assertEquals(90, rotated.rotationDegrees)
        assertTrue(rotated.hasChanges)

        // New editing capabilities: straighten auto-scale, filters, flipV, autoEnhance
        assertEquals(1f, PhotoEditEngine.straightenAutoScale(0f, 1000f, 1000f), 1e-4f)
        assertEquals(1.4142f, PhotoEditEngine.straightenAutoScale(45f, 1000f, 1000f), 1e-2f)

        val sepiaFull = PhotoEditParams(filter = PhotoFilterPreset.SEPIA, filterIntensity = 1f)
        assertTrue(sepiaFull.hasChanges)
        val sepiaZero = PhotoEditParams(filter = PhotoFilterPreset.SEPIA, filterIntensity = 0f)
        assertFalse(sepiaZero.hasChanges)
        assertEquals(1f, PhotoEditEngine.buildColorMatrixValues(sepiaZero)[0], 1e-4f)

        val flippedV = PhotoEditParams().toggledFlipVertical()
        assertTrue(flippedV.flipVertical)
        assertTrue(flippedV.hasChanges)

        val enhanced = PhotoEditParams().autoEnhanced()
        assertTrue(enhanced.hasChanges)
        assertTrue(PhotoEditEngine.buildColorMatrixValues(enhanced)[0] > 1.0f)
    }
}
