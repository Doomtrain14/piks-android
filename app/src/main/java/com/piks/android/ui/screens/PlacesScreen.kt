package com.piks.android.ui.screens

import org.osmdroid.views.Projection
import android.view.animation.OvershootInterpolator
import android.graphics.Point
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.piks.android.crypto.VaultManager
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.MediaItem
import com.piks.android.data.prefs.ThemeMode
import com.piks.android.media.GeotaggedMedia
import com.piks.android.media.PiksImageRequest
import com.piks.android.media.PlaceCluster
import com.piks.android.media.PlaceClusterer
import com.piks.android.media.PlaceNameResolver
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksIconPlaces
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

private const val PLACES_MAX_ZOOM = 19.0

/**
 * Map pin that grows out of its location point with a springy pop when it first appears.
 */
private class PopInMarker(mapView: MapView) : Marker(mapView) {
    private var popScale = 1f
    private val pixel = Point()

    fun popIn(mapView: MapView, delayMs: Long) {
        popScale = 0f
        setAlpha(0f)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460L
            startDelay = delayMs
            interpolator = OvershootInterpolator(1.8f)
            addUpdateListener { anim ->
                popScale = anim.animatedValue as Float
                setAlpha((anim.animatedFraction * 2.5f).coerceAtMost(1f))
                mapView.invalidate()
            }
            start()
        }
    }

    override fun draw(canvas: Canvas, pj: Projection) {
        if (popScale >= 0.999f && popScale <= 1.001f) {
            super.draw(canvas, pj)
            return
        }
        pj.toPixels(position, pixel)
        canvas.save()
        canvas.scale(popScale, popScale, pixel.x.toFloat(), pixel.y.toFloat())
        super.draw(canvas, pj)
        canvas.restore()
    }
}

private fun buildEsriTileSource(
    name: String,
    servicePath: String,
    opaqueBackdropArgb: Int? = null,
): OnlineTileSourceBase {
    return object : OnlineTileSourceBase(
        name,
        0,
        16,
        256,
        "",
        arrayOf("https://services.arcgisonline.com/arcgis/rest/services/Canvas/$servicePath/MapServer/tile/"),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex)
        }

        private fun normalizeBitmap(raw: Bitmap?): Drawable? {
            raw ?: return null
            if (opaqueBackdropArgb == null || !raw.hasAlpha()) {
                return BitmapDrawable(raw)
            }
            // Composite Esri RGBA PNG base tiles (e.g. coastal z=13 with RGBA(0,0,0,0) ocean pixels)
            // onto a solid backdrop so transparent pixels never render black via BitmapPool reuse.
            val out = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(opaqueBackdropArgb)
            canvas.drawBitmap(raw, 0f, 0f, null)
            raw.recycle()
            return BitmapDrawable(out)
        }

        override fun getDrawable(aFilePath: String): Drawable? {
            return try {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                normalizeBitmap(BitmapFactory.decodeFile(aFilePath, opts))
            } catch (_: Throwable) {
                null
            }
        }

        override fun getDrawable(aFileInputStream: InputStream): Drawable? {
            return try {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                normalizeBitmap(BitmapFactory.decodeStream(aFileInputStream, null, opts))
            } catch (_: Throwable) {
                null
            }
        }
    }
}

private val ESRI_LIGHT_GRAY_BASE = buildEsriTileSource(
    name = "EsriLightGrayBase",
    servicePath = "World_Light_Gray_Base",
    opaqueBackdropArgb = android.graphics.Color.rgb(212, 218, 224),
)
private val ESRI_LIGHT_GRAY_REF = buildEsriTileSource(
    name = "EsriLightGrayRef",
    servicePath = "World_Light_Gray_Reference",
    opaqueBackdropArgb = null,
)
private val ESRI_DARK_GRAY_BASE = buildEsriTileSource(
    name = "EsriDarkGrayBase",
    servicePath = "World_Dark_Gray_Base",
    opaqueBackdropArgb = android.graphics.Color.rgb(34, 38, 44),
)
private val ESRI_DARK_GRAY_REF = buildEsriTileSource(
    name = "EsriDarkGrayRef",
    servicePath = "World_Dark_Gray_Reference",
    opaqueBackdropArgb = null,
)

private val tilePrefetchClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
}

