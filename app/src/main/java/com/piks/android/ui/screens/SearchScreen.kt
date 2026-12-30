package com.piks.android.ui.screens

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
import com.piks.android.media.PersonCluster
import com.piks.android.media.PiksImageRequest
import com.piks.android.media.SmartSearchUiState
import java.io.File
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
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
    namedPeople: List<PersonCluster> = emptyList(),
    matchingPeople: List<PersonCluster> = emptyList(),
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
    onSelectPerson: (PersonCluster) -> Unit = {},
    onOpenItem: (List<MediaItem>, Int) -> Unit,
) {
    val c = PiksThemeColors.current
    val focusManager = LocalFocusManager.current
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current
    val trimmed = searchQuery.trim()
    val hasActiveQuery = trimmed.isNotEmpty() || typeFilter != "all"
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
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp + topClearance,
                bottom = 24.dp + bottomClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Dedicated AI Search Input Bar
            item(span = { GridItemSpan(maxLineSpan) }, key = "search-input-bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(c.surface)
                        .border(1.2.dp, if (trimmed.isNotEmpty()) c.accent.copy(alpha = 0.65f) else c.borderStrong, RoundedCornerShape(23.dp))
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
            }

            if (!hasActiveQuery) {
                // Single-line Quick Filters (no wrapping; no redundant Encrypted filter)
                item(span = { GridItemSpan(maxLineSpan) }, key = "quick-filters") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SearchQuickChip(
                            label = "Photos",
                            icon = Icons.Outlined.Image,
                            tint = c.accent,
                            modifier = Modifier.weight(1f),
                        ) { onTypeFilterChange("photo") }
                        SearchQuickChip(
                            label = "Videos",
                            icon = Icons.Outlined.Videocam,
                            tint = c.accent,
                            modifier = Modifier.weight(1f),
                        ) { onTypeFilterChange("video") }
                        SearchQuickChip(
                            label = "Favorites",
                            icon = Icons.Outlined.FavoriteBorder,
                            tint = Color(0xFFF43F5E),
                            modifier = Modifier.weight(1f),
                        ) { onOpenFavorites() }
                    }
                }

                // Named People quick strip on Search Discovery Home (uses user's chosen cover photo!)
                if (namedPeople.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search-people-strip") {
                        Column(
                            modifier = Modifier.padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("People", style = MaterialTheme.typography.labelMedium, color = c.muted, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(namedPeople.take(15), key = { "sp_${it.id}" }) { person ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clickable {
                                                onSearchQueryChange(person.name)
                                                onSelectPerson(person)
                                            },
                                    ) {
                                        AsyncImage(
                                            model = File(person.cropPath),
                                            imageLoader = imageLoader,
                                            contentDescription = person.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, c.borderStrong, CircleShape),
                                        )
                                        Text(
                                            text = person.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact single-line horizontal AI suggestions strip
                if (smartSearchEnabled) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "ai-suggestions") {
                        Column(
                            modifier = Modifier.padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                                Text("Try Searching", style = MaterialTheme.typography.labelMedium, color = c.muted, fontWeight = FontWeight.SemiBold)
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(aiSuggestions, key = { "sug_${it.first}" }) { (label, icon) ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.surface)
                                            .border(1.dp, c.border, CircleShape)
                                            .clickable {
                                                onSearchQueryChange(label)
                                                onSubmitSearch()
                                            }
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink, fontWeight = FontWeight.Medium, maxLines = 1)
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SearchTypePill("All", typeFilter == "all") { onTypeFilterChange("all") }
                        SearchTypePill("Photos", typeFilter == "photo") { onTypeFilterChange("photo") }
                        SearchTypePill("Videos", typeFilter == "video") { onTypeFilterChange("video") }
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

                if (matchingPeople.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "matching-people") {
                        Column(
                            modifier = Modifier.padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("People", style = MaterialTheme.typography.labelLarge, color = c.muted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(matchingPeople, key = { "mp_${it.id}" }) { person ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(c.surface)
                                            .border(1.dp, c.border, CircleShape)
                                            .clickable { onSelectPerson(person) }
                                            .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AsyncImage(
                                            model = File(person.cropPath),
                                            imageLoader = imageLoader,
                                            contentDescription = person.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, c.borderStrong, CircleShape),
                                        )
                                        Column {
                                            Text(person.name, style = MaterialTheme.typography.bodySmall, color = c.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text("${person.photoCount} photos", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                        }
                                    }
                                }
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
private fun SearchQuickChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(c.surface)
            .border(1.dp, c.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.ink,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
