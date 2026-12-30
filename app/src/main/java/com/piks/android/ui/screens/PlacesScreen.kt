package com.piks.android.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FitScreen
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import com.piks.android.media.ResolvedPlaceInfo
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
import com.piks.android.ui.components.PiksIconPlaces
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.util.Locale
import kotlin.math.abs

private const val PLACES_MIN_ZOOM = 1.5
private const val PLACES_MAX_ZOOM = 19.0
private const val OPENFREEMAP_LIGHT_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val OPENFREEMAP_DARK_STYLE = "https://tiles.openfreemap.org/styles/fiord"
private const val PIN_SOURCE_ID = "piks-cluster-pins-source"
private const val PIN_LAYER_ID = "piks-cluster-pins-layer"
private const val PROP_CLUSTER_ID = "clusterId"
private const val PROP_IMAGE_ID = "imageId"
private const val PROP_SCALE = "scale"
private const val PROP_OPACITY = "opacity"

private data class PinPopTiming(
    val startMs: Long,
    val durationMs: Long = 420L,
)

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

    // Initialize MapLibre Native once before creating MapView (zero API key required for OpenFreeMap)
    remember(context) {
        MapLibre.getInstance(context.applicationContext)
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

    var mapZoom by remember { mutableDoubleStateOf(3.5) }
    var selectedCluster by remember { mutableStateOf<PlaceCluster?>(null) }
    var hasAutoFitted by remember { mutableStateOf(false) }

    // OpenFreeMap vector theme: liberty for light mode, dark for dark mode
    val mapDark = when (mapTheme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> c.isDark
    }
    val styleUrl = if (mapDark) OPENFREEMAP_DARK_STYLE else OPENFREEMAP_LIGHT_STYLE

    val clusters = remember(geotaggedPoints, mapZoom) {
        PlaceClusterer.cluster(geotaggedPoints, mapZoom)
    }
    val latestClusters by rememberUpdatedState(clusters)

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }
    var styleEpoch by remember { mutableIntStateOf(0) }
    var loadedStyleUrl by remember { mutableStateOf("") }

    @SuppressLint("ClickableViewAccessibility")
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            // Keep pan/pinch gestures owned by the map so parent drawers/pagers never steal swipes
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
            getMapAsync { map ->
                map.setMinZoomPreference(PLACES_MIN_ZOOM)
                map.setMaxZoomPreference(PLACES_MAX_ZOOM)
                map.uiSettings.apply {
                    isAttributionEnabled = false
                    isLogoEnabled = false
                    isCompassEnabled = true
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                }
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(20.0, 0.0))
                    .zoom(3.5)
                    .build()
                map.addOnCameraIdleListener {
                    val z = map.cameraPosition.zoom
                    if (abs(z - mapZoom) >= 0.6) {
                        mapZoom = z
                    }
                }
                map.addOnMapClickListener { latLng ->
                    val screenPt = map.projection.toScreenLocation(latLng)
                    val slop = 14f * context.resources.displayMetrics.density
                    val hitBox = RectF(
                        screenPt.x - slop,
                        screenPt.y - slop,
                        screenPt.x + slop,
                        screenPt.y + slop,
                    )
                    val features = map.queryRenderedFeatures(hitBox, PIN_LAYER_ID)
                    val tappedId = features.firstOrNull()?.getStringProperty(PROP_CLUSTER_ID)
                    if (tappedId != null) {
                        val hit = latestClusters.firstOrNull { it.id == tappedId }
                        if (hit != null) {
                            selectedCluster = hit
                            return@addOnMapClickListener true
                        }
                    }
                    false
                }
                mapLibreMap = map
            }
        }
    }

    // Load or switch OpenFreeMap vector style (liberty / dark) and attach the cluster pin layer
    LaunchedEffect(mapLibreMap, styleUrl) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (loadedStyleUrl == styleUrl && activeStyle?.isFullyLoaded == true) return@LaunchedEffect
        loadedStyleUrl = styleUrl
        map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
            if (style.getSource(PIN_SOURCE_ID) == null) {
                style.addSource(GeoJsonSource(PIN_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
            }
            if (style.getLayer(PIN_LAYER_ID) == null) {
                style.addLayer(
                    SymbolLayer(PIN_LAYER_ID, PIN_SOURCE_ID).withProperties(
                        PropertyFactory.iconImage(Expression.get(PROP_IMAGE_ID)),
                        PropertyFactory.iconSize(Expression.get(PROP_SCALE)),
                        PropertyFactory.iconOpacity(Expression.get(PROP_OPACITY)),
                        PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true),
                    ),
                )
            }
            activeStyle = style
            styleEpoch += 1
        }
    }

    fun framePins(initial: Boolean, animate: Boolean) {
        val map = mapLibreMap ?: return
        if (geotaggedPoints.isEmpty()) return
        mapView.post {
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val widthDp = if (mapView.width > 0) mapView.width / density.toDouble() else 390.0
            val heightDp = if (mapView.height > 0) mapView.height / density.toDouble() else 640.0
            val target = PlaceClusterer.computeCameraTarget(
                points = geotaggedPoints,
                viewWidthDp = widthDp,
                viewHeightDp = heightDp,
                initial = initial,
            ) ?: return@post
            val update = CameraUpdateFactory.newLatLngZoom(
                LatLng(target.latitude, target.longitude),
                target.zoom,
            )
            try {
                if (animate) map.animateCamera(update, 500) else map.moveCamera(update)
                mapZoom = target.zoom
            } catch (_: Exception) {
            }
        }
    }

    // Auto-frame once geotagged photos arrive and the map is ready (bounded zoom)
    LaunchedEffect(geotaggedPoints.size, mapLibreMap) {
        if (geotaggedPoints.isNotEmpty() && mapLibreMap != null && !hasAutoFitted) {
            hasAutoFitted = true
            framePins(initial = true, animate = false)
        }
    }

    // Forward Android lifecycle events to MapLibre MapView
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val cur = lifecycleOwner.lifecycle.currentState
        if (cur.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (cur.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Cached photo-thumbnail + count pin bitmaps uploaded into the active MapLibre style
    val accentArgb = c.accent.toArgb()
    val pinBitmapCache = remember { HashMap<String, Bitmap>() }
    val thumbBitmapCache = remember { HashMap<String, Bitmap>() }
    val uploadedImageIds = remember(styleEpoch) { HashSet<String>() }
    // Photos whose pin already popped in; regrouping on zoom reuses these covers without re-animating
    val poppedPinKeys = remember { HashSet<String>() }
    var lastMarkerAccentArgb by remember { mutableStateOf(accentArgb) }

    LaunchedEffect(clusters, accentArgb, vaultUnlocked, styleEpoch) {
        val style = activeStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(PIN_SOURCE_ID) ?: return@LaunchedEffect

        if (lastMarkerAccentArgb != accentArgb) {
            lastMarkerAccentArgb = accentArgb
            pinBitmapCache.clear()
        }

        fun ensurePinImage(coverMediaId: String?, count: Int): String {
            val thumb = coverMediaId?.let { thumbBitmapCache[it] }
            val label = if (count > 99) "99+" else count.toString()
            val imageId = "pin_${accentArgb}_${coverMediaId ?: "none"}_${thumb != null}_$label"
            val bmp = pinBitmapCache.getOrPut(imageId) {
                if (thumb != null && !thumb.isRecycled) {
                    createPhotoClusterPinBitmap(context, thumb, count, accentArgb)
                } else {
                    createClusterPinBitmap(context, count, accentArgb)
                }
            }
            if (uploadedImageIds.add(imageId) || style.getImage(imageId) == null) {
                style.addImage(imageId, bmp)
            }
            return imageId
        }

        val imageIdByCluster = LinkedHashMap<String, String>(clusters.size)
        val pendingThumbLoads = mutableListOf<PlaceCluster>()
        val animatingPins = HashMap<String, PinPopTiming>()
        val nowMs = System.currentTimeMillis()
        var newMarkerCount = 0

        for (cluster in clusters) {
            val coverItem = cluster.items.firstOrNull()?.item
            val coverId = if (coverItem != null && (!coverItem.isEncrypted || vaultUnlocked)) coverItem.id else null
            imageIdByCluster[cluster.id] = ensurePinImage(coverId, cluster.count)
            val popKey = coverItem?.id ?: cluster.id
            if (poppedPinKeys.add(popKey)) {
                val delayMs = (newMarkerCount++ * 28L).coerceAtMost(320L)
                animatingPins[cluster.id] = PinPopTiming(startMs = nowMs + delayMs)
            }
            if (coverItem != null && coverId != null && thumbBitmapCache[coverId] == null) {
                pendingThumbLoads += cluster
            }
        }

        val overshoot = OvershootInterpolator(1.6f)

        fun pushGeoJson(frameTimeMs: Long): Boolean {
            var anyStillAnimating = false
            val features = ArrayList<Feature>(clusters.size)
            for (cluster in clusters) {
                val imgId = imageIdByCluster[cluster.id] ?: continue
                val timing = animatingPins[cluster.id]
                val scale: Double
                val opacity: Double
                if (timing == null) {
                    scale = 1.0
                    opacity = 1.0
                } else {
                    val elapsed = frameTimeMs - timing.startMs
                    if (elapsed <= 0L) {
                        scale = 0.01
                        opacity = 0.0
                        anyStillAnimating = true
                    } else if (elapsed < timing.durationMs) {
                        val t = (elapsed.toFloat() / timing.durationMs.toFloat()).coerceIn(0f, 1f)
                        scale = overshoot.getInterpolation(t).toDouble().coerceAtLeast(0.01)
                        opacity = (t * 2.5f).coerceAtMost(1f).toDouble()
                        anyStillAnimating = true
                    } else {
                        scale = 1.0
                        opacity = 1.0
                    }
                }
                val feature = Feature.fromGeometry(Point.fromLngLat(cluster.longitude, cluster.latitude)).apply {
                    addStringProperty(PROP_CLUSTER_ID, cluster.id)
                    addStringProperty(PROP_IMAGE_ID, imgId)
                    addNumberProperty(PROP_SCALE, scale)
                    addNumberProperty(PROP_OPACITY, opacity)
                }
                features += feature
            }
            if (style.isFullyLoaded) {
                source.setGeoJson(FeatureCollection.fromFeatures(features))
            }
            return anyStillAnimating
        }

        // Load missing cluster cover thumbnails in parallel and upgrade pins in-place
        if (pendingThumbLoads.isNotEmpty()) {
            val sem = Semaphore(4)
            pendingThumbLoads.forEach { cluster ->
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
                    if (bmp != null && !bmp.isRecycled && style.isFullyLoaded) {
                        thumbBitmapCache[coverItem.id] = bmp
                        imageIdByCluster[cluster.id] = ensurePinImage(coverItem.id, cluster.count)
                        pushGeoJson(System.currentTimeMillis())
                    }
                }
            }
        }

        // Initial push + 60fps pop-in animation loop for newly appeared pins
        var running = pushGeoJson(nowMs)
        while (running) {
            withFrameMillis {
                running = pushGeoJson(System.currentTimeMillis())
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
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 10.dp + LocalTopBarClearance.current,
                    bottom = 10.dp,
                )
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

        // Right-side map theme (Light/Dark) & zoom controls (single OpenFreeMap vector map)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 16.dp + LocalBottomBarClearance.current),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface.copy(alpha = 0.92f))
                    .border(1.dp, c.border, RoundedCornerShape(12.dp)),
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
                        val map = mapLibreMap ?: return@IconButton
                        val nextZ = (map.cameraPosition.zoom + 1.0).coerceAtMost(PLACES_MAX_ZOOM)
                        map.animateCamera(CameraUpdateFactory.zoomTo(nextZ), 260)
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Zoom in", tint = c.ink, modifier = Modifier.size(19.dp))
                }
                Box(modifier = Modifier.size(width = 24.dp, height = 1.dp).background(c.border))
                IconButton(
                    onClick = {
                        val map = mapLibreMap ?: return@IconButton
                        val nextZ = (map.cameraPosition.zoom - 1.0).coerceAtLeast(PLACES_MIN_ZOOM)
                        map.animateCamera(CameraUpdateFactory.zoomTo(nextZ), 260)
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Zoom out", tint = c.ink, modifier = Modifier.size(19.dp))
                }
                if (geotaggedPoints.isNotEmpty()) {
                    Box(modifier = Modifier.size(width = 24.dp, height = 1.dp).background(c.border))
                    IconButton(
                        onClick = { framePins(initial = false, animate = true) },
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

        // Subtle OpenFreeMap / OpenStreetMap attribution pill
        Text(
            text = "© OpenFreeMap · © OpenStreetMap",
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp + LocalBottomBarClearance.current)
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
        val placeDetail = remember(cluster) {
            if (PlaceClusterer.isColocated(cluster)) "poi" else "area"
        }
        val (anchorLat, anchorLng) = remember(cluster) {
            PlaceClusterer.representativeCoordinate(cluster)
        }
        var resolvedPlaceInfo by remember(cluster.id) {
            val cached = placeNameResolver.getCachedDetails(anchorLat, anchorLng, placeDetail)
            val fallback = cluster.items.firstNotNullOfOrNull { it.item.placeName }
            mutableStateOf(
                cached ?: fallback?.let { ResolvedPlaceInfo(label = it, establishment = null, addressLine = it) },
            )
        }
        LaunchedEffect(cluster.id, placeDetail) {
            if (placeNameResolver.getCachedDetails(anchorLat, anchorLng, placeDetail) == null) {
                val fresh = placeNameResolver.resolveDetails(anchorLat, anchorLng, placeDetail)
                if (fresh != null) {
                    resolvedPlaceInfo = fresh
                }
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
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val titleText = resolvedPlaceInfo?.establishment
                            ?: resolvedPlaceInfo?.addressLine
                            ?: resolvedPlaceInfo?.label
                            ?: "${cluster.count} ${if (cluster.count == 1) "Memory" else "Memories"} Here"
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            color = c.ink,
                        )
                        val genericLocation = if (resolvedPlaceInfo?.establishment != null) {
                            resolvedPlaceInfo?.addressLine
                        } else {
                            null
                        }
                        if (!genericLocation.isNullOrBlank()) {
                            Text(
                                text = genericLocation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted,
                            )
                        }
                        Text(
                            text = "${cluster.count} ${if (cluster.count == 1) "item" else "items"} · " +
                                String.format(Locale.US, "%.4f°, %.4f°", cluster.latitude, cluster.longitude),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                    val currentZ = mapLibreMap?.cameraPosition?.zoom ?: mapZoom
                    if (cluster.count > 1 && currentZ < PLACES_MAX_ZOOM - 1.0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accentSoft)
                                .clickable {
                                    selectedCluster = null
                                    val nextZ = (currentZ + 2.5).coerceAtMost(PLACES_MAX_ZOOM)
                                    mapLibreMap?.animateCamera(
                                        CameraUpdateFactory.newLatLngZoom(
                                            LatLng(cluster.latitude, cluster.longitude),
                                            nextZ,
                                        ),
                                        450,
                                    )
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
private fun createPhotoClusterPinBitmap(
    context: Context,
    thumb: Bitmap,
    count: Int,
    accentArgb: Int,
): Bitmap {
    val safeThumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && thumb.config == Bitmap.Config.HARDWARE) {
        thumb.copy(Bitmap.Config.ARGB_8888, false) ?: return createClusterPinBitmap(context, count, accentArgb)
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

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888).apply {
        density = context.resources.displayMetrics.densityDpi
    }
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

    return bmp
}

private fun createClusterPinBitmap(
    context: Context,
    count: Int,
    accentArgb: Int,
): Bitmap {
    val density = context.resources.displayMetrics.density
    val sizeDp = when {
        count >= 50 -> 44f
        count >= 10 -> 40f
        count > 1 -> 36f
        else -> 28f
    }
    val px = (sizeDp * density).toInt().coerceAtLeast(36)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).apply {
        this.density = context.resources.displayMetrics.densityDpi
    }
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
    return bmp
}