private fun latLngToTileXY(latDeg: Double, lngDeg: Double, zoom: Int): Pair<Int, Int> {
    val n = (1 shl zoom).toDouble()
    val clampedLat = latDeg.coerceIn(-85.0511, 85.0511)
    val latRad = clampedLat * PI / 180.0
    val x = floor((lngDeg + 180.0) / 360.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
    val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n)
        .toInt()
        .coerceIn(0, (1 shl zoom) - 1)
    return x to y
}

/**
 * Computes a deduplicated, bounded list of `(z, x, y)` tile indices covering the user's
 * geotagged photo regions across overview and detail zoom levels so Places loads instantly.
 */
private fun computePhotoAreaTileIndices(
    points: List<GeotaggedMedia>,
    maxZoom: Int,
    maxTiles: Int = 110,
): List<Long> {
    if (points.isEmpty()) return emptyList()
    val result = LinkedHashSet<Long>()
    val zoomSpecs = listOf(
        4 to 0,
        7 to 0,
        10 to 1,
        12 to 1,
        14 to 1,
    ).filter { it.first <= maxZoom }

    for ((z, radius) in zoomSpecs) {
        val maxCoord = (1 shl z) - 1
        val seenCenters = HashSet<Long>()
        for (pt in points) {
            val (cx, cy) = latLngToTileXY(pt.latitude, pt.longitude, z)
            val centerKey = (cx.toLong() shl 24) or cy.toLong()
            if (!seenCenters.add(centerKey)) continue
            for (dx in -radius..radius) {
                for (dy in -radius..radius) {
                    val tx = (cx + dx).coerceIn(0, maxCoord)
                    val ty = (cy + dy).coerceIn(0, maxCoord)
                    result.add(MapTileIndex.getTileIndex(z, tx, ty))
                    if (result.size >= maxTiles) return result.toList()
                }
            }
        }
    }
    return result.toList()
}

