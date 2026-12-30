package com.piks.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Portrait
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import com.piks.android.data.prefs.GridDensity
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Window
import com.piks.android.data.upload.LocalCleanupProgress
import com.piks.android.data.upload.LocalCleanupScanResult
import com.piks.android.data.upload.LocalCleanupSummary
import com.piks.android.data.upload.ReclaimableLocalItem
import com.piks.android.ui.components.effectiveGridColumns
import com.piks.android.ui.components.piksBubbleReveal
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.piks.android.crypto.VaultManager
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.MediaItem
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.media.DuplicateGroupUi
import com.piks.android.media.FaceClusteringEngine
import com.piks.android.media.PersonCluster
import com.piks.android.media.PiksImageRequest
import com.piks.android.media.PlaceClusterer
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
import com.piks.android.ui.components.PiksAdaptiveGridCells
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

private enum class LibrarySubView {
    HOME,
    DEVICE_FOLDERS,
    PEOPLE,
    DUPLICATES,
    LARGE_FILES,
}

private const val LIB_OPENFREEMAP_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val LIB_OPENFREEMAP_DARK = "https://tiles.openfreemap.org/styles/fiord"

private object OpenFreeMapSnapshotCache {
    private val map = LinkedHashMap<String, Bitmap>()
    fun get(key: String): Bitmap? = synchronized(this) { map[key] }
    fun put(key: String, bmp: Bitmap) = synchronized(this) {
        if (map.size > 6) {
            val oldest = map.keys.firstOrNull()
            if (oldest != null) map.remove(oldest)
        }
        map[key] = bmp
    }
}

private data class PlacesSnapshotInfo(
    val lat: Double,
    val lng: Double,
    val count: Int,
)

private fun computePlacesSnapshot(
    items: List<MediaItem>,
    vaultUnlocked: Boolean,
    vaultManager: VaultManager,
): PlacesSnapshotInfo? {
    val pts = ArrayList<Pair<Double, Double>>()
    for (item in items) {
        val exif = if (item.isEncrypted) {
            if (vaultUnlocked) vaultManager.getCachedMetadata(item.id)?.exif else null
        } else {
            item.exif
        }
        val lat = exif?.latitude
        val lng = exif?.longitude
        if (PlaceClusterer.isValidCoordinate(lat, lng)) {
            pts += lat!! to lng!!
        }
    }
    if (pts.isEmpty()) return null
    val buckets = HashMap<String, MutableList<Pair<Double, Double>>>()
    for (p in pts) {
        val key = "${(p.first * 10).roundToInt()},${(p.second * 10).roundToInt()}"
        buckets.getOrPut(key) { ArrayList() } += p
    }
    val best = buckets.values.maxByOrNull { it.size } ?: pts
    val avgLat = best.sumOf { it.first } / best.size
    val avgLng = best.sumOf { it.second } / best.size
    return PlacesSnapshotInfo(lat = avgLat, lng = avgLng, count = pts.size)
}

