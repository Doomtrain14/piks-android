package com.piks.android.ui.screens

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewComfy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.EmptyTrashJobStatus
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.MemoryYearGroup
import com.piks.android.data.prefs.GridAspect
import com.piks.android.data.prefs.GridDensity
import com.piks.android.data.prefs.GridSpacing
import com.piks.android.media.MemoriesHelper
import com.piks.android.media.PiksImageRequest
import com.piks.android.ui.components.EmptyStateArtwork
import com.piks.android.ui.components.EmptyStateKind
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.NavSection
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksTagEditorSection
import com.piks.android.ui.components.piksBubbleReveal
import com.piks.android.ui.theme.PiksThemeColors

private sealed class TimelineRowItem {
    data class DayHeader(val key: String, val label: String, val count: Int, val itemIds: List<String>) : TimelineRowItem()
    data class MediaTile(val item: MediaItem, val flatIndex: Int) : TimelineRowItem()
}

private fun computeTrashDaysLeft(deletedAt: String?, retentionDays: Int): Int? {
    if (deletedAt.isNullOrBlank()) return null
    val deletedMs = runCatching { Instant.parse(deletedAt).toEpochMilli() }.getOrNull() ?: return null
    val elapsedDays = ((System.currentTimeMillis() - deletedMs) / 86_400_000L).coerceAtLeast(0L).toInt()
    return (retentionDays - elapsedDays).coerceAtLeast(0)
}

private data class TimelineMonthAnchor(
    val ym: YearMonth,
    val shortLabel: String,
    val fullLabel: String,
    val gridIndex: Int,
)