private suspend fun prefetchPhotoAreaTiles(
    points: List<GeotaggedMedia>,
    sources: List<OnlineTileSourceBase>,
    maxZoom: Int,
) = withContext(Dispatchers.IO) {
    val indices = computePhotoAreaTileIndices(points, maxZoom = maxZoom, maxTiles = 96)
    if (indices.isEmpty() || sources.isEmpty()) return@withContext
    val writer = try {
        SqlTileWriter()
    } catch (_: Throwable) {
        return@withContext
    }
    val sem = Semaphore(4)
    val expiry = System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
    try {
        coroutineScope {
            val jobs = sources.flatMap { source ->
                indices.map { idx ->
                    async {
                        if (writer.exists(source, idx)) return@async
                        sem.withPermit {
                            if (writer.exists(source, idx)) return@withPermit
                            val url = source.getTileURLString(idx)
                            val req = Request.Builder()
                                .url(url)
                                .header("User-Agent", "PiksAndroid/1.0 (Self-Hosted Photo Library)")
                                .get()
                                .build()
                            try {
                                tilePrefetchClient.newCall(req).execute().use { resp ->
                                    if (resp.isSuccessful) {
                                        val bytes = resp.body?.bytes()
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            writer.saveFile(source, idx, ByteArrayInputStream(bytes), expiry)
                                        }
                                    }
                                }
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        }
    } finally {
        try {
            writer.onDetach()
        } catch (_: Throwable) {
        }
    }
}

/**
 * Color matrix that converts standard free OpenStreetMap tiles into a crisp dark charcoal
 * basemap (inverts luminance while preserving natural map hues, zero API key required).
 */
private fun buildOsmDarkModeColorFilter(): ColorMatrixColorFilter {
    // Invert RGB + apply 180-degree hue rotation matrix so oceans stay cool navy & roads stay crisp
    val invert = ColorMatrix(
        floatArrayOf(
            -0.90f, 0f, 0f, 0f, 240f,
            0f, -0.90f, 0f, 0f, 240f,
            0f, 0f, -0.90f, 0f, 240f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val hue180 = ColorMatrix(
        floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    invert.postConcat(hue180)
    return ColorMatrixColorFilter(invert)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesScreen(
    items: List<MediaItem>,
    loading: Boolean,
    vaultStatus: VaultStatus,
    metaVersion: Long,
    mapTheme: ThemeMode = ThemeMode.SYSTEM,
    vaultManager: VaultManager,
    placeNameResolver: PlaceNameResolver,
    imageLoader: ImageLoader,
    onRefresh: () -> Unit,
    onSetMapTheme: (ThemeMode) -> Unit = {},
    onOpenVaultUnlock: () -> Unit,
    onOpenPlaceLightbox: (items: List<MediaItem>, index: Int) -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

    // Configure high-throughput persistent osmdroid tile cache inside app cacheDir (zero external tracking)
    remember(context) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = "PiksAndroid/1.0 (Self-Hosted Photo Library)"
        val baseDir = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        cfg.osmdroidBasePath = baseDir
        cfg.osmdroidTileCache = File(baseDir, "tiles").apply { mkdirs() }
        cfg.tileDownloadThreads = 8
        cfg.tileFileSystemThreads = 4
        cfg.tileDownloadMaxQueueSize = 80
        cfg.tileFileSystemMaxQueueSize = 80
        cfg.cacheMapTileCount = 64
        cfg.tileFileSystemCacheMaxBytes = 128L * 1024L * 1024L
        cfg.tileFileSystemCacheTrimBytes = 96L * 1024L * 1024L
        cfg.isMapViewHardwareAccelerated = true
        true
    }

    val geotaggedPoints = remember(items, vaultUnlocked, metaVersion) {
        items.mapNotNull { item ->
            val exif = if (item.isEncrypted) {
                if (vaultUnlocked) vaultManager.getCachedMetadata(item.id)?.exif else null
            } else {
                item.exif
            }
            val lat = exif?.latitude
            val lng = exif?.longitude
            if (PlaceClusterer.isValidCoordinate(lat, lng)) {
                GeotaggedMedia(item = item, latitude = lat!!, longitude = lng!!)
            } else {
                null
            }
        }
    }

    val lockedEncryptedCount = remember(items, vaultUnlocked) {
        if (vaultUnlocked) 0 else items.count { it.isEncrypted }
    }

    var mapZoom by remember { mutableDoubleStateOf(4.0) }
    var selectedCluster by remember { mutableStateOf<PlaceCluster?>(null) }
    var hasAutoFitted by remember { mutableStateOf(false) }
    // Synced Dark/Light map preference (follows app theme when SYSTEM, or stays LIGHT/DARK across devices)
    val mapDark = when (mapTheme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> c.isDark
    }
    var simpleMap by remember { mutableStateOf(true) }
    val clusters = remember(geotaggedPoints, mapZoom) {
        PlaceClusterer.cluster(geotaggedPoints, mapZoom)
    }

    // Create a fresh isolated MapTileProviderBasic per basemap style change so dark tiles can NEVER
    // pollute light-mode MapTileCache / MapTileApproximater at any zoom level, even across toggles.
    val darkTileFilter = remember { buildOsmDarkModeColorFilter() }
    val lightRefOverlay = remember(context) {
        TilesOverlay(MapTileProviderBasic(context, ESRI_LIGHT_GRAY_REF), context).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }
    val darkRefOverlay = remember(context) {
        TilesOverlay(MapTileProviderBasic(context, ESRI_DARK_GRAY_REF), context).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
    }
    var appliedStyleKey by remember { mutableStateOf("") }

    @SuppressLint("ClickableViewAccessibility")
    val mapView = remember {
        MapView(context, MapTileProviderBasic(context, if (mapDark) ESRI_DARK_GRAY_BASE else ESRI_LIGHT_GRAY_BASE)).apply {
            setMultiTouchControls(true)
            isFlingEnabled = true
            // Keep native 1:1 tile sharpness so Esri text labels stay crisp without 3x DPI stretch blur
            isTilesScaledToDpi = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isForceDarkAllowed = false
            }
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(85.0, -85.0, 0)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 2.0
            maxZoomLevel = PLACES_MAX_ZOOM
            controller.setZoom(3.5)
            controller.setCenter(GeoPoint(20.0, 0.0))
            // Keep all pan/drag gestures owned by the map so parent drawers/pagers never steal swipes
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        }
    }

    // Proactively cache map tiles around all user photo regions into osmdroid's persistent SqlTileWriter
    LaunchedEffect(geotaggedPoints, mapDark, simpleMap) {
        if (geotaggedPoints.isEmpty()) return@LaunchedEffect
        val sources: List<OnlineTileSourceBase> = if (simpleMap) {
            if (mapDark) listOf(ESRI_DARK_GRAY_BASE, ESRI_DARK_GRAY_REF) else listOf(ESRI_LIGHT_GRAY_BASE, ESRI_LIGHT_GRAY_REF)
        } else {
            listOf(TileSourceFactory.MAPNIK)
        }
        prefetchPhotoAreaTiles(
            points = geotaggedPoints,
            sources = sources,
            maxZoom = if (simpleMap) 16 else 18,
        )
    }

    // Manage basemap provider & Esri reference overlay ONLY when style/theme changes
    val mapLoadingBgArgb = remember(mapDark) {
        if (mapDark) android.graphics.Color.rgb(34, 38, 44) else android.graphics.Color.rgb(238, 240, 244)
    }
    LaunchedEffect(mapDark, simpleMap) {
        val styleKey = "${simpleMap}_$mapDark"
        mapView.setBackgroundColor(mapLoadingBgArgb)
        mapView.overlays.remove(lightRefOverlay)
        mapView.overlays.remove(darkRefOverlay)
        if (simpleMap) {
            // Esri Canvas tiles stop at z16; deeper zoom upscales the cached z16 tiles (as MapKit does on iOS)
            mapView.maxZoomLevel = PLACES_MAX_ZOOM
            if (appliedStyleKey != styleKey) {
                val targetSource = if (mapDark) ESRI_DARK_GRAY_BASE else ESRI_LIGHT_GRAY_BASE
                if (appliedStyleKey.isNotEmpty() || mapView.tileProvider.tileSource.name() != targetSource.name()) {
                    mapView.setTileProvider(MapTileProviderBasic(context, targetSource))
                }
                appliedStyleKey = styleKey
            }
            mapView.overlayManager.tilesOverlay.loadingBackgroundColor = mapLoadingBgArgb
            mapView.overlayManager.tilesOverlay.loadingLineColor = android.graphics.Color.TRANSPARENT
            mapView.overlayManager.tilesOverlay.setColorFilter(null)
            mapView.overlays.add(0, if (mapDark) darkRefOverlay else lightRefOverlay)
        } else {
            mapView.maxZoomLevel = PLACES_MAX_ZOOM
            if (appliedStyleKey != styleKey) {
                mapView.setTileProvider(MapTileProviderBasic(context, TileSourceFactory.MAPNIK))
                appliedStyleKey = styleKey
            }
            mapView.overlayManager.tilesOverlay.loadingBackgroundColor = mapLoadingBgArgb
            mapView.overlayManager.tilesOverlay.loadingLineColor = android.graphics.Color.TRANSPARENT
            mapView.overlayManager.tilesOverlay.setColorFilter(if (mapDark) darkTileFilter else null)
        }
        mapView.invalidate()
    }

    fun fitAllPins(animate: Boolean) {
        if (geotaggedPoints.isEmpty()) return
        if (geotaggedPoints.size == 1) {
            val pt = geotaggedPoints.first()
            if (animate) {
                mapView.controller.animateTo(GeoPoint(pt.latitude, pt.longitude), 13.0, 500L)
            } else {
                mapView.controller.setZoom(13.0)
                mapView.controller.setCenter(GeoPoint(pt.latitude, pt.longitude))
            }
            mapZoom = 13.0
            return
        }
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLng = Double.MAX_VALUE
        var maxLng = -Double.MAX_VALUE
        for (p in geotaggedPoints) {
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLng) minLng = p.longitude
            if (p.longitude > maxLng) maxLng = p.longitude
        }
        val latPad = ((maxLat - minLat) * 0.18).coerceAtLeast(0.02)
        val lngPad = ((maxLng - minLng) * 0.18).coerceAtLeast(0.02)
        val box = BoundingBox(
            (maxLat + latPad).coerceAtMost(85.0),
            (maxLng + lngPad).coerceAtMost(180.0),
            (minLat - latPad).coerceAtLeast(-85.0),
            (minLng - lngPad).coerceAtLeast(-180.0),
        )
        mapView.post {
            try {
                mapView.zoomToBoundingBox(box, animate, 80)
                mapZoom = mapView.zoomLevelDouble
            } catch (_: Exception) {
            }
        }
    }

    // Auto-fit once geotagged photos arrive
    LaunchedEffect(geotaggedPoints.size) {
        if (geotaggedPoints.isNotEmpty() && !hasAutoFitted) {
            hasAutoFitted = true
            fitAllPins(animate = false)
        }
    }

    // Lifecycle binding + zoom listener
    DisposableEffect(lifecycleOwner, mapView) {
        // Re-cluster once the zoom settles (like iOS regionDidChange) instead of on every pinch frame,
        // so pins regroup once per gesture rather than churning through intermediate layouts.
        val zoomSettled = Runnable {
            val z = mapView.zoomLevelDouble
            if (abs(z - mapZoom) >= 0.6) {
                mapZoom = z
            }
        }
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean = false
            override fun onZoom(event: ZoomEvent?): Boolean {
                mapView.removeCallbacks(zoomSettled)
                mapView.postDelayed(zoomSettled, 260L)
                return false
            }
        }
        mapView.addMapListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            mapView.removeCallbacks(zoomSettled)
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.removeMapListener(listener)
            mapView.onPause()
            lightRefOverlay.onDetach(mapView)
            darkRefOverlay.onDetach(mapView)
            mapView.onDetach()
        }
    }

    // Diff cluster markers incrementally with cached photo-thumbnail + count pin drawables
    val accentArgb = c.accent.toArgb()
    val pinDrawableCache = remember { HashMap<String, BitmapDrawable>() }
    val thumbBitmapCache = remember { HashMap<String, Bitmap>() }
    val activeMarkers = remember { LinkedHashMap<String, Marker>() }
    // Photos whose pin already popped in; regrouping on zoom reuses these covers without re-animating
    val poppedPinKeys = remember { HashSet<String>() }
    var lastMarkerAccentArgb by remember { mutableStateOf(accentArgb) }

    LaunchedEffect(clusters, accentArgb, vaultUnlocked) {
        val accentChanged = lastMarkerAccentArgb != accentArgb
        if (accentChanged) {
            lastMarkerAccentArgb = accentArgb
            pinDrawableCache.clear()
        }

        fun cachedPinDrawable(coverMediaId: String?, count: Int): BitmapDrawable {
            val thumb = coverMediaId?.let { thumbBitmapCache[it] }
            val label = if (count > 99) "99+" else count.toString()
            val key = "$accentArgb:${coverMediaId ?: "none"}:${thumb != null}:$label"
            return pinDrawableCache.getOrPut(key) {
                if (thumb != null && !thumb.isRecycled) {
                    createPhotoClusterPinDrawable(context, thumb, count, accentArgb)
                } else {
                    createClusterPinDrawable(context, count, accentArgb)
                }
            }
        }

        val desiredById = clusters.associateBy { it.id }
        var changed = false

        // Remove only vanished cluster markers
        val removedIds = activeMarkers.keys.filter { it !in desiredById }
        for (id in removedIds) {
            activeMarkers.remove(id)?.let { marker ->
                mapView.overlays.remove(marker)
                changed = true
            }
        }

        // Update existing or add newly formed cluster markers (immediately using cached thumb or fallback)
        val pendingThumbLoads = mutableListOf<Pair<PlaceCluster, Marker>>()
        var newMarkerCount = 0
        for (cluster in clusters) {
            val coverItem = cluster.items.firstOrNull()?.item
            val coverId = if (coverItem != null && (!coverItem.isEncrypted || vaultUnlocked)) coverItem.id else null
            val existing = activeMarkers[cluster.id]
            val marker: Marker
            if (existing != null) {
                marker = existing
                if (accentChanged || (coverId != null && thumbBitmapCache[coverId] != null)) {
                    marker.icon = cachedPinDrawable(coverId, cluster.count)
                    changed = true
                }
                marker.setOnMarkerClickListener { _, _ ->
                    selectedCluster = cluster
                    true
                }
            } else {
                marker = PopInMarker(mapView).apply {
                    position = GeoPoint(cluster.latitude, cluster.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = cachedPinDrawable(coverId, cluster.count)
                    setOnMarkerClickListener { _, _ ->
                        selectedCluster = cluster
                        true
                    }
                }
                activeMarkers[cluster.id] = marker
                mapView.overlays.add(marker)
                val popKey = cluster.items.firstOrNull()?.item?.id ?: cluster.id
                if (poppedPinKeys.add(popKey)) {
                    marker.popIn(mapView, delayMs = (newMarkerCount++ * 28L).coerceAtMost(320L))
                }
                changed = true
            }
            if (coverItem != null && coverId != null && thumbBitmapCache[coverId] == null) {
                pendingThumbLoads += cluster to marker
            }
        }

        if (changed) {
            mapView.invalidate()
        }

        // Load missing cluster cover thumbnails in parallel and upgrade markers in-place
        if (pendingThumbLoads.isNotEmpty()) {
            val sem = Semaphore(4)
            pendingThumbLoads.forEach { (cluster, marker) ->
                val coverItem = cluster.items.firstOrNull()?.item ?: return@forEach
                launch {
                    val bmp = sem.withPermit {
                        withContext(Dispatchers.IO) {
                            try {
                                val req = ImageRequest.Builder(context)
                                    .data(
                                        PiksImageRequest(
                                            item = coverItem,
                                            fullSize = false,
                                            vaultUnlocked = vaultUnlocked,
                                        ),
                                    )
                                    .size(144, 144)
                                    .allowHardware(false)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build()
                                val res = imageLoader.execute(req)
                                val raw = (res as? SuccessResult)?.image?.toBitmap()
                                if (raw != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && raw.config == Bitmap.Config.HARDWARE) {
                                    raw.copy(Bitmap.Config.ARGB_8888, false)
                                } else {
                                    raw
                                }
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    }
                    if (bmp != null && !bmp.isRecycled) {
                        thumbBitmapCache[coverItem.id] = bmp
                        if (activeMarkers[cluster.id] === marker) {
                            marker.icon = cachedPinDrawable(coverItem.id, cluster.count)
                            mapView.invalidate()
                        }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Top floating summary pill
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(c.surface.copy(alpha = 0.92f))
                .border(1.dp, c.border, RoundedCornerShape(999.dp))
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiksIconPlaces(active = true, modifier = Modifier.size(16.dp))
            Text(
                text = when {
                    loading && geotaggedPoints.isEmpty() -> "Loading places…"
                    geotaggedPoints.isEmpty() -> "No geotagged photos yet"
                    else -> "${geotaggedPoints.size} ${if (geotaggedPoints.size == 1) "photo" else "photos"} · ${clusters.size} ${if (clusters.size == 1) "place" else "places"}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = c.ink,
            )
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp).padding(end = 2.dp),
                    strokeWidth = 2.dp,
                    color = c.accent,
                )
            } else {
                IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh places",
                        tint = c.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Right-side map style (Dark/Light + Simple/Detailed) & zoom controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface.copy(alpha = 0.92f))
                    .border(1.dp, c.border, RoundedCornerShape(12.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconButton(
                    onClick = {
                        onSetMapTheme(if (mapDark) ThemeMode.LIGHT else ThemeMode.DARK)
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (mapDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (mapDark) "Switch map to light style" else "Switch map to dark style",
                        tint = c.accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(modifier = Modifier.size(width = 24.dp, height = 1.dp).background(c.border))
                IconButton(
                    onClick = { simpleMap = !simpleMap },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = if (simpleMap) "Switch to detailed OpenStreetMap" else "Switch to clean minimalist map",
                        tint = if (simpleMap) c.accent else c.ink,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface.copy(alpha = 0.92f))
                    .border(1.dp, c.border, RoundedCornerShape(12.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconButton(
                    onClick = {
                        mapView.controller.zoomIn()
                        mapZoom = mapView.zoomLevelDouble
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Zoom in", tint = c.ink, modifier = Modifier.size(19.dp))
                }
                Box(modifier = Modifier.size(width = 24.dp, height = 1.dp).background(c.border))
                IconButton(
                    onClick = {
                        mapView.controller.zoomOut()
                        mapZoom = mapView.zoomLevelDouble
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Zoom out", tint = c.ink, modifier = Modifier.size(19.dp))
                }
                if (geotaggedPoints.isNotEmpty()) {
                    Box(modifier = Modifier.size(width = 24.dp, height = 1.dp).background(c.border))
                    IconButton(
                        onClick = { fitAllPins(animate = true) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Outlined.FitScreen,
                            contentDescription = "Fit all places",
                            tint = c.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // Subtle basemap attribution pill
        Text(
            text = if (simpleMap) "© Esri · Clean" else "© OpenStreetMap · Detailed",
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(c.surface.copy(alpha = 0.78f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )

        // Calm centered prompt when no geotagged items are visible
        if (!loading && geotaggedPoints.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface.copy(alpha = 0.94f))
                    .border(1.dp, c.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (lockedEncryptedCount > 0) Icons.Outlined.Lock else Icons.Outlined.MyLocation,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = if (lockedEncryptedCount > 0) "Unlock Vault to map encrypted photos" else "No location data found",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (lockedEncryptedCount > 0) {
                        "$lockedEncryptedCount encrypted items may contain private GPS EXIF coordinates."
                    } else {
                        "Photos and videos uploaded with GPS EXIF metadata appear here privately via OpenStreetMap."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    textAlign = TextAlign.Center,
                )
                if (lockedEncryptedCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    PiksPrimaryButton(text = "Unlock Vault", onClick = onOpenVaultUnlock)
                }
            }
        }
    }

    // Bottom sheet previewing all photos in the tapped Place cluster with reverse-geocoded place name
    selectedCluster?.let { cluster ->
        val clusterMedia = remember(cluster) { cluster.items.map { it.item } }
        val placeholder = remember(c.surfaceSubtle) { ColorPainter(c.surfaceSubtle) }
        var resolvedPlaceLabel by remember(cluster.id) {
            mutableStateOf(
                cluster.items.firstNotNullOfOrNull { it.item.placeName }
                    ?: placeNameResolver.getCached(cluster.latitude, cluster.longitude),
            )
        }
        LaunchedEffect(cluster.id) {
            if (resolvedPlaceLabel.isNullOrBlank()) {
                resolvedPlaceLabel = placeNameResolver.resolve(cluster.latitude, cluster.longitude)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { selectedCluster = null },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resolvedPlaceLabel
                                ?: "${cluster.count} ${if (cluster.count == 1) "Memory" else "Memories"} Here",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.ink,
                        )
                        Text(
                            text = if (resolvedPlaceLabel != null) {
                                "${cluster.count} ${if (cluster.count == 1) "item" else "items"} · " +
                                    String.format(Locale.US, "%.3f°, %.3f°", cluster.latitude, cluster.longitude)
                            } else {
                                String.format(Locale.US, "%.4f°, %.4f°", cluster.latitude, cluster.longitude)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    if (cluster.count > 1 && mapView.zoomLevelDouble < PLACES_MAX_ZOOM - 1.0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accentSoft)
                                .clickable {
                                    selectedCluster = null
                                    val nextZ = (mapView.zoomLevelDouble + 2.5).coerceAtMost(PLACES_MAX_ZOOM)
                                    mapView.controller.animateTo(
                                        GeoPoint(cluster.latitude, cluster.longitude),
                                        nextZ,
                                        450L,
                                    )
                                    mapZoom = nextZ
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                            Text("Zoom in", style = MaterialTheme.typography.labelMedium, color = c.accentInk)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    itemsIndexed(clusterMedia, key = { _, it -> it.id }) { idx, media ->
                        val req = remember(media.id, vaultUnlocked) {
                            ImageRequest.Builder(context)
                                .data(PiksImageRequest(item = media, fullSize = false, vaultUnlocked = vaultUnlocked))
                                .size(360, 360)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.surfaceSubtle)
                                .clickable {
                                    selectedCluster = null
                                    onOpenPlaceLightbox(clusterMedia, idx)
                                },
                        ) {
                            AsyncImage(
                                model = req,
                                contentDescription = media.filename ?: "Place photo",
                                imageLoader = imageLoader,
                                placeholder = placeholder,
                                error = placeholder,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (media.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = FormatUtils.formatDuration(media.durationSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders a rounded-square photo thumbnail map pin with crisp white border, bottom pointer tail,
 * soft shadow, and a top-right accent count badge (e.g. 2, 14, 99+) for multi-photo clusters.
 */
private fun createPhotoClusterPinDrawable(
    context: Context,
    thumb: Bitmap,
    count: Int,
    accentArgb: Int,
): BitmapDrawable {
    val safeThumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && thumb.config == Bitmap.Config.HARDWARE) {
        thumb.copy(Bitmap.Config.ARGB_8888, false) ?: return createClusterPinDrawable(context, count, accentArgb)
    } else {
        thumb
    }
    val d = context.resources.displayMetrics.density
    val cardSize = 48f * d
    val padTop = 10f * d
    val padSide = 10f * d
    val tailH = 7f * d
    val padBottom = 4f * d
    val totalW = (cardSize + padSide * 2f).toInt()
    val totalH = (padTop + cardSize + tailH + padBottom).toInt()

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cardLeft = padSide
    val cardTop = padTop
    val cardRect = RectF(cardLeft, cardTop, cardLeft + cardSize, cardTop + cardSize)
    val cornerR = 10f * d
    val borderW = 2.5f * d

    // Subtle drop shadow + white frame
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(4f * d, 0f, 1.5f * d, android.graphics.Color.argb(95, 0, 0, 0))
    }
    canvas.drawRoundRect(cardRect, cornerR, cornerR, framePaint)

    // Bottom pointer triangle
    val cx = cardLeft + cardSize / 2f
    val tailPath = Path().apply {
        moveTo(cx - 5.5f * d, cardRect.bottom - 1f * d)
        lineTo(cx + 5.5f * d, cardRect.bottom - 1f * d)
        lineTo(cx, cardRect.bottom + tailH)
        close()
    }
    val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawPath(tailPath, tailPaint)

    // Center-cropped photo thumbnail inside rounded frame
    val innerRect = RectF(
        cardRect.left + borderW,
        cardRect.top + borderW,
        cardRect.right - borderW,
        cardRect.bottom - borderW,
    )
    val clipPath = Path().apply {
        addRoundRect(innerRect, cornerR - borderW * 0.6f, cornerR - borderW * 0.6f, Path.Direction.CW)
    }
    canvas.save()
    canvas.clipPath(clipPath)
    val srcSide = minOf(safeThumb.width, safeThumb.height).coerceAtLeast(1)
    val srcX = (safeThumb.width - srcSide) / 2
    val srcY = (safeThumb.height - srcSide) / 2
    val srcRect = Rect(srcX, srcY, srcX + srcSide, srcY + srcSide)
    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(safeThumb, srcRect, innerRect, imgPaint)
    canvas.restore()
    if (safeThumb !== thumb) {
        safeThumb.recycle()
    }

    // Crisp outer accent hairline
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (accentArgb and 0x00FFFFFF) or (0x88 shl 24)
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
    }
    canvas.drawRoundRect(cardRect, cornerR, cornerR, rimPaint)

    // Top-right photo count pill badge
    if (count > 1) {
        val label = if (count > 99) "99+" else count.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 10.5f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textW = textPaint.measureText(label)
        val badgeH = 19f * d
        val badgeW = maxOf(badgeH, textW + 10f * d)
        val badgeRight = minOf(totalW - 2f * d, cardRect.right + 6f * d)
        val badgeTop = maxOf(2f * d, cardRect.top - 6f * d)
        val badgeRect = RectF(badgeRight - badgeW, badgeTop, badgeRight, badgeTop + badgeH)

        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            style = Paint.Style.FILL
        }
        val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * d
        }
        canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgeBg)
        canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgeBorder)

        val fm = textPaint.fontMetrics
        val baseline = badgeRect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, badgeRect.centerX(), baseline, textPaint)
    }

    return BitmapDrawable(context.resources, bmp)
}

private fun createClusterPinDrawable(
    context: Context,
    count: Int,
    accentArgb: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizeDp = when {
        count >= 50 -> 44f
        count >= 10 -> 40f
        count > 1 -> 36f
        else -> 28f
    }
    val px = (sizeDp * density).toInt().coerceAtLeast(36)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = px / 2f
    val cy = px / 2f
    val outerR = px / 2f - 2f * density

    // Soft outer halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (accentArgb and 0x00FFFFFF) or (0x44 shl 24)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, outerR + 1.5f * density, haloPaint)

    // Crisp accent circle
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, outerR - 1.5f * density, fillPaint)

    // White border ring
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }
    canvas.drawCircle(cx, cy, outerR - 1.5f * density, borderPaint)

    if (count > 1) {
        val label = if (count > 99) "99+" else count.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = (if (label.length >= 3) 11f else 13f) * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, cx, baseline, textPaint)
    } else {
        // Clean inner dot for single-photo pin
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, 4f * density, dotPaint)
    }
    return BitmapDrawable(context.resources, bmp)
}
