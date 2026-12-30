package com.piks.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import com.piks.android.ui.components.piksBubbleReveal
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.prefs.GridAspect
import com.piks.android.data.prefs.GridDensity
import com.piks.android.data.prefs.GridSpacing
import com.piks.android.data.upload.DeviceMediaEntry
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalPiksContentWidth
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.adaptiveGridColumns
import com.piks.android.ui.theme.PiksThemeColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val localDayHeaderFmt = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

/**
 * Photos-tab-identical grid view for any On-Device folder opened from the Albums tab.
 * Uses the user's exact GridDensity, GridSpacing, GridAspect, and rounded corners,
 * with live Cloud Sync status badges, in-app Favorites starring (universal Android workaround),
 * and a full-bleed swipeable local Lightbox.
 */
@Composable
fun OnDeviceFolderDetailView(
    folder: DeviceMediaFolder,
    entries: List<DeviceMediaEntry>,
    loading: Boolean,
    savedBackupFolders: List<BackupFolderEntity>,
    backedUpIds: Set<Long>,
    activeUploadIds: Set<Long>,
    localFavoriteIds: Set<Long>,
    gridDensity: GridDensity,
    gridSpacing: GridSpacing,
    gridAspect: GridAspect,
    roundedGridCorners: Boolean,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onToggleAutoSync: (DeviceMediaFolder, Boolean) -> Unit,
    onSyncFolderToPiks: (DeviceMediaFolder) -> Unit,
    onSyncEntriesToPiks: (List<DeviceMediaEntry>) -> Unit,
    onToggleLocalFavorite: (DeviceMediaEntry) -> Unit,
    onGridDensityChange: (GridDensity) -> Unit = {},
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val isAutoSynced = remember(savedBackupFolders, folder.bucketId) {
        savedBackupFolders.any { it.enabled && it.bucketId == folder.bucketId }
    }
    val syncedCount = remember(entries, backedUpIds) {
        entries.count { it.mediaStoreId in backedUpIds }
    }
    val unsyncedCount = (entries.size - syncedCount).coerceAtLeast(0)
    val isFavoritesFolder = folder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID

    // Group local media by day to match the Photos tab timeline look & feel
    val groupedByDay = remember(entries) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val groups = LinkedHashMap<LocalDate, MutableList<DeviceMediaEntry>>()
        for (entry in entries) {
            val day = if (entry.dateModifiedSec > 0L) {
                Instant.ofEpochSecond(entry.dateModifiedSec).atZone(zone).toLocalDate()
            } else {
                today
            }
            groups.getOrPut(day) { mutableListOf() }.add(entry)
        }
        groups.entries.map { (day, list) ->
            val label = when (day) {
                today -> "Today"
                yesterday -> "Yesterday"
                else -> localDayHeaderFmt.format(day)
            }
            label to list.toList()
        }
    }

    var lightboxStartIndex by remember { mutableStateOf<Int?>(null) }
    val gridState = rememberLazyGridState()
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
    val revealKey = remember(folder.bucketId, gridDensity) { "devfolder_${folder.bucketId}_${gridDensity.name}" }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val paneWidth = LocalPiksContentWidth.current.takeIf { it.isSpecified } ?: maxWidth
        val gridColumns = adaptiveGridColumns(gridDensity.columns, paneWidth.value)
        val tileGap = when {
            gridSpacing == GridSpacing.NONE -> 0.dp
            gridDensity.columns >= 5 && gridSpacing == GridSpacing.WIDE -> 12.dp
            else -> gridSpacing.dpValue.dp
        }
        val tileWidthDp = ((paneWidth.value - tileGap.value * (gridColumns + 1)) / gridColumns.coerceAtLeast(1))
            .coerceAtLeast(1f)
        val tileAspect = if (gridAspect == GridAspect.PORTRAIT) 0.75f else 1f
        val ultraCompact = tileWidthDp < 74f
        val compactDuration = tileWidthDp < 92f
        val cornerDp = if (tileWidthDp < 58f) 6.dp else 10.dp

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns),
            contentPadding = PaddingValues(start = tileGap, end = tileGap, top = 0.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(tileGap),
            verticalArrangement = Arrangement.spacedBy(tileGap),
            modifier = Modifier
                .fillMaxSize()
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
        ) {
            // Full-width edge-to-edge album header matching GalleryScreen album-header
            item(span = { GridItemSpan(maxLineSpan) }, key = "device-folder-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val bleedPx = (tileGap * 2).roundToPx()
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = constraints.minWidth + bleedPx,
                                    maxWidth = constraints.maxWidth + bleedPx,
                                ),
                            )
                            layout(placeable.width - bleedPx, placeable.height) {
                                placeable.place(-tileGap.roundToPx(), 0)
                            }
                        }
                        .background(c.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to Albums",
                                tint = c.ink,
                            )
                        }
                        val headerCoverShape = if (roundedGridCorners) RoundedCornerShape(8.dp) else RoundedCornerShape(0.dp)
                        if (folder.latestThumbUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(folder.latestThumbUri)
                                    .size(160)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = folder.displayName,
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(headerCoverShape)
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, headerCoverShape),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$syncedCount of ${entries.size} synced to Piks",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unsyncedCount == 0 && entries.isNotEmpty()) c.success else c.muted,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    val idx = densityCycleOrder.indexOf(gridDensity)
                                    val next = densityCycleOrder[(idx + 1) % densityCycleOrder.size]
                                    onGridDensityChange(next)
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.GridView, contentDescription = "Cycle grid size", tint = c.muted, modifier = Modifier.size(15.dp))
                            Text("$gridColumns", style = MaterialTheme.typography.labelMedium, color = c.ink)
                        }
                        if (unsyncedCount > 0) {
                            PiksPrimaryButton(
                                text = "Sync ($unsyncedCount)",
                                onClick = { onSyncFolderToPiks(folder) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-sync to Piks",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.ink,
                            )
                            Text(
                                text = if (isFavoritesFolder) {
                                    "Tap the heart on any on-device photo in Piks (or move to a Favorites folder) to auto-sync"
                                } else if (isAutoSynced) {
                                    "New items in this folder sync automatically"
                                } else {
                                    "Automatically upload new items to Piks Cloud"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                        Switch(
                            checked = isAutoSynced,
                            onCheckedChange = { onToggleAutoSync(folder, it) },
                        )
                    }
                    HorizontalDivider(color = c.border)
                }
            }

            if (loading && entries.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "device-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = c.accent, modifier = Modifier.size(28.dp))
                    }
                }
            } else if (entries.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "device-empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isFavoritesFolder) "No Device Favorites yet" else "This folder is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                        if (isFavoritesFolder) {
                            Text(
                                text = "Open any Device Folder (like Camera) and tap the heart on photos you want to star & sync, or move photos into a Favorites folder in your gallery app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                }
            } else {
                var runningFlatIdx = 0
                groupedByDay.forEach { (dayLabel, dayEntries) ->
                    val groupStartIdx = runningFlatIdx
                    runningFlatIdx += dayEntries.size

                    item(span = { GridItemSpan(maxLineSpan) }, key = "day_$dayLabel") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = c.ink,
                            )
                            Text(
                                text = "${dayEntries.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.subtle,
                            )
                        }
                    }

                    itemsIndexed(dayEntries, key = { _, e -> e.mediaStoreId }) { localIdx, entry ->
                        val flatIdx = groupStartIdx + localIdx
                        val isSynced = entry.mediaStoreId in backedUpIds
                        val isSyncing = !isSynced && entry.mediaStoreId in activeUploadIds
                        val isLocalFav = entry.mediaStoreId in localFavoriteIds
                        val showCloud = tileWidthDp >= 64f
                        val showHeart = tileWidthDp >= 54f
                        val cornerShape = if (roundedGridCorners) RoundedCornerShape(cornerDp) else null

                        Box(
                            modifier = Modifier
                                .piksBubbleReveal(
                                    itemKey = entry.mediaStoreId,
                                    revealKey = revealKey,
                                    staggerIndex = if (flatIdx < 18) flatIdx else 0,
                                    isScrolling = { gridState.isScrollInProgress },
                                )
                                .aspectRatio(tileAspect)
                                .then(if (cornerShape != null) Modifier.clip(cornerShape) else Modifier)
                                .background(c.surfaceSubtle)
                                .clickable { lightboxStartIndex = flatIdx },
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(entry.uri)
                                    .size(320)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = entry.displayName,
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )

                            // Top-left: 4-state color-coded Cloud Sync badge
                            if (showCloud) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(if (ultraCompact) 3.dp else 5.dp)
                                        .size(if (ultraCompact) 16.dp else 19.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            when {
                                                isSynced && isAutoSynced -> Color(0xE610B981) // Emerald: synced + auto-sync ON
                                                isSynced -> Color(0xE60EA5E9) // Sky Blue: synced (manual)
                                                isSyncing -> Color(0xE6F59E0B) // Amber: syncing / partial
                                                else -> Color(0xBF64748B) // Slate: not synced
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isSynced -> Icons.Outlined.CloudDone
                                            isSyncing -> Icons.Outlined.CloudUpload
                                            else -> Icons.Outlined.CloudOff
                                        },
                                        contentDescription = when {
                                            isSynced -> "Synced to Piks Cloud"
                                            isSyncing -> "Syncing to Piks Cloud"
                                            else -> "On device only"
                                        },
                                        tint = Color.White,
                                        modifier = Modifier.size(if (ultraCompact) 10.dp else 12.dp),
                                    )
                                }
                            }

                            // Top-right: Favorite star indicator / toggle for universal Android Favorites
                            if (showHeart && isLocalFav) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = "Device Favorite",
                                    tint = Color(0xFFFF4D6D),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(if (ultraCompact) 3.dp else 5.dp)
                                        .size(if (ultraCompact) 13.dp else 16.dp),
                                )
                            }

                            // Bottom-right: Video duration pill matching Photos tab
                            if (entry.mediaType == "video") {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(if (compactDuration) 20.dp else 28.dp)
                                        .background(
                                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))),
                                        ),
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(if (ultraCompact) 3.dp else 5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .padding(horizontal = 4.dp, vertical = 1.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = FormatUtils.formatDuration(entry.durationSec),
                                        style = if (ultraCompact) {
                                            MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp)
                                        } else {
                                            MaterialTheme.typography.labelSmall
                                        },
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-bleed swipeable local Lightbox matching Piks Lightbox look & feel
        val startIdx = lightboxStartIndex
        if (startIdx != null && entries.isNotEmpty()) {
            val safeStart = startIdx.coerceIn(0, entries.lastIndex)
            val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { entries.size })
            val current = entries.getOrNull(pagerState.currentPage)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val item = entries[page]
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.uri)
                            .size(1600)
                            .build(),
                        contentDescription = item.displayName,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Top overlay bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { lightboxStartIndex = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Close",
                            tint = Color.White,
                        )
                    }
                    if (current != null) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = FormatUtils.formatBytes(current.fileSize),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                        }
                    }
                }

                // Bottom action bar: Favorite + Cloud Sync status / Sync to Piks
                if (current != null) {
                    val curSynced = current.mediaStoreId in backedUpIds
                    val curSyncing = !curSynced && current.mediaStoreId in activeUploadIds
                    val curFav = current.mediaStoreId in localFavoriteIds
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { onToggleLocalFavorite(current) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (curFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (curFav) Color(0xFFFF4D6D) else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (curFav) "Favorited" else "Favorite",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }

                        if (!curSynced && !curSyncing) {
                            PiksPrimaryButton(
                                text = "Sync to Piks",
                                onClick = { onSyncEntriesToPiks(listOf(current)) },
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (curSynced) Color(0xCC0D9488) else c.accent.copy(alpha = 0.85f))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (curSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = if (curSynced) "Synced to Piks" else "Syncing…",
                                    style = MaterialTheme.typography.labelLarge,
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

