package com.piks.android.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.MediaItem
import com.piks.android.media.PiksImageRequest
import com.piks.android.media.SmartSearchUiState
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.effectiveGridColumns
import com.piks.android.ui.theme.PiksThemeColors

/**
 * Dedicated AI Search screen reachable from the detached right-most AI Search button
 * in the bottom bar. Renders discovery concepts & recent searches when idle, and a
 * crash-proof relevance-ranked media grid keyed by unique `item.id` when searching.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    searchQuery: String,
    items: List<MediaItem>,
    loading: Boolean,
    typeFilter: String,
    encFilter: String,
    roundedGridCorners: Boolean,
    vaultStatus: VaultStatus,
    smartSearchEnabled: Boolean,
    smartSearchUiState: SmartSearchUiState,
    smartSearchHitCount: Int,
    recentSearches: List<String>,
    topTags: List<String>,
    matchingAlbums: List<AlbumSummary>,
    imageLoader: ImageLoader,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onTypeFilterChange: (String) -> Unit,
    onEncFilterChange: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenItem: (List<MediaItem>, Int) -> Unit,
) {
    val c = PiksThemeColors.current
    val focusManager = LocalFocusManager.current
    val trimmed = searchQuery.trim()
    val hasActiveQuery = trimmed.isNotEmpty() || typeFilter != "all" || encFilter != "all"
    val cols = effectiveGridColumns(3)
    val tileRadius = if (roundedGridCorners) 8.dp else 0.dp

    val aiSuggestions = listOf(
        "Sunset" to Icons.Outlined.WbTwilight,
        "QR code" to Icons.Outlined.QrCode2,
        "Receipt" to Icons.AutoMirrored.Outlined.ReceiptLong,
        "Beach" to Icons.Outlined.BeachAccess,
        "Food" to Icons.Outlined.Restaurant,
        "Car" to Icons.Outlined.DirectionsCar,
        "Cat" to Icons.Outlined.Pets,
        "Document" to Icons.Outlined.Description,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        // Dedicated AI Search Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(c.surface)
                .border(1.2.dp, if (trimmed.isNotEmpty()) c.accent.copy(alpha = 0.65f) else c.borderStrong, RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(20.dp),
                )
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(9.dp),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search photos, text, QR, or concepts…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.subtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.ink),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            onSubmitSearch()
                            focusManager.clearFocus()
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Clear search",
                    tint = c.subtle,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onSearchQueryChange("") },
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!hasActiveQuery) {
                // Discovery Home
                item(span = { GridItemSpan(maxLineSpan) }, key = "ai-status-banner") {
                    AiSearchStatusBanner(
                        enabled = smartSearchEnabled,
                        uiState = smartSearchUiState,
                        onOpenSettings = onOpenSettings,
                    )
                }

                item(span = { GridItemSpan(maxLineSpan) }, key = "quick-filters") {
                    Column(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Quick Filters", style = MaterialTheme.typography.labelLarge, color = c.muted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SearchQuickChip("Photos", Icons.Outlined.Image, c.accent) { onTypeFilterChange("photo") }
                            SearchQuickChip("Videos", Icons.Outlined.Videocam, c.accent) { onTypeFilterChange("video") }
                            SearchQuickChip("Favorites", Icons.Outlined.FavoriteBorder, Color(0xFFF43F5E)) { onOpenFavorites() }
                            SearchQuickChip("Encrypted", Icons.Outlined.Lock, c.success) { onEncFilterChange("true") }
                        }
                    }
                }

                if (smartSearchEnabled) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "ai-suggestions") {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                                Text("Try Searching", style = MaterialTheme.typography.labelLarge, color = c.muted)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                aiSuggestions.forEach { (label, icon) ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(c.surface)
                                            .border(1.dp, c.border, RoundedCornerShape(11.dp))
                                            .clickable {
                                                onSearchQueryChange(label)
                                                onSubmitSearch()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                                        Text(label, style = MaterialTheme.typography.bodySmall, color = c.ink, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }

                if (recentSearches.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "recent-searches") {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Recent Searches", style = MaterialTheme.typography.labelLarge, color = c.muted)
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onClearRecentSearches)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surface)
                                    .border(1.dp, c.border, RoundedCornerShape(12.dp)),
                            ) {
                                recentSearches.forEachIndexed { idx, q ->
                                    if (idx > 0) HorizontalDivider(color = c.border)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSearchQueryChange(q)
                                                onSubmitSearch()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Outlined.History, contentDescription = null, tint = c.subtle, modifier = Modifier.size(17.dp))
                                        Text(q, style = MaterialTheme.typography.bodyMedium, color = c.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Remove",
                                            tint = c.subtle,
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clickable { onRemoveRecentSearch(q) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (topTags.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "top-tags") {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Top Tags", style = MaterialTheme.typography.labelLarge, color = c.muted)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                topTags.take(12).forEach { tag ->
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .clickable {
                                                onSearchQueryChange(tag)
                                                onSubmitSearch()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Text("#$tag", style = MaterialTheme.typography.labelMedium, color = c.accentInk, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Active Results View
                item(span = { GridItemSpan(maxLineSpan) }, key = "results-filter-row") {
                    FlowRow(
                        modifier = Modifier.padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SearchTypePill("All", typeFilter == "all") { onTypeFilterChange("all") }
                        SearchTypePill("Photos", typeFilter == "photo") { onTypeFilterChange("photo") }
                        SearchTypePill("Videos", typeFilter == "video") { onTypeFilterChange("video") }
                        if (encFilter != "all") {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.accentSoft)
                                    .clickable { onEncFilterChange("all") }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Encrypted", style = MaterialTheme.typography.labelMedium, color = c.accentInk, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Outlined.Close, contentDescription = null, tint = c.accentInk, modifier = Modifier.size(14.dp))
                            }
                        }
                        if (smartSearchHitCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.successSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.success, modifier = Modifier.size(13.dp))
                                Text("Smart · $smartSearchHitCount", style = MaterialTheme.typography.labelMedium, color = c.success, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (matchingAlbums.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "matching-albums") {
                        Column(
                            modifier = Modifier.padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Matching Albums", style = MaterialTheme.typography.labelLarge, color = c.muted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(matchingAlbums, key = { "match_alb_${it.id}" }) { alb ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.surface)
                                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                            .clickable {
                                                onSearchQueryChange("")
                                                onOpenAlbum(alb.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Outlined.Collections, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                                        Column {
                                            Text(alb.name, style = MaterialTheme.typography.bodySmall, color = c.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text("${alb.itemCount} items", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (loading && items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search-loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(10.dp))
                            Text("Searching your library…", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        }
                    }
                } else if (items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = null, tint = c.subtle, modifier = Modifier.size(38.dp))
                            Text("No matches found", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(
                                text = if (smartSearchEnabled) {
                                    "Try another word, concept, or check Settings → Smart Private Search to ensure your library is indexed."
                                } else {
                                    "Try searching by filename, camera, tag, or enable Smart Private Search in Settings."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "results-count") {
                        Text(
                            text = "${items.size} ${if (items.size == 1) "result" else "results"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.subtle,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    itemsIndexed(items, key = { _, item -> "search_item_${item.id}" }) { index, item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(tileRadius))
                                .background(c.surfaceSubtle)
                                .clickable { onOpenItem(items, index) },
                        ) {
                            if (item.isEncrypted && vaultStatus != VaultStatus.UNLOCKED) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.subtle, modifier = Modifier.size(22.dp))
                                }
                            } else {
                                AsyncImage(
                                    model = PiksImageRequest(item = item, fullSize = false),
                                    imageLoader = imageLoader,
                                    contentDescription = item.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (item.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    val dur = item.durationSec
                                    if (dur != null && dur > 0.0) {
                                        Text(
                                            text = FormatUtils.formatDuration(dur),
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
}

@Composable
private fun AiSearchStatusBanner(
    enabled: Boolean,
    uiState: SmartSearchUiState,
    onOpenSettings: () -> Unit,
) {
    val c = PiksThemeColors.current
    val pulse by rememberInfiniteTransition(label = "search_pulse").animateFloat(
        initialValue = 0.10f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        c.accentSoft.copy(alpha = if (enabled) 0.9f else 0.35f),
                        c.surface,
                    ),
                ),
            )
            .border(1.dp, if (enabled) c.accent.copy(alpha = 0.32f) else c.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(c.accent.copy(alpha = pulse)),
            contentAlignment = Alignment.Center,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = if (enabled) c.accent else c.muted, modifier = Modifier.size(22.dp))
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = if (enabled) c.accent else c.muted, modifier = Modifier.size(10.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (enabled) "Smart Private Search Ready" else "On-Device AI Search",
                style = MaterialTheme.typography.titleSmall,
                color = c.ink,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (enabled) {
                    if (uiState.indexingActive) {
                        "Indexing ${uiState.indexingCompleted}/${uiState.indexingTotal} items locally…"
                    } else {
                        "${uiState.vectorIndexedCount} AI vectors · 100% private on device"
                    }
                } else {
                    "Search by objects, scenes, QR codes & text inside photos. Enable in Settings."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 2,
            )
        }
        if (!enabled) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accent)
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Enable", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SearchQuickChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(c.surface)
            .border(1.dp, c.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SearchTypePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) c.accent else c.surface)
            .border(1.dp, if (active) Color.Transparent else c.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) Color.White else c.ink,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