private val monthShortFmt = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
private val monthFullFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
private val dateDisplayFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
private val gridDensityZoomOrder = listOf(
    GridDensity.LARGE,       // 2 columns (most zoomed in)
    GridDensity.COMFORTABLE, // 3 columns
    GridDensity.COMPACT,     // 4 columns
    GridDensity.CONDENSED,   // 5 columns (most zoomed out)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(
    section: NavSection,
    album: AlbumSummary?,
    items: List<MediaItem>,
    totalCount: Int,
    nextCursor: String?,
    loading: Boolean,
    refreshing: Boolean,
    typeFilter: String,
    encFilter: String,
    dateFrom: String,
    dateTo: String,
    gridDensity: GridDensity,
    roundedGridCorners: Boolean = true,
    gridAspect: GridAspect = GridAspect.SQUARE,
    gridSpacing: GridSpacing = GridSpacing.NORMAL,
    vaultStatus: VaultStatus,
    shareKeyVersion: Long = 0L,
    selectedIds: Set<String>,
    deletingIds: Set<String> = emptySet(),
    memories: List<MemoryYearGroup> = emptyList(),
    matchingAlbums: List<AlbumSummary> = emptyList(),
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, avatarUpdatedAt: String?) -> String? = { _, _ -> null },
    onBackFromAlbum: () -> Unit,
    onSetAlbumCover: (albumId: String, coverMediaId: String?) -> Unit = { _, _ -> },
    onShareAlbum: (AlbumSummary) -> Unit = {},
    onDeleteAlbum: (String) -> Unit = {},
    onLeaveSharedAlbum: (String) -> Unit = {},
    onOpenAlbumFromSearch: (String) -> Unit = {},
    onTypeFilterChange: (String) -> Unit,
    onEncFilterChange: (String) -> Unit,
    onDateRangeChange: (String, String) -> Unit,
    onResetFilters: () -> Unit,
    onDensityChange: (GridDensity) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLightbox: (Int) -> Unit,
    onOpenMemory: (MemoryYearGroup) -> Unit = {},
    onToggleSelect: (String) -> Unit,
    onSetSelectedIds: (Set<String>) -> Unit = {},
    onClearSelection: () -> Unit,
    onBulkAction: (String) -> Unit,
    onBulkAddTag: (List<String>, String) -> Unit = { _, _ -> },
    onBulkDownload: (List<String>) -> Unit = {},
    onBulkShare: (List<String>) -> Unit = {},
    recentTags: List<String> = emptyList(),
    libraryTags: List<String> = emptyList(),
    onOpenAlbumPicker: (List<String>) -> Unit,
    onRemoveFromAlbum: (List<String>) -> Unit,
    onEmptyTrash: () -> Unit,
    emptyTrashJob: EmptyTrashJobStatus? = null,
    trashTotalCount: Int = 0,
    trashSizeBytes: Long = 0L,
    trashRetentionDays: Int = 30,
    onOpenVaultUnlock: () -> Unit,
    onOpenUpload: () -> Unit,
) {
    val c = PiksThemeColors.current
    val view = LocalView.current
    val density = LocalDensity.current
    var showFilterSheet by remember { mutableStateOf(false) }
    var showCoverPickerSheet by remember { mutableStateOf(false) }
    var showBulkTagSheet by remember { mutableStateOf(false) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var draftFrom by remember(dateFrom) { mutableStateOf(dateFrom) }
    var draftTo by remember(dateTo) { mutableStateOf(dateTo) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var showBulkPermanentConfirm by remember { mutableStateOf(false) }
    var showLeaveSharedConfirm by remember(album?.id) { mutableStateOf(false) }
    var showDeleteAlbumConfirm by remember(album?.id) { mutableStateOf(false) }
    var albumMenuExpanded by remember(album?.id) { mutableStateOf(false) }
    val activeFilterCount = (if (typeFilter != "all") 1 else 0) +
        (if (encFilter != "all") 1 else 0) +
        (if (dateFrom.isNotBlank() || dateTo.isNotBlank()) 1 else 0)

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

    // Live references for smooth pointerInput gesture loops without resetting mid-gesture
    val latestDensity by rememberUpdatedState(gridDensity)
    val latestOnDensityChange by rememberUpdatedState(onDensityChange)
    val latestSelectedIds by rememberUpdatedState(selectedIds)
    val latestOnSetSelectedIds by rememberUpdatedState(onSetSelectedIds)
    val mediaIdOrder = remember(items) { items.map { it.id } }
    val mediaIndexById = remember(mediaIdOrder) {
        mediaIdOrder.withIndex().associate { (idx, id) -> id to idx }
    }
    val latestMediaIdOrder by rememberUpdatedState(mediaIdOrder)
    val latestMediaIndexById by rememberUpdatedState(mediaIndexById)

    // Auto-scroll speed while drag-selecting near top/bottom edges
    var dragAutoScrollDelta by remember { mutableFloatStateOf(0f) }
    var gridHeightPx by remember { mutableFloatStateOf(1f) }
    // Guard against the tile's clickable receiving the unconsumed pointer-up right after a single-tile long press
    var longPressSelectionActive by remember { mutableStateOf(false) }
    var suppressTileClickUntilMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragAutoScrollDelta) {
        if (dragAutoScrollDelta == 0f) return@LaunchedEffect
        while (isActive && dragAutoScrollDelta != 0f) {
            gridState.scrollBy(dragAutoScrollDelta)
            delay(16L)
        }
    }

    val showMemoriesCarousel = section == NavSection.PHOTOS && album == null && activeFilterCount == 0 && memories.isNotEmpty()
    val showMatchingAlbums = album == null && matchingAlbums.isNotEmpty()
    // Group items by local calendar date matching web TimelineGrid
    val headerSlotOffset = (if (album != null) 1 else 0) +
        (if (section == NavSection.TRASH) 1 else 0) +
        (if (showMemoriesCarousel) 1 else 0) +
        (if (showMatchingAlbums) 1 else 0) + 1
    val (timelineRows, monthAnchors) = remember(items, headerSlotOffset) {
        val out = mutableListOf<TimelineRowItem>()
        val anchors = mutableListOf<TimelineMonthAnchor>()
        val seenMonths = HashSet<YearMonth>()
        val grouped = items.withIndex().groupBy { (_, item) -> FormatUtils.dayKeyFromIso(item.takenAt) }
        for ((date, entries) in grouped) {
            val ym = YearMonth.from(date)
            if (seenMonths.add(ym)) {
                anchors += TimelineMonthAnchor(
                    ym = ym,
                    shortLabel = if (ym.monthValue == 1 || anchors.isEmpty()) "${ym.year}" else ym.format(monthShortFmt),
                    fullLabel = ym.format(monthFullFmt),
                    gridIndex = headerSlotOffset + out.size,
                )
            }
            out += TimelineRowItem.DayHeader(
                key = "day-$date",
                label = FormatUtils.formatDayHeader(date),
                count = entries.size,
                itemIds = entries.map { it.value.id },
            )
            for ((idx, media) in entries) {
                out += TimelineRowItem.MediaTile(media, idx)
            }
        }
        out to anchors
    }
    val rowDayHeaders = remember(timelineRows) {
        var current: TimelineRowItem.DayHeader? = null
        timelineRows.map { row ->
            if (row is TimelineRowItem.DayHeader) current = row
            current
        }
    }

    val context = LocalContext.current
    val sharedPlaceholder = remember(c.surfaceSubtle) { ColorPainter(c.surfaceSubtle) }
    val targetTilePx = when (gridDensity) {
        GridDensity.CONDENSED -> 220
        GridDensity.COMPACT -> 320
        GridDensity.COMFORTABLE -> 440
        GridDensity.LARGE -> 600
    }

    // Zero-recomposition scroll observer: triggers pagination immediately and warms upcoming
    // thumbnails once a fling slows/settles so active flings stay locked at 60-120fps.
    val latestNextCursor by rememberUpdatedState(nextCursor)
    val latestLoading by rememberUpdatedState(loading)
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    val prefetchedIds = remember(vaultUnlocked, targetTilePx) { HashSet<String>() }
    LaunchedEffect(gridState, timelineRows, vaultUnlocked, targetTilePx) {
        snapshotFlow {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            Pair(lastVisible, gridState.isScrollInProgress)
        }
            .distinctUntilChanged()
            .collect { (lastVisible, scrolling) ->
                if (lastVisible < 0) return@collect
                if (latestNextCursor != null && !latestLoading && timelineRows.isNotEmpty() && lastVisible >= timelineRows.size - 16) {
                    latestOnLoadMore()
                }
                if (!scrolling) {
                    val startRow = (lastVisible - headerSlotOffset + 1).coerceAtLeast(0)
                    val endRow = (startRow + 18).coerceAtMost(timelineRows.lastIndex)
                    for (rIdx in startRow..endRow) {
                        val tile = timelineRows.getOrNull(rIdx) as? TimelineRowItem.MediaTile ?: continue
                        val item = tile.item
                        if (item.isEncrypted && !vaultUnlocked) continue
                        if (prefetchedIds.add(item.id)) {
                            val req = ImageRequest.Builder(context)
                                .data(PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked, shareKeyVersion = shareKeyVersion))
                                .size(targetTilePx, targetTilePx)
                                .precision(Precision.INEXACT)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build()
                            imageLoader.enqueue(req)
                        }
                    }
                }
            }
    }

    fun hitTestMediaIndex(pos: Offset): Int? {
        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            val left = info.offset.x.toFloat()
            val top = info.offset.y.toFloat()
            pos.x in left..(left + info.size.width) && pos.y in top..(top + info.size.height)
        } ?: return null
        val key = hit.key as? String ?: return null
        return latestMediaIndexById[key]
    }

    val edgeZonePx = with(density) { 64.dp.toPx() }
    val maxAutoScrollPx = with(density) { 18.dp.toPx() }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val tileGap = when {
                gridSpacing == GridSpacing.NONE -> 0.dp
                gridDensity == GridDensity.CONDENSED && gridSpacing == GridSpacing.WIDE -> 12.dp
                else -> gridSpacing.dpValue.dp
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(gridDensity.columns),
                contentPadding = PaddingValues(
                    start = tileGap,
                    end = tileGap,
                    top = 8.dp,
                    bottom = if (selectedIds.isNotEmpty()) 144.dp else 20.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(tileGap),
                verticalArrangement = Arrangement.spacedBy(tileGap),
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { gridHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                    // Two-finger pinch-to-zoom directly on the photo grid (zero allocation on single-finger scroll)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var zoomAccum = 1f
                            do {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                if (changes.size >= 2 && changes.count { it.pressed } >= 2) {
                                    val zoomDelta = event.calculateZoom()
                                    if (zoomDelta.isFinite() && zoomDelta > 0f) {
                                        zoomAccum *= zoomDelta
                                        val curIdx = gridDensityZoomOrder.indexOf(latestDensity).coerceAtLeast(0)
                                        if (zoomAccum > 1.24f && curIdx > 0) {
                                            latestOnDensityChange(gridDensityZoomOrder[curIdx - 1])
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            zoomAccum = 1f
                                        } else if (zoomAccum < 0.78f && curIdx < gridDensityZoomOrder.lastIndex) {
                                            latestOnDensityChange(gridDensityZoomOrder[curIdx + 1])
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            zoomAccum = 1f
                                        }
                                    }
                                    for (i in changes.indices) {
                                        val change = changes[i]
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } while (changes.any { it.pressed })
                        }
                    }
                    // Long-press + drag across tiles to smoothly select or deselect a range
                    .pointerInput(Unit) {
                        var anchorIdx = -1
                        var lastIdx = -1
                        var baseSelection = emptySet<String>()
                        var selecting = true
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                val idx = hitTestMediaIndex(startOffset) ?: return@detectDragGesturesAfterLongPress
                                val ids = latestMediaIdOrder
                                if (idx !in ids.indices) return@detectDragGesturesAfterLongPress
                                val startId = ids[idx]
                                anchorIdx = idx
                                lastIdx = idx
                                baseSelection = latestSelectedIds
                                selecting = startId !in baseSelection
                                longPressSelectionActive = true
                                suppressTileClickUntilMs = SystemClock.uptimeMillis() + 450L
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                latestOnSetSelectedIds(
                                    if (selecting) baseSelection + startId else baseSelection - startId,
                                )
                            },
                            onDrag = { change, _ ->
                                if (anchorIdx < 0) return@detectDragGesturesAfterLongPress
                                change.consume()
                                suppressTileClickUntilMs = SystemClock.uptimeMillis() + 450L
                                val y = change.position.y
                                dragAutoScrollDelta = when {
                                    y < edgeZonePx -> -maxAutoScrollPx * ((edgeZonePx - y) / edgeZonePx).coerceIn(0.2f, 1f)
                                    y > gridHeightPx - edgeZonePx -> maxAutoScrollPx * ((y - (gridHeightPx - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1f)
                                    else -> 0f
                                }
                                val curIdx = hitTestMediaIndex(change.position) ?: return@detectDragGesturesAfterLongPress
                                if (curIdx != lastIdx) {
                                    lastIdx = curIdx
                                    val ids = latestMediaIdOrder
                                    val from = minOf(anchorIdx, curIdx).coerceIn(0, ids.lastIndex)
                                    val to = maxOf(anchorIdx, curIdx).coerceIn(0, ids.lastIndex)
                                    val rangeSet = ids.subList(from, to + 1).toSet()
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSetSelectedIds(
                                        if (selecting) baseSelection + rangeSet else baseSelection - rangeSet,
                                    )
                                }
                            },
                            onDragEnd = {
                                anchorIdx = -1
                                lastIdx = -1
                                dragAutoScrollDelta = 0f
                                longPressSelectionActive = false
                                suppressTileClickUntilMs = SystemClock.uptimeMillis() + 350L
                            },
                            onDragCancel = {
                                anchorIdx = -1
                                lastIdx = -1
                                dragAutoScrollDelta = 0f
                                longPressSelectionActive = false
                                suppressTileClickUntilMs = SystemClock.uptimeMillis() + 350L
                            },
                        )
                    },
            ) {
                // Clean, spacious 2-row album & shared album detail header with owner avatar photo
                if (album != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "album-header") {
                        val ownerName = album.ownerDisplayName ?: album.ownerUsername ?: "Owner"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surface)
                                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Row 1: Back + clear bold Album Title + clean actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                IconButton(
                                    onClick = onBackFromAlbum,
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back to Albums",
                                        tint = c.ink,
                                    )
                                }
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = c.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!album.isSharedWithMe) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (album.isShared) c.accentSoft else c.surfaceSubtle)
                                            .border(
                                                1.dp,
                                                if (album.isShared) c.accent.copy(alpha = 0.4f) else c.border,
                                                CircleShape,
                                            )
                                            .clickable { onShareAlbum(album) }
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = "Share album",
                                            tint = if (album.isShared) c.accentInk else c.muted,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (album.isShared) "Shared" else "Share",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (album.isShared) c.accentInk else c.ink,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { albumMenuExpanded = true },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = "Album options",
                                                tint = c.ink,
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = albumMenuExpanded,
                                            onDismissRequest = { albumMenuExpanded = false },
                                        ) {
                                            if (items.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Choose cover photo") },
                                                    leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                                    onClick = {
                                                        albumMenuExpanded = false
                                                        showCoverPickerSheet = true
                                                    },
                                                )
                                            }
                                            if (album.coverMediaId != null) {
                                                DropdownMenuItem(
                                                    text = { Text("Reset cover") },
                                                    leadingIcon = { Icon(Icons.Outlined.RestartAlt, contentDescription = null) },
                                                    onClick = {
                                                        albumMenuExpanded = false
                                                        onSetAlbumCover(album.id, null)
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Delete album", color = c.danger) },
                                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.danger) },
                                                onClick = {
                                                    albumMenuExpanded = false
                                                    showDeleteAlbumConfirm = true
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    if (album.canUpload) {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(c.accentSoft)
                                                .border(1.dp, c.accent.copy(alpha = 0.4f), CircleShape)
                                                .clickable { onOpenUpload() }
                                                .padding(horizontal = 11.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CloudUpload,
                                                contentDescription = "Upload to shared album",
                                                tint = c.accentInk,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "Upload",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = c.accentInk,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { albumMenuExpanded = true },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = "Shared album options",
                                                tint = c.ink,
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = albumMenuExpanded,
                                            onDismissRequest = { albumMenuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Leave shared album", color = c.danger) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.AutoMirrored.Outlined.Logout,
                                                        contentDescription = null,
                                                        tint = c.danger,
                                                    )
                                                },
                                                onClick = {
                                                    albumMenuExpanded = false
                                                    showLeaveSharedConfirm = true
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // Row 2: Owner avatar photo + metadata + uncramped permission pills
                            if (album.isSharedWithMe) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val ownerAvatar = album.ownerId?.takeIf { it.isNotBlank() }?.let { uid ->
                                        avatarUrlFor(uid, album.ownerAvatarUpdatedAt)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .border(1.dp, c.borderStrong, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = FormatUtils.initials(ownerName),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.accentInk,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (ownerAvatar != null && album.ownerHasAvatar != false) {
                                            AsyncImage(
                                                model = ownerAvatar,
                                                contentDescription = ownerName,
                                                imageLoader = imageLoader,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Shared by $ownerName",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${album.itemCount} ${if (album.itemCount == 1) "item" else "items"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.muted,
                                        )
                                    }
                                }

                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (album.canUpload) c.accentSoft else c.surfaceSubtle)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (album.canUpload) Icons.Outlined.CloudUpload else Icons.Outlined.Visibility,
                                            contentDescription = null,
                                            tint = if (album.canUpload) c.accentInk else c.muted,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (album.canUpload) "Can upload" else "View only",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (album.canUpload) c.accentInk else c.muted,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (album.allowDownload) c.surfaceSubtle else c.warningSoft)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = null,
                                            tint = if (album.allowDownload) c.muted else c.warning,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (album.allowDownload) "Downloads allowed" else "No downloads",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (album.allowDownload) c.muted else c.warning,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "${album.itemCount} ${if (album.itemCount == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                    )
                                    if (album.hasPublicLink || album.isShared) {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(c.accentSoft)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (album.hasPublicLink) Icons.Outlined.Public else Icons.Outlined.People,
                                                contentDescription = null,
                                                tint = c.accentInk,
                                                modifier = Modifier.size(12.dp),
                                            )
                                            Text(
                                                text = if (album.hasPublicLink) "Public link" else "Shared",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.accentInk,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            if (album.description.isNotBlank()) {
                                Text(
                                    text = album.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Trash header with count/size summary, Empty button, and live inline progress bar
                if (section == NavSection.TRASH) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "trash-banner") {
                        val isEmptying = emptyTrashJob?.isRunning == true
                        val shownTrashCount = if (trashTotalCount > 0) trashTotalCount else totalCount
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface)
                                .border(
                                    1.dp,
                                    if (isEmptying) c.danger.copy(alpha = 0.35f) else c.border,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Trash",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.ink,
                                    )
                                    Text(
                                        text = if (shownTrashCount > 0) {
                                            buildString {
                                                append("$shownTrashCount ${if (shownTrashCount == 1) "item" else "items"}")
                                                if (trashSizeBytes > 0L) {
                                                    append(" · ${FormatUtils.formatBytes(trashSizeBytes)}")
                                                }
                                                append(" · Auto-deleted after ${trashRetentionDays}d")
                                            }
                                        } else {
                                            "Auto-deleted after $trashRetentionDays days"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                    )
                                }
                                if (items.isNotEmpty() || isEmptying) {
                                    Spacer(Modifier.width(8.dp))
                                    PiksPrimaryButton(
                                        text = if (isEmptying && emptyTrashJob != null) {
                                            "Emptying ${emptyTrashJob.doneCount}/${emptyTrashJob.total}"
                                        } else {
                                            "Empty"
                                        },
                                        danger = true,
                                        enabled = !isEmptying,
                                        onClick = { showEmptyTrashConfirm = true },
                                    )
                                }
                            }
                            if (isEmptying && emptyTrashJob != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = emptyTrashJob.currentItemName ?: "Deleting from storage…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${emptyTrashJob.doneCount} / ${emptyTrashJob.total} (${emptyTrashJob.progressPct}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.danger,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (emptyTrashJob.progressPct / 100f).coerceIn(0.04f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = c.danger,
                                        trackColor = c.border,
                                    )
                                }
                            }
                        }
                    }
                }

                // Calm "On This Day" Memories carousel (only shown when prior-year memories exist for today)
                if (showMemoriesCarousel) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "memories-carousel") {
                        MemoriesCarouselSection(
                            memories = memories,
                            vaultUnlocked = vaultUnlocked,
                            imageLoader = imageLoader,
                            onOpenMemory = onOpenMemory,
                        )
                    }
                }

                // Matching albums shortcut row when searching by album name
                if (showMatchingAlbums) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "matching-albums-row") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Matching Albums",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.subtle,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                lazyRowItems(matchingAlbums, key = { it.id }) { alb ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.accentSoft)
                                            .border(1.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                            .clickable { onOpenAlbumFromSearch(alb.id) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoAlbum,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = alb.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = c.accentInk,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${alb.itemCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.accentInk.copy(alpha = 0.75f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Clean single-row utility bar (count + compact Filter sheet trigger + single Density toggle)
                item(span = { GridItemSpan(maxLineSpan) }, key = "filter-bar") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "$totalCount ${if (totalCount == 1) "item" else "items"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.subtle,
                                )
                                if (activeFilterCount > 0) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable(onClick = onResetFilters)
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Clean Filter sheet trigger
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (activeFilterCount > 0) c.accentSoft else c.surfaceSubtle)
                                        .clickable { showFilterSheet = true }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Filters",
                                        tint = if (activeFilterCount > 0) c.accent else c.muted,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (activeFilterCount > 0) c.accentInk else c.muted,
                                        fontWeight = if (activeFilterCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                }

                                // Single-tap Grid Density cycle button (5-col Condensed -> 4-col Compact -> 3-col Comfortable -> 2-col Large)
                                val densityIcon = when (gridDensity) {
                                    GridDensity.CONDENSED -> Icons.Outlined.Apps
                                    GridDensity.COMPACT -> Icons.Outlined.ViewComfy
                                    GridDensity.COMFORTABLE -> Icons.Outlined.GridView
                                    GridDensity.LARGE -> Icons.Outlined.Window
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surfaceSubtle)
                                        .clickable {
                                            val next = when (gridDensity) {
                                                GridDensity.CONDENSED -> GridDensity.COMPACT
                                                GridDensity.COMPACT -> GridDensity.COMFORTABLE
                                                GridDensity.COMFORTABLE -> GridDensity.LARGE
                                                GridDensity.LARGE -> GridDensity.CONDENSED
                                            }
                                            onDensityChange(next)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = densityIcon,
                                        contentDescription = "Change grid density (${gridDensity.columns} columns)",
                                        tint = c.muted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Skeleton shimmer while first page loads
                val tileAspect = if (gridAspect == GridAspect.PORTRAIT) 0.75f else 1f
                if (loading && items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "skeleton-shimmer") {
                        GallerySkeletonShimmer(
                            columns = gridDensity.columns,
                            tileGap = tileGap,
                            roundedCorners = roundedGridCorners,
                            tileAspect = tileAspect,
                        )
                    }
                }

                // Empty state with ported web EmptyStateArtwork
                if (!loading && items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty-state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val artKind = when {
                                activeFilterCount > 0 -> EmptyStateKind.SEARCH
                                section == NavSection.FAVORITES -> EmptyStateKind.FAVORITES
                                section == NavSection.TRASH -> EmptyStateKind.TRASH
                                else -> EmptyStateKind.PHOTOS
                            }
                            EmptyStateArtwork(kind = artKind)
                            Text(
                                text = when {
                                    activeFilterCount > 0 -> "No matching items"
                                    section == NavSection.FAVORITES -> "No favorites yet"
                                    section == NavSection.TRASH -> "Trash is empty"
                                    else -> "No photos or videos yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                            )
                            Text(
                                text = when {
                                    activeFilterCount > 0 -> "Try adjusting or resetting your active filters."
                                    section == NavSection.FAVORITES -> "Tap the heart on any photo or video to pin it here."
                                    section == NavSection.TRASH -> "Deleted items appear here before permanent cleanup."
                                    else -> "Upload media manually or enable automatic background backup."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            if (section == NavSection.PHOTOS) {
                                Spacer(Modifier.height(6.dp))
                                PiksPrimaryButton(text = "Upload photos & videos", onClick = onOpenUpload)
                            }
                        }
                    }
                }

                // Timeline day headers & media tiles (zero-fade scroll-in, hardware cached, skippable)
                val showAlbumBadge = album == null
                val selectionMode = selectedIds.isNotEmpty()
                items(
                    items = timelineRows,
                    key = { row ->
                        when (row) {
                            is TimelineRowItem.DayHeader -> row.key
                            is TimelineRowItem.MediaTile -> row.item.id
                        }
                    },
                    contentType = { row ->
                        when (row) {
                            is TimelineRowItem.DayHeader -> "day_header"
                            is TimelineRowItem.MediaTile -> "media_tile"
                        }
                    },
                    span = { row ->
                        when (row) {
                            is TimelineRowItem.DayHeader -> GridItemSpan(maxLineSpan)
                            is TimelineRowItem.MediaTile -> GridItemSpan(1)
                        }
                    },
                ) { row ->
                    val itemAnimModifier = Modifier.animateItem(
                        fadeInSpec = null,
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        fadeOutSpec = tween(200),
                    )
                    when (row) {
                        is TimelineRowItem.DayHeader -> {
                            val allDaySelected = row.itemIds.isNotEmpty() && row.itemIds.all { it in selectedIds }
                            Row(
                                modifier = itemAnimModifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp, bottom = 6.dp, start = 8.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.ink,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = row.count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.subtle,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(c.surfaceSubtle)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                allDaySelected -> c.accent
                                                selectionMode -> c.surfaceSubtle
                                                else -> Color.Transparent
                                            },
                                        )
                                        .border(
                                            width = 1.5.dp,
                                            color = when {
                                                allDaySelected -> c.accent
                                                selectionMode -> c.borderStrong
                                                else -> c.border
                                            },
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            val next = if (allDaySelected) {
                                                selectedIds - row.itemIds.toSet()
                                            } else {
                                                selectedIds + row.itemIds
                                            }
                                            onSetSelectedIds(next)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = if (allDaySelected) "Deselect day" else "Select all in day",
                                        tint = if (allDaySelected) Color.White else c.subtle.copy(alpha = if (selectionMode) 0.7f else 0.45f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                        is TimelineRowItem.MediaTile -> {
                            val selected = selectionMode && row.item.id in selectedIds
                            val trashDaysLeft = if (section == NavSection.TRASH) {
                                computeTrashDaysLeft(row.item.deletedAt, trashRetentionDays)
                            } else {
                                null
                            }
                            val revealKey = remember(section, album?.id) { "${section.name}_${album?.id.orEmpty()}" }
                            MediaGridTile(
                                item = row.item,
                                vaultUnlocked = vaultUnlocked,
                                shareKeyVersion = shareKeyVersion,
                                selected = selected,
                                selectionMode = selectionMode,
                                showAlbumBadge = showAlbumBadge,
                                roundedCorners = roundedGridCorners,
                                tileAspect = tileAspect,
                                gridColumns = gridDensity.columns,
                                targetTilePx = targetTilePx,
                                trashDaysLeft = trashDaysLeft,
                                placeholderPainter = sharedPlaceholder,
                                imageLoader = imageLoader,
                                modifier = itemAnimModifier.piksBubbleReveal(
                                    itemKey = row.item.id,
                                    revealKey = revealKey,
                                    staggerIndex = if (row.flatIndex < 15) row.flatIndex else 0,
                                    isScrolling = { gridState.isScrollInProgress },
                                    isDeleting = row.item.id in deletingIds,
                                ),
                                onClick = {
                                    if (longPressSelectionActive || SystemClock.uptimeMillis() < suppressTileClickUntilMs) {
                                        return@MediaGridTile
                                    }
                                    if (selectionMode) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onToggleSelect(row.item.id)
                                    } else {
                                        onOpenLightbox(row.flatIndex)
                                    }
                                },
                            )
                        }
                    }
                }

                if (loading && items.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading-spinner") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp,
                                color = c.accent,
                            )
                        }
                    }
                }
            }
        }

        // Sticky current date header that stays in view while scrolling (matches Web sticky day headers)
        StickyDateHeaderOverlay(
            gridState = gridState,
            headerSlotOffset = headerSlotOffset,
            timelineRows = timelineRows,
            rowDayHeaders = rowDayHeaders,
            selectedIds = selectedIds,
            onToggleSelectDay = { dayIds, allSelected ->
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                val next = if (allSelected) {
                    selectedIds - dayIds.toSet()
                } else {
                    selectedIds + dayIds
                }
                onSetSelectedIds(next)
            },
            modifier = Modifier.align(Alignment.TopStart),
        )

        // Isolated scrubber composable so gridState scroll/index reads NEVER recompose GalleryScreen
        TimelineScrubberOverlay(
            gridState = gridState,
            monthAnchors = monthAnchors,
            enabled = selectedIds.isEmpty(),
            modifier = Modifier.align(Alignment.CenterEnd),
        )

        // Floating multi-select bulk action bar (spacious 2-row dock with prominent Delete button)
        AnimatedVisibility(
            visible = selectedIds.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(160)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .fillMaxWidth(),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceRaised,
                border = androidx.compose.foundation.BorderStroke(1.dp, c.borderStrong),
                shadowElevation = 10.dp,
            ) {
                if (section == NavSection.TRASH) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                IconButton(
                                    onClick = onClearSelection,
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear selection", tint = c.muted)
                                }
                                Text(
                                    text = "${selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.successSoft)
                                    .border(1.dp, c.success.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onBulkAction("restore")
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.RestoreFromTrash,
                                    contentDescription = "Restore",
                                    tint = c.success,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Restore",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.success,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.danger)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        showBulkPermanentConfirm = true
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteForever,
                                    contentDescription = "Delete forever",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Delete forever",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                } else {
                    val selectedMedia = remember(items, selectedIds) {
                        items.filter { it.id in selectedIds }
                    }
                    val allSelectedFav = selectedMedia.isNotEmpty() && selectedMedia.all { it.isFavorite }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top row: selection count + large, unmistakable Delete pill button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = onClearSelection,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear selection", tint = c.muted)
                                }
                                Text(
                                    text = "${selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            if (album?.isSharedWithMe != true) {
                                Row(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.dangerSoft)
                                        .border(1.dp, c.danger.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            onBulkAction("trash")
                                        }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete selected",
                                        tint = c.danger,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Text(
                                        text = "Delete",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.danger,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = c.border, thickness = 1.dp)

                        // Bottom row: evenly distributed secondary actions with generous tap targets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (album?.isSharedWithMe != true) {
                                BulkDockActionItem(
                                    icon = if (allSelectedFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    label = if (allSelectedFav) "Unfav" else "Favorite",
                                    tint = if (allSelectedFav) Color(0xFFFF4D6D) else c.ink,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onBulkAction(if (allSelectedFav) "unfavorite" else "favorite")
                                    },
                                )
                                BulkDockActionItem(
                                    icon = Icons.Outlined.LocalOffer,
                                    label = "Tag",
                                    tint = c.ink,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        showBulkTagSheet = true
                                    },
                                )
                                BulkDockActionItem(
                                    icon = Icons.Outlined.AddToPhotos,
                                    label = "Album",
                                    tint = c.ink,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onOpenAlbumPicker(selectedIds.toList())
                                    },
                                )
                            }
                            if (album?.allowDownload != false) {
                                BulkDockActionItem(
                                    icon = Icons.Outlined.Download,
                                    label = "Save",
                                    tint = c.ink,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onBulkDownload(selectedIds.toList())
                                    },
                                )
                                BulkDockActionItem(
                                    icon = Icons.Outlined.Share,
                                    label = "Share",
                                    tint = c.ink,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onBulkShare(selectedIds.toList())
                                    },
                                )
                            }
                            if (album != null && !album.isSharedWithMe) {
                                BulkDockActionItem(
                                    icon = Icons.Outlined.Close,
                                    label = "Remove",
                                    tint = c.warning,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onRemoveFromAlbum(selectedIds.toList())
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Filter Library", style = MaterialTheme.typography.titleLarge, color = c.ink)
                    if (activeFilterCount > 0) {
                        TextButton(
                            onClick = {
                                draftFrom = ""
                                draftTo = ""
                                onResetFilters()
                            },
                        ) {
                            Text("Reset all", color = c.accent)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Media type", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    PiksSegmentedBar(
                        options = listOf("all" to "All", "photo" to "Photos", "video" to "Videos"),
                        selected = typeFilter,
                        onSelect = onTypeFilterChange,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Protection", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    PiksSegmentedBar(
                        options = listOf("all" to "All", "true" to "Encrypted", "false" to "Standard"),
                        selected = encFilter,
                        onSelect = onEncFilterChange,
                        accentSelectedFor = "true",
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Date range", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    val hasRange = draftFrom.isNotBlank() || draftTo.isNotBlank()
                    val formattedRange = remember(draftFrom, draftTo) {
                        formatDateRangeLabel(draftFrom, draftTo)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (hasRange) c.accentSoft else c.surfaceSubtle)
                            .border(
                                1.dp,
                                if (hasRange) c.accent.copy(alpha = 0.35f) else c.border,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { showDateRangeDialog = true }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = if (hasRange) c.accent else c.muted,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = formattedRange,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (hasRange) c.accentInk else c.muted,
                                fontWeight = if (hasRange) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (hasRange) {
                            IconButton(
                                onClick = {
                                    draftFrom = ""
                                    draftTo = ""
                                    onDateRangeChange("", "")
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear date range",
                                    tint = c.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Pick date range",
                                tint = c.subtle,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                PiksPrimaryButton(
                    text = "Done",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (draftFrom.trim() != dateFrom || draftTo.trim() != dateTo) {
                            onDateRangeChange(draftFrom.trim(), draftTo.trim())
                        }
                        showFilterSheet = false
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Album Cover Picker bottom sheet
    if (showCoverPickerSheet && album != null) {
        ModalBottomSheet(
            onDismissRequest = { showCoverPickerSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Choose album cover",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.ink,
                        )
                        Text(
                            text = album.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    if (album.coverMediaId != null) {
                        TextButton(
                            onClick = {
                                onSetAlbumCover(album.id, null)
                                showCoverPickerSheet = false
                            },
                        ) {
                            Text("Reset", color = c.accent)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                ) {
                    items(items, key = { "cover-${it.id}" }) { media ->
                        val isCurrent = album.coverMediaId == media.id
                        val isLocked = media.isEncrypted && !vaultUnlocked
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) c.accent else c.border,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    onSetAlbumCover(album.id, media.id)
                                    showCoverPickerSheet = false
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Locked",
                                    tint = c.muted,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                val coverReq = remember(media.id, vaultUnlocked) {
                                    ImageRequest.Builder(context)
                                        .data(PiksImageRequest(item = media, fullSize = false, vaultUnlocked = vaultUnlocked, shareKeyVersion = shareKeyVersion))
                                        .size(320, 320)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .build()
                                }
                                AsyncImage(
                                    model = coverReq,
                                    contentDescription = media.filename ?: "Album item",
                                    imageLoader = imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(c.accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Current cover",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Multi-select Bulk Tagging bottom sheet
    if (showBulkTagSheet && selectedIds.isNotEmpty()) {
        var appliedSessionTags by remember(selectedIds) { mutableStateOf<List<String>>(emptyList()) }
        ModalBottomSheet(
            onDismissRequest = { showBulkTagSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Tag ${selectedIds.size} ${if (selectedIds.size == 1) "item" else "items"}",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.ink,
                        )
                        Text(
                            text = "Tap any suggestion or type a new tag to apply",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    TextButton(onClick = { showBulkTagSheet = false }) {
                        Text("Done", color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
                PiksTagEditorSection(
                    currentTags = appliedSessionTags,
                    recentTags = recentTags,
                    libraryTags = libraryTags,
                    onAddTag = { tag ->
                        if (appliedSessionTags.none { it.equals(tag, ignoreCase = true) }) {
                            appliedSessionTags = appliedSessionTags + tag
                        }
                        onBulkAddTag(selectedIds.toList(), tag)
                    },
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showDateRangeDialog) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = parseIsoDateToUtcMillis(draftFrom),
            initialSelectedEndDateMillis = parseIsoDateToUtcMillis(draftTo),
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val startIso = pickerState.selectedStartDateMillis?.let(::utcMillisToIsoDate).orEmpty()
                        val endIso = pickerState.selectedEndDateMillis?.let(::utcMillisToIsoDate) ?: startIso
                        draftFrom = startIso
                        draftTo = endIso
                        onDateRangeChange(startIso, endIso)
                        showDateRangeDialog = false
                    },
                ) {
                    Text("Apply", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) {
                    Text("Cancel", color = c.muted)
                }
            },
            colors = DatePickerDefaults.colors(containerColor = c.surface),
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        text = "Select date range",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp),
                    )
                },
                colors = DatePickerDefaults.colors(
                    containerColor = c.surface,
                    titleContentColor = c.ink,
                    headlineContentColor = c.ink,
                    weekdayContentColor = c.muted,
                    subheadContentColor = c.muted,
                    dayContentColor = c.ink,
                    selectedDayContainerColor = c.accent,
                    selectedDayContentColor = Color.White,
                    todayContentColor = c.accent,
                    todayDateBorderColor = c.accent,
                    dayInSelectionRangeContainerColor = c.accentSoft,
                    dayInSelectionRangeContentColor = c.accentInk,
                ),
            )
        }
    }

    if (showEmptyTrashConfirm) {
        val shownCount = if (trashTotalCount > 0) trashTotalCount else totalCount
        val summary = if (shownCount > 0) {
            "$shownCount ${if (shownCount == 1) "item" else "items"}" +
                if (trashSizeBytes > 0L) " (${FormatUtils.formatBytes(trashSizeBytes)})" else ""
        } else {
            "all trashed photos and videos"
        }
        PiksConfirmDialog(
            title = "Empty Trash?",
            description = "Permanently remove $summary from storage? This cannot be undone.",
            confirmLabel = "Empty Trash",
            danger = true,
            onConfirm = {
                showEmptyTrashConfirm = false
                onEmptyTrash()
            },
            onDismiss = { showEmptyTrashConfirm = false },
        )
    }

    if (showBulkPermanentConfirm) {
        PiksConfirmDialog(
            title = "Permanently delete ${selectedIds.size} items?",
            description = "These files will be permanently erased from storage and cannot be recovered.",
            confirmLabel = "Delete forever",
            danger = true,
            onConfirm = {
                showBulkPermanentConfirm = false
                onBulkAction("delete_permanent")
            },
            onDismiss = { showBulkPermanentConfirm = false },
        )
    }

    if (showLeaveSharedConfirm && album != null && album.isSharedWithMe) {
        PiksConfirmDialog(
            title = "Leave \"${album.name}\"?",
            description = "You will no longer see this shared album. Any photos you uploaded remain in your own library.",
            confirmLabel = "Leave album",
            danger = true,
            onConfirm = {
                showLeaveSharedConfirm = false
                onLeaveSharedAlbum(album.id)
            },
            onDismiss = { showLeaveSharedConfirm = false },
        )
    }

    if (showDeleteAlbumConfirm && album != null && !album.isSharedWithMe) {
        PiksConfirmDialog(
            title = "Delete \"${album.name}\"?",
            description = "Photos and videos inside this album will remain safely in your library.",
            confirmLabel = "Delete",
            danger = true,
            onConfirm = {
                showDeleteAlbumConfirm = false
                onDeleteAlbum(album.id)
                onBackFromAlbum()
            },
            onDismiss = { showDeleteAlbumConfirm = false },
        )
    }
}

@Composable
private fun BulkDockActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = c.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StickyDateHeaderOverlay(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    headerSlotOffset: Int,
    timelineRows: List<TimelineRowItem>,
    rowDayHeaders: List<TimelineRowItem.DayHeader?>,
    selectedIds: Set<String> = emptySet(),
    onToggleSelectDay: (itemIds: List<String>, allSelected: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    if (timelineRows.isEmpty() || rowDayHeaders.isEmpty()) return
    val c = PiksThemeColors.current
    val density = LocalDensity.current
    val stickyHeightPx = remember(density) { with(density) { 40.dp.toPx() } }

    val stickyState by remember(gridState, headerSlotOffset, timelineRows, rowDayHeaders, stickyHeightPx) {
        derivedStateOf {
            val firstIdx = gridState.firstVisibleItemIndex
            val firstOffset = gridState.firstVisibleItemScrollOffset
            if (firstIdx < headerSlotOffset) {
                null
            } else if (firstIdx == headerSlotOffset && firstOffset <= 4) {
                null
            } else {
                val rowIdx = (firstIdx - headerSlotOffset).coerceIn(0, rowDayHeaders.lastIndex)
                val activeHeader = rowDayHeaders[rowIdx] ?: return@derivedStateOf null
                // Smoothly push outgoing sticky date header upward when the next DayHeader approaches
                var pushY = 0f
                for (info in gridState.layoutInfo.visibleItemsInfo) {
                    val rIdx = info.index - headerSlotOffset
                    if (rIdx > rowIdx && rIdx in timelineRows.indices && timelineRows[rIdx] is TimelineRowItem.DayHeader) {
                        val topY = info.offset.y.toFloat()
                        if (topY in 0f..stickyHeightPx) {
                            pushY = topY - stickyHeightPx
                        }
                        break
                    }
                }
                Pair(activeHeader, pushY)
            }
        }
    }

    val stateVal = stickyState ?: return
    val (header, pushY) = stateVal
    val selectionMode = selectedIds.isNotEmpty()
    val allDaySelected = header.itemIds.isNotEmpty() && header.itemIds.all { it in selectedIds }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = pushY }
            .background(c.canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = header.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${header.count}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            allDaySelected -> c.accent
                            selectionMode -> c.surfaceSubtle
                            else -> Color.Transparent
                        },
                    )
                    .border(
                        width = 1.5.dp,
                        color = when {
                            allDaySelected -> c.accent
                            selectionMode -> c.borderStrong
                            else -> c.border
                        },
                        shape = CircleShape,
                    )
                    .clickable { onToggleSelectDay(header.itemIds, allDaySelected) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = if (allDaySelected) "Deselect day" else "Select all in day",
                    tint = if (allDaySelected) Color.White else c.subtle.copy(alpha = if (selectionMode) 0.7f else 0.45f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(c.border),
        )
    }
}

@Composable
private fun TimelineScrubberOverlay(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    monthAnchors: List<TimelineMonthAnchor>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (monthAnchors.size < 2 || !enabled) return
    val c = PiksThemeColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var scrubbingLabel by remember { mutableStateOf<String?>(null) }
    var lastScrubMonthIdx by remember { mutableStateOf(-1) }
    var scrubberHeightPx by remember { mutableFloatStateOf(1f) }
    val showScrubber by remember {
        derivedStateOf { gridState.isScrollInProgress || scrubbingLabel != null }
    }
    val activeMonthIndex by remember(monthAnchors) {
        derivedStateOf {
            val firstVisible = gridState.firstVisibleItemIndex
            monthAnchors.indexOfLast { it.gridIndex <= firstVisible }.coerceAtLeast(0)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            visible = showScrubber,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.padding(end = 3.dp, top = 76.dp, bottom = 36.dp),
        ) {
            val visibleAnchors = remember(monthAnchors) {
                if (monthAnchors.size <= 14) {
                    monthAnchors
                } else {
                    val step = (monthAnchors.size.toFloat() / 14f)
                    List(14) { i -> monthAnchors[(i * step).toInt().coerceAtMost(monthAnchors.lastIndex)] }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.62f)
                    .onSizeChanged { scrubberHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                    .pointerInput(monthAnchors) {
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val idx = ((offset.y / scrubberHeightPx) * monthAnchors.size)
                                    .toInt()
                                    .coerceIn(0, monthAnchors.lastIndex)
                                lastScrubMonthIdx = idx
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                val target = monthAnchors[idx]
                                scrubbingLabel = target.fullLabel
                                scope.launch { gridState.scrollToItem(target.gridIndex) }
                            },
                            onVerticalDrag = { change, _ ->
                                val idx = ((change.position.y / scrubberHeightPx) * monthAnchors.size)
                                    .toInt()
                                    .coerceIn(0, monthAnchors.lastIndex)
                                if (idx != lastScrubMonthIdx) {
                                    lastScrubMonthIdx = idx
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                val target = monthAnchors[idx]
                                scrubbingLabel = target.fullLabel
                                scope.launch { gridState.scrollToItem(target.gridIndex) }
                            },
                            onDragEnd = {
                                scrubbingLabel = null
                                lastScrubMonthIdx = -1
                            },
                            onDragCancel = {
                                scrubbingLabel = null
                                lastScrubMonthIdx = -1
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.surface.copy(alpha = 0.88f))
                        .border(1.dp, c.border, RoundedCornerShape(999.dp))
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    visibleAnchors.forEach { anchor ->
                        val isCurrent = activeMonthIndex in monthAnchors.indices &&
                            monthAnchors[activeMonthIndex].ym == anchor.ym
                        Text(
                            text = anchor.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (isCurrent) c.accent else c.subtle,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    scope.launch { gridState.animateScrollToItem(anchor.gridIndex) }
                                }
                                .padding(horizontal = 3.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        scrubbingLabel?.let { label ->
            Box(
                modifier = Modifier
                    .padding(end = 52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accent)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun MediaGridTile(
    item: MediaItem,
    vaultUnlocked: Boolean,
    shareKeyVersion: Long = 0L,
    selected: Boolean,
    selectionMode: Boolean,
    showAlbumBadge: Boolean,
    roundedCorners: Boolean,
    tileAspect: Float,
    gridColumns: Int,
    targetTilePx: Int,
    trashDaysLeft: Int? = null,
    placeholderPainter: ColorPainter,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val isLocked = item.isEncrypted && !vaultUnlocked
    val inAlbum = !isLocked && showAlbumBadge && !item.albumIds.isNullOrEmpty()
    val cornerShape = when {
        selected -> RoundedCornerShape(10.dp)
        roundedCorners -> RoundedCornerShape(10.dp)
        else -> null
    }

    val scaleMod = if (selectionMode || selected) {
        val tileScale by animateFloatAsState(
            targetValue = if (selected) 0.92f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "tileSelectScale",
        )
        Modifier.graphicsLayer {
            scaleX = tileScale
            scaleY = tileScale
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(tileAspect)
            .then(scaleMod)
            .then(if (cornerShape != null) Modifier.clip(cornerShape) else Modifier)
            .then(
                if (selected) {
                    Modifier.border(2.5.dp, c.accent, RoundedCornerShape(10.dp))
                } else {
                    Modifier
                },
            )
            .background(c.surfaceSubtle)
            .clickable(onClick = onClick),
    ) {
        if (isLocked) {
            // Locked zero-knowledge vault tile — show ONLY the centered lock icon (no badges or overlays)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.surfaceRaised),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Locked encrypted item",
                    tint = c.warning,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            val targetTileHeightPx = if (tileAspect < 1f) (targetTilePx / tileAspect).toInt() else targetTilePx
            val imageRequest = remember(item.id, item.hasThumb, vaultUnlocked, shareKeyVersion, targetTilePx, targetTileHeightPx) {
                ImageRequest.Builder(context)
                    .data(PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked, shareKeyVersion = shareKeyVersion))
                    .size(targetTilePx, targetTileHeightPx)
                    .precision(Precision.INEXACT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = item.filename ?: "Media item",
                imageLoader = imageLoader,
                placeholder = placeholderPainter,
                error = placeholderPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Subtle bottom scrim for badges (hidden when locked)
        if (!isLocked && item.isVideo) {
            val compactDuration = gridColumns >= 4
            val ultraCompact = gridColumns >= 5
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (compactDuration) 22.dp else 28.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))),
                    ),
            )
            Row(
                modifier = Modifier
                    .align(if (compactDuration) Alignment.BottomCenter else Alignment.BottomEnd)
                    .padding(
                        start = if (ultraCompact) 2.dp else if (compactDuration) 3.dp else 5.dp,
                        end = if (ultraCompact) 2.dp else if (compactDuration) 3.dp else 5.dp,
                        bottom = if (ultraCompact) 3.dp else if (compactDuration) 4.dp else 5.dp,
                    )
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(
                        horizontal = if (ultraCompact) 4.dp else if (compactDuration) 4.5.dp else 5.dp,
                        vertical = if (compactDuration) 1.5.dp else 2.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactDuration) 1.5.dp else 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (ultraCompact) 9.dp else if (compactDuration) 10.dp else 12.dp),
                )
                Text(
                    text = FormatUtils.formatDuration(item.durationSec),
                    style = when {
                        ultraCompact -> MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp)
                        compactDuration -> MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp)
                        else -> MaterialTheme.typography.labelSmall
                    },
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        // Subtle translucent white top-left overlays (encrypted shield + album membership, hidden when locked)
        val showShield = !isLocked && item.isEncrypted && vaultUnlocked
        if (showShield || inAlbum) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showShield) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Zero-knowledge encrypted",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                if (inAlbum) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoAlbum,
                            contentDescription = "In album",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }

        // Trash retention countdown pill (hidden when locked)
        if (!isLocked && trashDaysLeft != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 5.dp, bottom = 5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (trashDaysLeft <= 3) c.danger.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.6f),
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (trashDaysLeft <= 0) "<1d left" else "${trashDaysLeft}d left",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // Favorite heart badge (hidden when locked)
        if (!isLocked && item.isFavorite && !selectionMode) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favorite",
                tint = Color(0xFFFF4D6D),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(16.dp),
            )
        }

        // Selection indicator
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color.Black.copy(alpha = 0.35f))
                    .border(1.5.dp, if (selected) c.accent else Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = c.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoriesCarouselSection(
    memories: List<MemoryYearGroup>,
    vaultUnlocked: Boolean,
    imageLoader: ImageLoader,
    onOpenMemory: (MemoryYearGroup) -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val placeholder = remember(c.surfaceSubtle) { ColorPainter(c.surfaceSubtle) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "On This Day",
            style = MaterialTheme.typography.titleSmall,
            color = c.ink,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            lazyRowItems(memories, key = { it.year }) { group ->
                val cover = group.items.firstOrNull() ?: return@lazyRowItems
                val canPreview = !cover.isEncrypted || vaultUnlocked
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(188.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceRaised)
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        .clickable { onOpenMemory(group) },
                ) {
                    if (canPreview) {
                        val req = remember(cover.id, vaultUnlocked) {
                            ImageRequest.Builder(context)
                                .data(PiksImageRequest(item = cover, fullSize = false, vaultUnlocked = vaultUnlocked))
                                .size(420, 480)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = MemoriesHelper.formatYearsAgo(group.yearsAgo),
                            imageLoader = imageLoader,
                            placeholder = placeholder,
                            error = placeholder,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Locked memory",
                                tint = c.warning,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    // Calm bottom gradient scrim for typography legibility
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(84.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                ),
                            ),
                    )

                    // Item count pill top-right
                    if (group.items.size > 1) {
                        Text(
                            text = "${group.items.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = MemoriesHelper.formatYearsAgo(group.yearsAgo),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = group.year.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GallerySkeletonShimmer(
    columns: Int,
    tileGap: androidx.compose.ui.unit.Dp = 10.dp,
    roundedCorners: Boolean = true,
    tileAspect: Float = 1f,
) {
    val c = PiksThemeColors.current
    val transition = rememberInfiniteTransition(label = "gallerySkeleton")
    val shimmerOffset by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )
    val baseColor = c.surfaceSubtle
    val highlightColor = if (c.isDark) c.surfaceRaised else Color.White.copy(alpha = 0.72f)
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shimmerOffset, 0f),
        end = Offset(shimmerOffset + 320f, 320f),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(tileGap),
    ) {
        repeat(2) { sectionIdx ->
            Box(
                modifier = Modifier
                    .padding(start = 8.dp, top = if (sectionIdx == 0) 6.dp else 18.dp, bottom = 6.dp)
                    .width(if (sectionIdx == 0) 116.dp else 148.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush),
            )
            val rowsInSection = if (sectionIdx == 0) 3 else 2
            repeat(rowsInSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(tileGap),
                ) {
                    repeat(columns) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(tileAspect)
                                .then(if (roundedCorners) Modifier.clip(RoundedCornerShape(10.dp)) else Modifier)
                                .background(shimmerBrush),
                        )
                    }
                }
            }
        }
    }
}

private fun parseIsoDateToUtcMillis(iso: String): Long? {
    val trimmed = iso.trim()
    if (trimmed.isEmpty()) return null
    return try {
        LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    } catch (_: Exception) {
        null
    }
}

private fun utcMillisToIsoDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

private fun formatDateRangeLabel(fromIso: String, toIso: String): String {
    val from = fromIso.trim().takeIf { it.isNotEmpty() }?.let {
        try {
            LocalDate.parse(it).format(dateDisplayFmt)
        } catch (_: Exception) {
            it
        }
    }
    val to = toIso.trim().takeIf { it.isNotEmpty() }?.let {
        try {
            LocalDate.parse(it).format(dateDisplayFmt)
        } catch (_: Exception) {
            it
        }
    }
    return when {
        from != null && to != null && from == to -> from
        from != null && to != null -> "$from – $to"
        from != null -> "From $from"
        to != null -> "Until $to"
        else -> "Any dates"
    }
}