@Composable
fun LibraryScreen(
    allKnownItems: List<MediaItem>,
    placesItems: List<MediaItem>,
    trashCount: Int,
    albumGridColumns: Int = 2,
    gridDensity: GridDensity = GridDensity.COMFORTABLE,
    roundedGridCorners: Boolean,
    vaultStatus: VaultStatus,
    metaVersion: Long,
    vaultManager: VaultManager,
    faceClustering: FaceClusteringEngine,
    imageLoader: ImageLoader,
    deviceFolders: List<DeviceMediaFolder>,
    deviceFolderItemIds: Map<String, Set<Long>>,
    savedBackupFolders: List<BackupFolderEntity>,
    backedUpIds: Set<Long>,
    localCleanupScan: LocalCleanupScanResult = LocalCleanupScanResult(),
    scanningLocalCleanup: Boolean = false,
    localCleanupProgress: LocalCleanupProgress? = null,
    localCleanupSummary: LocalCleanupSummary? = null,
    onAlbumGridColumnsChange: (Int) -> Unit = {},
    onGridDensityChange: (GridDensity) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRefreshDeviceFolders: () -> Unit,
    onOpenDeviceFolder: (DeviceMediaFolder) -> Unit,
    onToggleDeviceFolderAutoSync: (DeviceMediaFolder, Boolean) -> Unit,
    onSyncDeviceFolderNow: (DeviceMediaFolder) -> Unit,
    onScanLocalCleanup: (clearSummary: Boolean) -> Unit = {},
    onClearLocalCleanupSummary: () -> Unit = {},
    onStartSystemLocalCleanup: (Int) -> Unit = {},
    onSystemLocalCleanupResult: (List<ReclaimableLocalItem>, Boolean) -> Unit = { _, _ -> },
    onDeleteLegacyLocalCleanup: () -> Unit = {},
    onSuppressNextAppLock: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onOpenRecent: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenPlaces: () -> Unit,
    onLoadLargestFiles: suspend () -> List<MediaItem>,
    onTrashMediaIds: suspend (List<String>) -> Boolean,
    onOpenLightbox: (List<MediaItem>, Int) -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current
    val peopleState by faceClustering.state.collectAsState()
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

    var subView by remember { mutableStateOf(LibrarySubView.HOME) }
    var selectedPerson by remember { mutableStateOf<PersonCluster?>(null) }
    var showFreeUpSpaceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onScanLocalCleanup(false)
    }

    // Trigger incremental on-device face clustering when entering Library with unlocked library items
    LaunchedEffect(allKnownItems.size, vaultUnlocked) {
        if (allKnownItems.isNotEmpty()) {
            faceClustering.scanLibrary(allKnownItems, forceRescan = false)
        }
    }

    val placesSnapshot = remember(placesItems, vaultUnlocked, metaVersion) {
        computePlacesSnapshot(placesItems, vaultUnlocked, vaultManager)
    }

    // Native OpenFreeMap vector snapshot via MapLibre MapSnapshotter (zero API key, matches PlacesScreen 1:1)
    val appContext = LocalContext.current.applicationContext
    val snapKey = remember(placesSnapshot, c.isDark) {
        placesSnapshot?.let { String.format("%.3f_%.3f_%b", it.lat, it.lng, c.isDark) }
    }
    var mapSnapshotBitmap by remember(snapKey) {
        mutableStateOf(snapKey?.let { OpenFreeMapSnapshotCache.get(it) })
    }
    var mapSnapshotFallback by remember(snapKey) { mutableStateOf(false) }
    DisposableEffect(snapKey) {
        var activeSnapshotter: MapSnapshotter? = null
        if (placesSnapshot != null && snapKey != null && mapSnapshotBitmap == null) {
            runCatching {
                MapLibre.getInstance(appContext)
                val styleUrl = if (c.isDark) LIB_OPENFREEMAP_DARK else LIB_OPENFREEMAP_LIGHT
                val opts = MapSnapshotter.Options(360, 360)
                    .withStyleBuilder(Style.Builder().fromUri(styleUrl))
                    .withCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(placesSnapshot.lat, placesSnapshot.lng))
                            .zoom(11.0)
                            .build(),
                    )
                    .withLogo(false)
                    .withPixelRatio(2f)
                val snapshotter = MapSnapshotter(appContext, opts)
                activeSnapshotter = snapshotter
                snapshotter.start(
                    { snapshot ->
                        val bmp = snapshot.bitmap
                        OpenFreeMapSnapshotCache.put(snapKey, bmp)
                        mapSnapshotBitmap = bmp
                    },
                    { _ -> mapSnapshotFallback = true },
                )
            }.onFailure { mapSnapshotFallback = true }
        }
        onDispose {
            runCatching { activeSnapshotter?.cancel() }
        }
    }

    BackHandler(enabled = subView != LibrarySubView.HOME || selectedPerson != null) {
        if (selectedPerson != null) {
            selectedPerson = null
        } else {
            subView = LibrarySubView.HOME
        }
    }

    when (subView) {
        LibrarySubView.DEVICE_FOLDERS -> {
            LibraryDeviceFoldersSubView(
                deviceFolders = deviceFolders,
                deviceFolderItemIds = deviceFolderItemIds,
                savedBackupFolders = savedBackupFolders,
                backedUpIds = backedUpIds,
                albumGridColumns = albumGridColumns,
                roundedGridCorners = roundedGridCorners,
                imageLoader = imageLoader,
                onAlbumGridColumnsChange = onAlbumGridColumnsChange,
                onRefreshDeviceFolders = onRefreshDeviceFolders,
                onOpenDeviceFolder = onOpenDeviceFolder,
                onToggleAutoSync = onToggleDeviceFolderAutoSync,
                onSyncNow = onSyncDeviceFolderNow,
                onBack = { subView = LibrarySubView.HOME },
            )
            return
        }

        LibrarySubView.PEOPLE -> {
            LibraryPeopleSubView(
                peopleState = peopleState,
                selectedPerson = selectedPerson,
                allKnownItems = allKnownItems,
                gridDensity = gridDensity,
                roundedGridCorners = roundedGridCorners,
                vaultUnlocked = vaultUnlocked,
                imageLoader = imageLoader,
                onGridDensityChange = onGridDensityChange,
                onSelectPerson = { selectedPerson = it },
                onRenamePerson = { id, name ->
                    val beforeCount = peopleState.people.size
                    val merged = faceClustering.renamePerson(id, name, knownLibraryItems = allKnownItems)
                    if (merged != null && name.isNotBlank() && faceClustering.state.value.people.size < beforeCount) {
                        onShowToast("Merged into ${merged.name} (${merged.photoCount} items)")
                    }
                    merged
                },
                onReassignMedia = { fromPersonId, item, targetPersonId, newPersonName ->
                    val updated = faceClustering.reassignMediaFromPerson(
                        fromPersonId = fromPersonId,
                        item = item,
                        targetPersonId = targetPersonId,
                        newPersonName = newPersonName,
                    )
                    when {
                        !newPersonName.isNullOrBlank() -> onShowToast("Assigned to ${newPersonName.trim()}")
                        !targetPersonId.isNullOrBlank() -> {
                            val targetName = faceClustering.state.value.people.firstOrNull { it.id == targetPersonId }?.name.orEmpty()
                            onShowToast(if (targetName.isNotBlank()) "Moved to $targetName" else "Moved person")
                        }
                        else -> onShowToast("Removed from this person")
                    }
                    updated
                },
                onSetPersonCover = { personId, item ->
                    val updated = faceClustering.setPersonCoverFromMedia(personId, item)
                    if (updated != null) {
                        onShowToast("Updated cover photo")
                    }
                    updated
                },
                onOpenGroupingSettings = onOpenSettings,
                onDismissSuggestion = { unnamedId, namedId ->
                    faceClustering.dismissSuggestion(unnamedId, namedId)
                },
                onRescan = { faceClustering.scanLibrary(allKnownItems, forceRescan = true, preserveNamed = true) },
                onOpenLightbox = onOpenLightbox,
                onBack = {
                    if (selectedPerson != null) selectedPerson = null else subView = LibrarySubView.HOME
                },
            )
            return
        }

        LibrarySubView.DUPLICATES -> {
            LibraryDuplicatesSubView(
                allKnownItems = allKnownItems,
                faceClustering = faceClustering,
                imageLoader = imageLoader,
                onTrashIds = onTrashMediaIds,
                onOpenLightbox = onOpenLightbox,
                onBack = { subView = LibrarySubView.HOME },
            )
            return
        }

        LibrarySubView.LARGE_FILES -> {
            LibraryLargeFilesSubView(
                vaultUnlocked = vaultUnlocked,
                vaultManager = vaultManager,
                imageLoader = imageLoader,
                onLoadLargestFiles = onLoadLargestFiles,
                onTrashIds = onTrashMediaIds,
                onOpenLightbox = onOpenLightbox,
                onBack = { subView = LibrarySubView.HOME },
            )
            return
        }

        LibrarySubView.HOME -> Unit
    }

    val cardRadius = if (roundedGridCorners) 16.dp else 6.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .verticalScroll(rememberScrollState())
            .padding(
                start = 14.dp,
                end = 14.dp,
                top = 12.dp + topClearance,
                bottom = 24.dp + bottomClearance,
            ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 2x2 Library Quick Button Pills
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryPillButton(
                    label = "Recently Uploaded",
                    icon = Icons.Outlined.Schedule,
                    tint = c.accent,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenRecent,
                )
                LibraryPillButton(
                    label = "Favorites",
                    icon = Icons.Outlined.FavoriteBorder,
                    tint = Color(0xFFF43F5E),
                    modifier = Modifier.weight(1f),
                    onClick = onOpenFavorites,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryPillButton(
                    label = "Device Folders",
                    icon = Icons.Outlined.PhoneAndroid,
                    tint = Color(0xFF0EA5E9),
                    modifier = Modifier.weight(1f),
                    onClick = { subView = LibrarySubView.DEVICE_FOLDERS },
                )
                LibraryPillButton(
                    label = "Trash",
                    icon = Icons.Outlined.DeleteOutline,
                    tint = c.danger,
                    badge = if (trashCount > 0) trashCount.toString() else null,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTrash,
                )
            }
        }

        // People (AI Face Folder) & Places (Map Snapshot) Cards
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "PEOPLE & PLACES",
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // People folder card showing 2x2 (4 faces) or 3x3 (5-9 faces) mosaic with bubble-reveal animation
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .piksBubbleReveal(
                            itemKey = "lib_card_people",
                            revealKey = "lib_home_${peopleState.people.size}",
                            staggerIndex = 0,
                        )
                        .clip(RoundedCornerShape(cardRadius))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(cardRadius))
                        .clickable { subView = LibrarySubView.PEOPLE },
                ) {
                    val uniqueFaces = remember(peopleState.people) {
                        val named = peopleState.people.filter { it.name.isNotBlank() }
                        val unnamed = peopleState.people.filter { it.name.isBlank() }
                        (named + unnamed).take(9)
                    }
                    val gridDim = if (uniqueFaces.size >= 5) 3 else 2
                    val slots = gridDim * gridDim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(c.surfaceSubtle)
                            .padding(6.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (r in 0 until gridDim) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    for (col in 0 until gridDim) {
                                        val idx = r * gridDim + col
                                        val person = uniqueFaces.getOrNull(idx)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(if (gridDim == 3) 6.dp else 10.dp))
                                                .background(c.surface),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (person != null) {
                                                AsyncImage(
                                                    model = File(person.cropPath),
                                                    imageLoader = imageLoader,
                                                    contentDescription = person.name.ifBlank { "Person" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.Face,
                                                    contentDescription = null,
                                                    tint = c.subtle.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(if (gridDim == 3) 14.dp else 20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (peopleState.scanning) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.60f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "Scanning…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("People", style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.Bold)
                        Text(
                            text = when {
                                peopleState.people.isNotEmpty() -> "${peopleState.people.size} ${if (peopleState.people.size == 1) "person" else "people"}"
                                peopleState.scanning -> "Detecting faces…"
                                else -> "Tap to scan faces"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Places Map Snapshot Card powered by OpenFreeMap (zero API key) with bubble-reveal animation
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .piksBubbleReveal(
                            itemKey = "lib_card_places",
                            revealKey = "lib_home_${placesSnapshot?.count ?: 0}",
                            staggerIndex = 1,
                        )
                        .clip(RoundedCornerShape(cardRadius))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(cardRadius))
                        .clickable(onClick = onOpenPlaces),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        c.accent.copy(alpha = if (c.isDark) 0.22f else 0.14f),
                                        Color(0xFF10B981).copy(alpha = if (c.isDark) 0.18f else 0.12f),
                                    ),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val snapBmp = mapSnapshotBitmap
                        if (snapBmp != null) {
                            Image(
                                bitmap = snapBmp.asImageBitmap(),
                                contentDescription = "OpenFreeMap Places snapshot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (mapSnapshotFallback && placesSnapshot != null) {
                            val osmUrl = remember(placesSnapshot) {
                                val z = 11
                                val n = 1 shl z
                                val x = floor((placesSnapshot.lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
                                val latRad = placesSnapshot.lat * PI / 180.0
                                val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n)
                                    .toInt()
                                    .coerceIn(0, n - 1)
                                "https://tile.openstreetmap.org/$z/$x/$y.png"
                            }
                            AsyncImage(
                                model = osmUrl,
                                imageLoader = imageLoader,
                                contentDescription = "OpenStreetMap Places snapshot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        // Glowing map pin indicator at center
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                                .border(3.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Place,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        if (placesSnapshot != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "${placesSnapshot.count} pins",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Places", style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (placesSnapshot != null) "${placesSnapshot.count} geotagged" else "Open photo map",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Utilities Section (Duplicate Photo Detection + Large File Finder)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "UTILITIES",
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
                fontWeight = FontWeight.Bold,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subView = LibrarySubView.DUPLICATES }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Duplicate Photo Detection", style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.SemiBold)
                        Text("AI & exact match scan to clean up copies", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subView = LibrarySubView.LARGE_FILES }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.warningSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Storage, contentDescription = null, tint = c.warning, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Large File Finder", style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.SemiBold)
                        Text("Top 20 largest files in descending order", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onScanLocalCleanup(true)
                            showFreeUpSpaceSheet = true
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.successSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.CleaningServices, contentDescription = null, tint = c.success, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Free Up Device Space", style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = when {
                                scanningLocalCleanup -> "Scanning backed-up device media…"
                                localCleanupScan.items.isNotEmpty() ->
                                    "${localCleanupScan.items.size} backed-up items · ${FormatUtils.formatBytes(localCleanupScan.totalBytes)} reclaimable"
                                else -> "Remove local copies of safely backed-up media"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
            }
        }
    }

    if (showFreeUpSpaceSheet) {
        FreeUpDeviceSpaceSheet(
            localCleanupScan = localCleanupScan,
            scanningLocalCleanup = scanningLocalCleanup,
            localCleanupProgress = localCleanupProgress,
            localCleanupSummary = localCleanupSummary,
            onScanLocalCleanup = onScanLocalCleanup,
            onClearLocalCleanupSummary = onClearLocalCleanupSummary,
            onStartSystemLocalCleanup = onStartSystemLocalCleanup,
            onSystemLocalCleanupResult = onSystemLocalCleanupResult,
            onDeleteLegacyLocalCleanup = onDeleteLegacyLocalCleanup,
            onSuppressNextAppLock = onSuppressNextAppLock,
            onDismiss = { showFreeUpSpaceSheet = false },
        )
    }
}

@Composable
private fun LibraryPillButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    badge: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(27.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = c.ink,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LibrarySubHeader(
    title: String,
    subtitle: String? = null,
    backLabel: String = "Library",
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = PiksThemeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack)
                    .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = c.accent,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = backLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.accent,
                    fontWeight = FontWeight.Medium,
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 86.dp),
            )

            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing?.invoke()
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPeopleSubView(
    peopleState: com.piks.android.media.PeopleUiState,
    selectedPerson: PersonCluster?,
    allKnownItems: List<MediaItem>,
    gridDensity: GridDensity,
    roundedGridCorners: Boolean,
    vaultUnlocked: Boolean,
    imageLoader: ImageLoader,
    onGridDensityChange: (GridDensity) -> Unit,
    onSelectPerson: (PersonCluster?) -> Unit,
    onRenamePerson: (String, String) -> PersonCluster?,
    onReassignMedia: suspend (fromPersonId: String, item: MediaItem, targetPersonId: String?, newPersonName: String?) -> PersonCluster?,
    onSetPersonCover: suspend (String, MediaItem) -> PersonCluster?,
    onDismissSuggestion: (unnamedId: String, rejectedNamedId: String) -> Unit = { _, _ -> },
    onOpenGroupingSettings: () -> Unit,
    onRescan: () -> Unit,
    onOpenLightbox: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current
    var renaming by remember { mutableStateOf<PersonCluster?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pickingCoverFor by remember { mutableStateOf<PersonCluster?>(null) }
    var fixingItem by remember { mutableStateOf<Pair<PersonCluster, MediaItem>?>(null) }
    var fixNewName by remember { mutableStateOf("") }
    var fixMode by remember(selectedPerson?.id) { mutableStateOf(false) }
    var peopleGridCols by remember { mutableStateOf(3) }
    val densityCycleOrder = remember {
        listOf(
            GridDensity.DENSE,
            GridDensity.CONDENSED,
            GridDensity.COMPACT,
            GridDensity.COMFORTABLE,
            GridDensity.LARGE,
        )
    }
    val latestDensity by rememberUpdatedState(gridDensity)
    val latestOnDensityChange by rememberUpdatedState(onGridDensityChange)

    AnimatedContent(
        targetState = selectedPerson,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } +
                    scaleIn(initialScale = 0.94f, animationSpec = tween(240)) +
                    fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(150)))
            } else {
                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 4 } +
                    fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(150)))
            }
        },
        label = "peopleDetailTransition",
    ) { activePerson ->
        if (activePerson != null) {
            val personPhotos = remember(activePerson, allKnownItems) {
                val idSet = activePerson.mediaIds.toSet()
                allKnownItems.filter { it.id in idSet }
            }
            val personGridState = rememberLazyGridState()
            val cols = effectiveGridColumns(gridDensity.columns)
            val tileRadius = if (roundedGridCorners) 8.dp else 0.dp
            val revealKey = remember(activePerson.id, gridDensity) { "person_${activePerson.id}_${gridDensity.name}" }

            LazyVerticalGrid(
                state = personGridState,
                columns = GridCells.Fixed(cols),
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.canvas)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var zoomAccum = 1f
                            do {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                if (changes.size >= 2 && changes.count { it.pressed } >= 2) {
                                    val delta = event.calculateZoom()
                                    if (delta.isFinite() && delta > 0f) {
                                        zoomAccum *= delta
                                        val idx = densityCycleOrder.indexOf(latestDensity).coerceAtLeast(0)
                                        if (zoomAccum > 1.24f && idx < densityCycleOrder.lastIndex) {
                                            latestOnDensityChange(densityCycleOrder[idx + 1])
                                            zoomAccum = 1f
                                        } else if (zoomAccum < 0.78f && idx > 0) {
                                            latestOnDensityChange(densityCycleOrder[idx - 1])
                                            zoomAccum = 1f
                                        }
                                    }
                                    for (i in changes.indices) {
                                        if (changes[i].positionChanged()) changes[i].consume()
                                    }
                                }
                            } while (changes.any { it.pressed })
                        }
                    },
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 8.dp + topClearance,
                    bottom = 24.dp + bottomClearance,
                ),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "person-hdr") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibrarySubHeader(
                            title = activePerson.name.ifBlank { "Unnamed Person" },
                            subtitle = "${personPhotos.size} ${if (personPhotos.size == 1) "item" else "items"} · Long-press to fix",
                            backLabel = "People",
                            onBack = onBack,
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = {
                                            val idx = densityCycleOrder.indexOf(gridDensity).coerceAtLeast(0)
                                            onGridDensityChange(densityCycleOrder[(idx + 1) % densityCycleOrder.size])
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.GridView, contentDescription = "Change grid size", tint = c.muted, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = { pickingCoverFor = activePerson },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.Portrait, contentDescription = "Choose cover photo", tint = c.accent, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            renaming = activePerson
                                            renameText = activePerson.name
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = c.accent, modifier = Modifier.size(19.dp))
                                    }
                                }
                            },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (fixMode) c.accent else c.surface)
                                    .border(1.dp, if (fixMode) c.accent else c.border, CircleShape)
                                    .clickable { fixMode = !fixMode }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (fixMode) "Done Fixing" else "Fix Wrong Face",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (fixMode) Color.White else c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (fixMode) {
                                Text(
                                    text = "Tap any item to move or remove it",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent,
                                )
                            }
                        }

                        // "Probably <Name>? · XX%" suggestion banner inside an unnamed person's detail view
                        val activeSuggestion = if (activePerson.name.isBlank()) {
                            peopleState.suggestionsByUnnamedId[activePerson.id]
                        } else {
                            null
                        }
                        if (activeSuggestion != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = File(activeSuggestion.cropPath),
                                    imageLoader = imageLoader,
                                    contentDescription = activeSuggestion.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, c.accent, CircleShape),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Probably ${activeSuggestion.name}?",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.ink,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${activeSuggestion.similarityPct}% similarity",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.accentInk,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.accent)
                                        .clickable {
                                            val merged = onRenamePerson(activePerson.id, activeSuggestion.name)
                                            if (merged != null) onSelectPerson(merged)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("Accept", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.surface)
                                        .border(1.dp, c.border, CircleShape)
                                        .clickable {
                                            onDismissSuggestion(activePerson.id, activeSuggestion.targetPersonId)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text("No", style = MaterialTheme.typography.labelSmall, color = c.muted, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                itemsIndexed(personPhotos, key = { _, m -> "pp_${m.id}" }) { idx, item ->
                    Box(
                        modifier = Modifier
                            .piksBubbleReveal(
                                itemKey = "pp_${item.id}",
                                revealKey = revealKey,
                                staggerIndex = if (idx < 18) idx else 0,
                                isScrolling = { personGridState.isScrollInProgress },
                            )
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(tileRadius))
                            .background(c.surfaceSubtle)
                            .combinedClickable(
                                onClick = {
                                    if (fixMode) {
                                        fixNewName = ""
                                        fixingItem = activePerson to item
                                    } else {
                                        onOpenLightbox(personPhotos, idx)
                                    }
                                },
                                onLongClick = {
                                    fixNewName = ""
                                    fixingItem = activePerson to item
                                },
                            ),
                    ) {
                        AsyncImage(
                            model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
                            imageLoader = imageLoader,
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (fixMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("Fix", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (item.isVideo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = FormatUtils.formatDuration(item.durationSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val facesGridState = rememberLazyGridState()
            val namedPeople = remember(peopleState.people) {
                peopleState.people.filter { it.name.isNotBlank() }
            }
            val unnamedPeople = remember(peopleState.people) {
                peopleState.people.filter { it.name.isBlank() }
            }
            val facesRevealKey = remember(peopleGridCols, peopleState.people.size) { "people_faces_${peopleGridCols}_${peopleState.people.size}" }
            LazyVerticalGrid(
                state = facesGridState,
                columns = GridCells.Fixed(peopleGridCols),
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.canvas),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp + topClearance,
                    bottom = 24.dp + bottomClearance,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "people-hdr") {
                    LibrarySubHeader(
                        title = "People",
                        subtitle = if (peopleState.scanning) {
                            "Scanning faces on device (${peopleState.scannedCount}/${peopleState.totalToScan})…"
                        } else {
                            "${namedPeople.size} named · ${unnamedPeople.size} unnamed"
                        },
                        onBack = onBack,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = {
                                        peopleGridCols = when (peopleGridCols) {
                                            3 -> 4
                                            4 -> 2
                                            else -> 3
                                        }
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Outlined.GridView, contentDescription = "Resize faces grid", tint = c.muted, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = onOpenGroupingSettings, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Tune, contentDescription = "Face grouping settings", tint = c.muted, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = onRescan, enabled = !peopleState.scanning, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Rescan", tint = c.accent, modifier = Modifier.size(19.dp))
                                }
                            }
                        },
                    )
                }
                if (peopleState.people.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "people-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (peopleState.scanning) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = c.accent)
                                Text("Detecting real human faces privately on device…", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                            } else {
                                Icon(Icons.Outlined.Face, contentDescription = null, tint = c.subtle, modifier = Modifier.size(40.dp))
                                Text("No faces detected yet", style = MaterialTheme.typography.titleMedium, color = c.ink)
                                Text(
                                    "Face detection runs 100% locally on your device. Tap Rescan to scan your loaded photos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                    textAlign = TextAlign.Center,
                                )
                                PiksPrimaryButton(text = "Scan Photos", onClick = onRescan)
                            }
                        }
                    }
                } else {
                    if (namedPeople.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "people-named-hdr") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "PEOPLE · ${namedPeople.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                )
                            }
                        }
                        itemsIndexed(namedPeople, key = { _, p -> "named_${p.id}" }) { idx, person ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .piksBubbleReveal(
                                        itemKey = "named_${person.id}",
                                        revealKey = facesRevealKey,
                                        staggerIndex = if (idx < 15) idx else 0,
                                        isScrolling = { facesGridState.isScrollInProgress },
                                    )
                                    .fillMaxWidth()
                                    .clickable { onSelectPerson(person) },
                            ) {
                                AsyncImage(
                                    model = File(person.cropPath),
                                    imageLoader = imageLoader,
                                    contentDescription = person.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .border(1.5.dp, c.accent.copy(alpha = 0.55f), CircleShape),
                                )
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${person.photoCount} ${if (person.photoCount == 1) "photo" else "photos"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                )
                            }
                        }
                    }

                    if (unnamedPeople.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "people-unnamed-hdr") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (namedPeople.isNotEmpty()) 12.dp else 4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (namedPeople.isNotEmpty()) {
                                    HorizontalDivider(color = c.border, modifier = Modifier.padding(bottom = 10.dp))
                                }
                                Text(
                                    text = "UNNAMED · ${unnamedPeople.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    text = "Tap a person to name them and help improve future grouping.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                )
                            }
                        }
                        itemsIndexed(unnamedPeople, key = { _, p -> "unnamed_${p.id}" }) { idx, person ->
                            val suggestion = peopleState.suggestionsByUnnamedId[person.id]
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .piksBubbleReveal(
                                        itemKey = "unnamed_${person.id}",
                                        revealKey = facesRevealKey,
                                        staggerIndex = if (idx < 15) idx else 0,
                                        isScrolling = { facesGridState.isScrollInProgress },
                                    )
                                    .fillMaxWidth()
                                    .clickable { onSelectPerson(person) },
                            ) {
                                AsyncImage(
                                    model = File(person.cropPath),
                                    imageLoader = imageLoader,
                                    contentDescription = suggestion?.let { "Probably ${it.name}" } ?: "Unnamed person",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .border(
                                            1.5.dp,
                                            if (suggestion != null) c.accent.copy(alpha = 0.65f) else c.borderStrong,
                                            CircleShape,
                                        ),
                                )
                                if (suggestion != null) {
                                    Text(
                                        text = "Probably ${suggestion.name}?",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.accent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = "${suggestion.similarityPct}% · ${person.photoCount} ${if (person.photoCount == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                        maxLines = 1,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .border(1.dp, c.accent.copy(alpha = 0.35f), CircleShape)
                                            .clickable {
                                                onRenamePerson(person.id, suggestion.name)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = "Accept",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.accentInk,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Add name",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.muted,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${person.photoCount} ${if (person.photoCount == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.subtle,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Fix Wrongly Detected Photo/Video Assignment Dialog
    fixingItem?.let { (sourcePerson, item) ->
        val otherNamed = remember(peopleState.people, sourcePerson.id) {
            peopleState.people.filter { it.id != sourcePerson.id && it.name.isNotBlank() }
        }
        AlertDialog(
            onDismissRequest = { fixingItem = null },
            containerColor = c.surface,
            title = { Text("Fix Person Assignment", style = MaterialTheme.typography.titleLarge, color = c.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AsyncImage(
                            model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
                            imageLoader = imageLoader,
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, c.border, RoundedCornerShape(8.dp)),
                        )
                        Text(
                            text = "Move this item to the right person or remove it from ${sourcePerson.name.ifBlank { "this group" }}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    PiksTextField(
                        value = fixNewName,
                        onValueChange = { fixNewName = it },
                        label = "Assign to a new name",
                        placeholder = "Type person's name",
                    )
                    if (fixNewName.isNotBlank()) {
                        PiksPrimaryButton(
                            text = "Assign to \"${fixNewName.trim()}\"",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val chosenName = fixNewName.trim()
                                fixingItem = null
                                scope.launch {
                                    val updated = onReassignMedia(sourcePerson.id, item, null, chosenName)
                                    if (selectedPerson?.id == sourcePerson.id) onSelectPerson(updated)
                                }
                            },
                        )
                    }

                    if (otherNamed.isNotEmpty()) {
                        Text(
                            text = "OR MOVE TO EXISTING PERSON",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.subtle,
                            fontWeight = FontWeight.Bold,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            otherNamed.forEach { target ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.surfaceSubtle)
                                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                        .clickable {
                                            fixingItem = null
                                            scope.launch {
                                                val updated = onReassignMedia(sourcePerson.id, item, target.id, null)
                                                if (selectedPerson?.id == sourcePerson.id) onSelectPerson(updated)
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AsyncImage(
                                        model = File(target.cropPath),
                                        imageLoader = imageLoader,
                                        contentDescription = target.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, c.borderStrong, CircleShape),
                                    )
                                    Text(
                                        text = target.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.ink,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text("Move", style = MaterialTheme.typography.labelSmall, color = c.accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = c.border)
                    TextButton(
                        onClick = {
                            fixingItem = null
                            scope.launch {
                                val updated = onReassignMedia(sourcePerson.id, item, null, null)
                                if (selectedPerson?.id == sourcePerson.id) onSelectPerson(updated)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Not ${sourcePerson.name.ifBlank { "this person" }} (Remove)",
                            color = c.danger,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { fixingItem = null }) { Text("Cancel", color = c.muted) }
            },
        )
    }

    // Choose Custom Cover Photo Dialog for the selected person
    pickingCoverFor?.let { target ->
        val candidatePhotos = remember(target, allKnownItems) {
            val idSet = target.mediaIds.toSet()
            allKnownItems.filter { it.id in idSet }
        }
        AlertDialog(
            onDismissRequest = { pickingCoverFor = null },
            containerColor = c.surface,
            title = { Text("Choose Cover Photo", style = MaterialTheme.typography.titleLarge, color = c.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pick which photo represents ${target.name.ifBlank { "this person" }} in People and Search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(candidatePhotos, key = { _, m -> "cov_${m.id}" }) { _, item ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .clickable {
                                        pickingCoverFor = null
                                        scope.launch {
                                            val updated = onSetPersonCover(target.id, item)
                                            if (updated != null && selectedPerson?.id == target.id) {
                                                onSelectPerson(updated)
                                            }
                                        }
                                    },
                            ) {
                                AsyncImage(
                                    model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
                                    imageLoader = imageLoader,
                                    contentDescription = item.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickingCoverFor = null }) { Text("Cancel", color = c.muted) }
            },
        )
    }

    renaming?.let { target ->
        val trimmedInput = renameText.trim()
        val existingNamed = remember(peopleState.people, target.id, trimmedInput) {
            peopleState.people
                .filter { it.id != target.id && it.name.isNotBlank() }
                .filter { trimmedInput.isEmpty() || it.name.contains(trimmedInput, ignoreCase = true) }
        }
        val willMerge = existingNamed.any { it.name.equals(trimmedInput, ignoreCase = true) }

        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = c.surface,
            title = { Text("Name Person", style = MaterialTheme.typography.titleLarge, color = c.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PiksTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = "Name",
                        placeholder = "Type a name or pick below to merge",
                    )
                    if (willMerge) {
                        Text(
                            text = "Same name as an existing person — saving will merge their photos together.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (existingNamed.isNotEmpty()) {
                        Text(
                            text = "EXISTING PEOPLE (TAP TO MERGE)",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.subtle,
                            fontWeight = FontWeight.Bold,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(10.dp)),
                        ) {
                            existingNamed.forEachIndexed { idx, suggestion ->
                                if (idx > 0) HorizontalDivider(color = c.border)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val merged = onRenamePerson(target.id, suggestion.name)
                                            if (merged != null && selectedPerson?.id == target.id) {
                                                onSelectPerson(merged)
                                            }
                                            renaming = null
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AsyncImage(
                                        model = File(suggestion.cropPath),
                                        imageLoader = imageLoader,
                                        contentDescription = suggestion.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, c.borderStrong, CircleShape),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = suggestion.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = c.ink,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${suggestion.photoCount} ${if (suggestion.photoCount == 1) "photo" else "photos"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text("Merge", style = MaterialTheme.typography.labelSmall, color = c.accentInk, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                PiksPrimaryButton(
                    text = if (willMerge) "Merge & Save" else "Save",
                    onClick = {
                        val updated = onRenamePerson(target.id, renameText)
                        if (updated != null && selectedPerson?.id == target.id) {
                            onSelectPerson(updated)
                        }
                        renaming = null
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("Cancel", color = c.muted) }
            },
        )
    }
}

@Composable
private fun LibraryDuplicatesSubView(
    allKnownItems: List<MediaItem>,
    faceClustering: FaceClusteringEngine,
    imageLoader: ImageLoader,
    onTrashIds: suspend (List<String>) -> Boolean,
    onOpenLightbox: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current

    var loading by remember { mutableStateOf(true) }
    var groups by remember { mutableStateOf<List<DuplicateGroupUi>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trashing by remember { mutableStateOf(false) }

    fun rescan() {
        scope.launch {
            loading = true
            val found = faceClustering.scanDuplicates(allKnownItems)
            groups = found
            selectedIds = found.flatMap { it.items.drop(1).map { m -> m.id } }.toSet()
            loading = false
        }
    }

    LaunchedEffect(Unit) { rescan() }

    val selectedBytes = remember(groups, selectedIds) {
        groups.flatMap { it.items }.filter { it.id in selectedIds }.sumOf { it.effectiveSizeBytes }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 8.dp + topClearance,
            bottom = 24.dp + bottomClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "dup-hdr") {
            LibrarySubHeader(
                title = "Duplicate Photos",
                subtitle = "ML similarity + exact hash scan",
                onBack = onBack,
                trailing = {
                    if (selectedIds.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.danger)
                                .clickable(enabled = !trashing) {
                                    scope.launch {
                                        trashing = true
                                        if (onTrashIds(selectedIds.toList())) {
                                            rescan()
                                        }
                                        trashing = false
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Trash ${selectedIds.size} (${FormatUtils.formatBytes(selectedBytes)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                },
            )
        }

        if (loading) {
            item(key = "dup-loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
                    Spacer(Modifier.width(10.dp))
                    Text("Scanning with ML for duplicate photos…", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
        } else if (groups.isEmpty()) {
            item(key = "dup-empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(34.dp))
                    Text("No duplicates found", style = MaterialTheme.typography.titleMedium, color = c.ink, fontWeight = FontWeight.Bold)
                    Text("Your library looks clean with no duplicate copies detected.", style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = TextAlign.Center)
                }
            }
        } else {
            itemsIndexed(groups, key = { _, g -> g.id }) { _, group ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${group.items.size} similar items", style = MaterialTheme.typography.labelLarge, color = c.ink)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = when (group.reason) {
                                    "exact" -> "Exact match"
                                    "ml" -> "${(group.similarity * 100).roundToInt()}% AI match"
                                    else -> "${(group.similarity * 100).roundToInt()}% visual match"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accentInk,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.items.take(3).forEachIndexed { idx, item ->
                            val isSel = item.id in selectedIds
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isSel) 2.dp else 1.dp,
                                            color = if (isSel) c.danger else c.border,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            selectedIds = if (isSel) selectedIds - item.id else selectedIds + item.id
                                        },
                                ) {
                                    AsyncImage(
                                        model = PiksImageRequest(item = item, fullSize = false),
                                        imageLoader = imageLoader,
                                        contentDescription = item.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (idx == 0) c.success else if (isSel) c.danger else Color.Black.copy(alpha = 0.6f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = if (idx == 0) "Best" else if (isSel) "Trash" else "Keep",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(if (isSel) c.danger else Color.Black.copy(alpha = 0.35f))
                                            .border(1.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isSel) {
                                            Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                                Text(
                                    text = FormatUtils.formatBytes(item.effectiveSizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                    maxLines = 1,
                                    modifier = Modifier.clickable { onOpenLightbox(group.items, idx) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryLargeFilesSubView(
    vaultUnlocked: Boolean,
    vaultManager: VaultManager,
    imageLoader: ImageLoader,
    onLoadLargestFiles: suspend () -> List<MediaItem>,
    onTrashIds: suspend (List<String>) -> Boolean,
    onOpenLightbox: (List<MediaItem>, Int) -> Unit,
    onBack: () -> Unit,
) {
    val c = PiksThemeColors.current
    val scope = rememberCoroutineScope()
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current

    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var trashingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        items = onLoadLargestFiles()
        loading = false
    }

    val totalBytes = remember(items) { items.sumOf { it.effectiveSizeBytes } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 8.dp + topClearance,
            bottom = 24.dp + bottomClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "large-hdr") {
            LibrarySubHeader(
                title = "Large File Finder",
                subtitle = if (loading) "Finding top 20 largest files…" else "Top ${items.size} largest · ${FormatUtils.formatBytes(totalBytes)}",
                onBack = onBack,
            )
        }
        if (loading) {
            item(key = "large-loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading largest files…", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
        } else if (items.isEmpty()) {
            item(key = "large-empty") {
                Text("No files found.", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(24.dp))
            }
        } else {
            itemsIndexed(items, key = { _, m -> "lg_${m.id}" }) { idx, item ->
                val displayName = remember(item.id, vaultUnlocked) {
                    if (item.isEncrypted && vaultUnlocked) {
                        vaultManager.getCachedMetadata(item.id)?.filename?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    } ?: item.filename?.takeIf { it.isNotBlank() } ?: (if (item.isVideo) "Video" else "Photo")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                        .clickable { onOpenLightbox(items, idx) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "#${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.subtle,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(26.dp),
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceSubtle),
                    ) {
                        AsyncImage(
                            model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
                            imageLoader = imageLoader,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (item.isVideo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = buildString {
                                append(if (item.isVideo) "Video" else "Photo")
                                if (item.width != null && item.height != null) append(" · ${item.width}×${item.height}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentSoft)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = FormatUtils.formatBytes(item.effectiveSizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accentInk,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                trashingId = item.id
                                if (onTrashIds(listOf(item.id))) {
                                    items = items.filterNot { it.id == item.id }
                                }
                                trashingId = null
                            }
                        },
                        enabled = trashingId == null,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Move to Trash", tint = c.subtle, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryDeviceFoldersSubView(
    deviceFolders: List<DeviceMediaFolder>,
    deviceFolderItemIds: Map<String, Set<Long>>,
    savedBackupFolders: List<BackupFolderEntity>,
    backedUpIds: Set<Long>,
    albumGridColumns: Int,
    roundedGridCorners: Boolean,
    imageLoader: ImageLoader,
    onAlbumGridColumnsChange: (Int) -> Unit,
    onRefreshDeviceFolders: () -> Unit,
    onOpenDeviceFolder: (DeviceMediaFolder) -> Unit,
    onToggleAutoSync: (DeviceMediaFolder, Boolean) -> Unit,
    onSyncNow: (DeviceMediaFolder) -> Unit,
    onBack: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current
    val gridState = rememberLazyGridState()
    val currentBase = albumGridColumns.coerceIn(1, 4)
    val effectiveCols = effectiveGridColumns(currentBase)
    val gridGap = if (currentBase >= 3) 8.dp else 10.dp
    val cardShape = if (roundedGridCorners) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)
    val revealKey = remember(currentBase) { "lib_dev_cols_$currentBase" }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    var hasMediaPermission by remember {
        mutableStateOf(
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        hasMediaPermission = grants.values.all { it }
        if (hasMediaPermission) onRefreshDeviceFolders()
    }
    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission && deviceFolders.isEmpty()) onRefreshDeviceFolders()
    }
    val enabledBucketIds = remember(savedBackupFolders) {
        savedBackupFolders.filter { it.enabled }.map { it.bucketId }.toSet()
    }
    // Sort strictly in requested order: Auto-Synced -> Synced -> Partial -> Not Synced
    val sortedFolders = remember(deviceFolders, enabledBucketIds, deviceFolderItemIds, backedUpIds) {
        deviceFolders.sortedWith(
            compareBy<DeviceMediaFolder> { f ->
                val auto = f.bucketId in enabledBucketIds
                val synced = deviceFolderItemIds[f.bucketId].orEmpty().count { it in backedUpIds }
                val all = f.itemCount > 0 && synced >= f.itemCount
                val partial = synced > 0 && !all
                when {
                    all && auto -> 0
                    all -> 1
                    partial -> 2
                    else -> 3
                }
            }.thenByDescending { it.bucketId in enabledBucketIds }
                .thenByDescending { it.itemCount }
                .thenBy { it.displayName.lowercase() },
        )
    }

    LazyVerticalGrid(
        state = gridState,
        columns = PiksAdaptiveGridCells(baseColumns = currentBase),
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 8.dp + topClearance,
            bottom = 24.dp + bottomClearance,
        ),
        horizontalArrangement = Arrangement.spacedBy(gridGap),
        verticalArrangement = Arrangement.spacedBy(gridGap),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "dev-hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LibrarySubHeader(
                    title = "Device Folders",
                    subtitle = if (hasMediaPermission) "${deviceFolders.size} folders on device" else "Allow media access",
                    onBack = onBack,
                    trailing = {
                        val colIcon = when (currentBase) {
                            4 -> Icons.Outlined.Apps
                            3 -> Icons.Outlined.GridView
                            2 -> Icons.Outlined.Window
                            else -> Icons.Outlined.ViewAgenda
                        }
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    val order = listOf(4, 3, 2, 1)
                                    val idx = order.indexOf(currentBase).coerceAtLeast(0)
                                    onAlbumGridColumnsChange(order[(idx + 1) % order.size])
                                }
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(colIcon, contentDescription = "Cycle grid size", tint = c.muted, modifier = Modifier.size(15.dp))
                            Text("$effectiveCols", style = MaterialTheme.typography.labelMedium, color = c.ink)
                        }
                    },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    SyncLegendDot(Color(0xFF10B981), "Auto-synced")
                    SyncLegendDot(Color(0xFF0EA5E9), "Synced")
                    SyncLegendDot(Color(0xFFF59E0B), "Partial")
                    SyncLegendDot(Color(0xFF64748B), "Not synced")
                }
            }
        }

        if (!hasMediaPermission) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "dev-perm") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = c.accent, modifier = Modifier.size(24.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow photo access", style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text("Browse local folders & sync them to Piks.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    PiksPrimaryButton(text = "Allow", onClick = { permissionLauncher.launch(requiredPermissions) })
                }
            }
        } else {
            itemsIndexed(sortedFolders, key = { _, f -> "lib_dev_${f.bucketId}" }) { devIdx, folder ->
                val isAutoSynced = folder.bucketId in enabledBucketIds
                val ids = deviceFolderItemIds[folder.bucketId].orEmpty()
                val syncedCount = remember(ids, backedUpIds) { ids.count { it in backedUpIds } }
                val allSynced = folder.itemCount > 0 && syncedCount >= folder.itemCount
                val partiallySynced = syncedCount > 0 && !allSynced
                val isFavFolder = folder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID
                var folderMenuOpen by remember { mutableStateOf(false) }

                val syncBadgeColor = when {
                    allSynced && isAutoSynced -> Color(0xFF10B981)
                    allSynced -> Color(0xFF0EA5E9)
                    partiallySynced -> Color(0xFFF59E0B)
                    else -> Color(0xFF64748B)
                }
                val syncBadgeIcon = when {
                    allSynced -> Icons.Outlined.CloudDone
                    partiallySynced -> Icons.Outlined.CloudUpload
                    else -> Icons.Outlined.CloudOff
                }

                Column(
                    modifier = Modifier
                        .piksBubbleReveal(
                            itemKey = "lib_dev_${folder.bucketId}",
                            revealKey = revealKey,
                            staggerIndex = if (devIdx < 12) devIdx else 0,
                            isScrolling = { gridState.isScrollInProgress },
                        )
                        .clip(cardShape)
                        .background(c.surface)
                        .border(1.dp, c.border, cardShape)
                        .clickable { onOpenDeviceFolder(folder) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(c.surfaceSubtle),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (folder.latestThumbUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(folder.latestThumbUri)
                                    .size(320)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = folder.displayName,
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = if (isFavFolder) Icons.Filled.Favorite else Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = if (isFavFolder) Color(0xFFF43F5E) else c.subtle,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(syncBadgeColor.copy(alpha = 0.92f))
                                .then(
                                    if (isAutoSynced) {
                                        Modifier.border(1.25.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = syncBadgeIcon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folder.displayName, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = when {
                                    folder.itemCount == 0 -> "0 items"
                                    allSynced && isAutoSynced -> "${folder.itemCount} · Auto-synced"
                                    allSynced -> "${folder.itemCount} · Synced"
                                    partiallySynced -> "$syncedCount/${folder.itemCount} synced"
                                    else -> "${folder.itemCount} · Not synced"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = syncBadgeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box {
                            IconButton(onClick = { folderMenuOpen = true }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "Options", tint = c.muted, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = folderMenuOpen, onDismissRequest = { folderMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Sync to Piks now") },
                                    leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                                    onClick = { folderMenuOpen = false; onSyncNow(folder) },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isAutoSynced) "Turn off Auto-sync" else "Turn on Auto-sync") },
                                    leadingIcon = { Icon(if (isAutoSynced) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone, contentDescription = null) },
                                    onClick = { folderMenuOpen = false; onToggleAutoSync(folder, !isAutoSynced) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncLegendDot(color: Color, label: String) {
    val c = PiksThemeColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = c.muted)
    }
}
