package com.piks.android.media

import com.piks.android.data.api.MediaItem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

data class GeotaggedMedia(
    val item: MediaItem,
    val latitude: Double,
    val longitude: Double,
)

data class PlaceCameraTarget(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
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
    const val INITIAL_MIN_ZOOM = 5.5
    const val INITIAL_MAX_ZOOM = 11.0
    const val FIT_ALL_MIN_ZOOM = 2.0

    fun isValidCoordinate(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false
        // Filter out common (0, 0) Null Island sentinel written by cameras without GPS lock
        if (lat == 0.0 && lng == 0.0) return false
        return true
    }

    /**
     * Returns true when cluster items fall within a single neighborhood/complex (~1.6 km),
     * so nearby establishment prediction works at normal map zoom without zooming way in.
     */
    fun isColocated(cluster: PlaceCluster): Boolean {
        if (cluster.items.size <= 1) return true
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLng = Double.POSITIVE_INFINITY
        var maxLng = Double.NEGATIVE_INFINITY
        for (p in cluster.items) {
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLng) minLng = p.longitude
            if (p.longitude > maxLng) maxLng = p.longitude
        }
        return (maxLat - minLat) <= 0.015 && (maxLng - minLng) <= 0.015
    }

    /**
     * Picks the densest photo spot inside a cluster (instead of an empty geographic midpoint)
     * so establishment reverse-geocoding hits the actual venue where the photos were taken.
     */
    fun representativeCoordinate(cluster: PlaceCluster): Pair<Double, Double> {
        if (cluster.items.size <= 1) return cluster.latitude to cluster.longitude
        var best = cluster.items.first()
        var bestCount = -1
        for (candidate in cluster.items) {
            var nearby = 0
            for (other in cluster.items) {
                if (abs(other.latitude - candidate.latitude) <= 0.0015 &&
                    abs(other.longitude - candidate.longitude) <= 0.0015
                ) {
                    nearby += 1
                }
            }
            if (nearby > bestCount) {
                bestCount = nearby
                best = candidate
            }
        }
        return best.latitude to best.longitude
    }

    private fun mercatorLatRad(lat: Double): Double {
        val clamped = lat.coerceIn(-85.0, 85.0)
        return ln(tan(PI / 4.0 + clamped * PI / 360.0))
    }

    private fun fitZoomForPoints(
        points: List<GeotaggedMedia>,
        viewWidthDp: Double,
        viewHeightDp: Double,
        minZoom: Double,
        maxZoom: Double,
    ): PlaceCameraTarget {
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLng = Double.POSITIVE_INFINITY
        var maxLng = Double.NEGATIVE_INFINITY
        for (p in points) {
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLng) minLng = p.longitude
            if (p.longitude > maxLng) maxLng = p.longitude
        }
        val centerLat = (minLat + maxLat) / 2.0
        val centerLng = (minLng + maxLng) / 2.0
        if (points.size <= 1 || ((maxLat - minLat) < 1e-5 && (maxLng - minLng) < 1e-5)) {
            return PlaceCameraTarget(centerLat, centerLng, maxZoom)
        }
        val availW = (viewWidthDp - 96.0).coerceAtLeast(120.0)
        val availH = (viewHeightDp - 140.0).coerceAtLeast(120.0)
        val latFrac = abs(mercatorLatRad(maxLat) - mercatorLatRad(minLat)) / PI
        val lngFrac = abs(maxLng - minLng) / 360.0
        val latZoom = if (latFrac > 1e-7) log2(availH / (512.0 * latFrac)) else maxZoom
        val lngZoom = if (lngFrac > 1e-7) log2(availW / (512.0 * lngFrac)) else maxZoom
        val zoom = min(latZoom, lngZoom).coerceIn(minZoom, maxZoom)
        return PlaceCameraTarget(centerLat, centerLng, zoom)
    }

    /**
     * Computes a bounded camera target for MapLibre (512px world tile scale):
     * - Single spot or nearby spots settle at INITIAL_MAX_ZOOM (never overly zoomed in).
     * - Multiple regional areas fit all pins inside [INITIAL_MIN_ZOOM, INITIAL_MAX_ZOOM].
     * - On initial load, if pins span continents (would zoom below INITIAL_MIN_ZOOM), focuses on
     *   the densest primary region so the map opens at a comfortable zoom without empty ocean.
     */
    fun computeCameraTarget(
        points: List<GeotaggedMedia>,
        viewWidthDp: Double = 390.0,
        viewHeightDp: Double = 640.0,
        initial: Boolean = true,
    ): PlaceCameraTarget? {
        if (points.isEmpty()) return null
        val minZ = if (initial) INITIAL_MIN_ZOOM else FIT_ALL_MIN_ZOOM
        val maxZ = INITIAL_MAX_ZOOM
        val full = fitZoomForPoints(points, viewWidthDp, viewHeightDp, FIT_ALL_MIN_ZOOM, maxZ)
        if (!initial || full.zoom >= minZ) {
            return full.copy(zoom = full.zoom.coerceIn(minZ, maxZ))
        }
        var bestGroup = listOf(points.first())
        for (anchor in points) {
            val nearby = points.filter {
                abs(it.latitude - anchor.latitude) <= 3.0 && abs(it.longitude - anchor.longitude) <= 3.0
            }
            if (nearby.size > bestGroup.size) {
                bestGroup = nearby
            }
        }
        return fitZoomForPoints(bestGroup, viewWidthDp, viewHeightDp, minZ, maxZ)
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
