package com.piks.android.media

import com.piks.android.data.api.MediaItem
import kotlin.math.floor
import kotlin.math.pow

data class GeotaggedMedia(
    val item: MediaItem,
    val latitude: Double,
    val longitude: Double,
)

data class PlaceCluster(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val items: List<GeotaggedMedia>,
) {
    val coverItem: MediaItem get() = items.first().item
    val count: Int get() = items.size
}

/**
 * Pure geographic validation and zoom-aware grid clustering for the Places map.
 */
object PlaceClusterer {
    fun isValidCoordinate(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false
        // Filter out common (0, 0) Null Island sentinel written by cameras without GPS lock
        if (lat == 0.0 && lng == 0.0) return false
        return true
    }

    /**
     * Groups geotagged media into clusters scaled by map zoom level.
     * At very high zoom (>= 16) points within ~25m still merge cleanly so stacked shots at the
     * exact same spot remain tappable as a single pin.
     */
    fun cluster(points: List<GeotaggedMedia>, zoomLevel: Double): List<PlaceCluster> {
        if (points.isEmpty()) return emptyList()
        val clampedZoom = zoomLevel.coerceIn(1.0, 20.0)
        // Roughly ~60dp screen-space cell size in degrees at the given Web Mercator zoom
        val cellDeg = (360.0 / (2.0.pow(clampedZoom) * 4.5)).coerceIn(0.00025, 30.0)

        val buckets = LinkedHashMap<Pair<Long, Long>, MutableList<GeotaggedMedia>>()
        for (pt in points) {
            if (!isValidCoordinate(pt.latitude, pt.longitude)) continue
            val gx = floor((pt.longitude + 180.0) / cellDeg).toLong()
            val gy = floor((pt.latitude + 90.0) / cellDeg).toLong()
            val key = gx to gy
            buckets.getOrPut(key) { mutableListOf() }.add(pt)
        }

        return buckets.entries.map { (cell, list) ->
            val avgLat = list.sumOf { it.latitude } / list.size
            val avgLng = list.sumOf { it.longitude } / list.size
            PlaceCluster(
                id = "${cell.first}_${cell.second}_${list.first().item.id}",
                latitude = avgLat,
                longitude = avgLng,
                items = list,
            )
        }
    }
}
