package com.piks.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.MediaItem
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.prefs.AlbumSortMode
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.media.PiksAlbumCoverRequest
import com.piks.android.media.PiksImageRequest
import com.piks.android.viewmodel.SmartAlbumKind
import kotlinx.coroutines.launch
import com.piks.android.ui.components.EmptyStateArtwork
import com.piks.android.ui.components.EmptyStateKind
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksControlHeight
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.components.PiksAdaptiveGridCells
import com.piks.android.ui.components.effectiveGridColumns
import com.piks.android.ui.components.piksBubbleReveal
import com.piks.android.ui.theme.PiksThemeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    albums: List<AlbumSummary>,
    sharedAlbums: List<AlbumSummary> = emptyList(),
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    sortMode: AlbumSortMode = AlbumSortMode.RECENT,
    onSortModeChange: (AlbumSortMode) -> Unit = {},
    albumGridColumns: Int = 3,
    roundedGridCorners: Boolean = true,
    onAlbumGridColumnsChange: (Int) -> Unit = {},
    vaultStatus: VaultStatus,
    shareKeyVersion: Long = 0L,
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, avatarUpdatedAt: String?) -> String? = { _, _ -> null },
    onLoadLibraryMedia: suspend (cursor: String?) -> Pair<List<MediaItem>, String?> = { emptyList<MediaItem>() to null },
    onOpenAlbum: (String) -> Unit,
    onCreateAlbum: (name: String, description: String, mediaIds: List<String>) -> Unit,
    onRenameAlbum: (id: String, name: String, description: String) -> Unit,
    onDeleteAlbum: (String) -> Unit,
    onShareAlbum: (AlbumSummary) -> Unit = {},
    onLeaveSharedAlbum: (String) -> Unit = {},
    recentlyUploadedCover: MediaItem? = null,
    recentlyUploadedCount: Int = 0,
    favoritesCover: MediaItem? = null,
    favoritesCount: Int = 0,
    onOpenSmartAlbum: (SmartAlbumKind) -> Unit = {},
    deviceFolders: List<DeviceMediaFolder> = emptyList(),
    deviceFolderItemIds: Map<String, Set<Long>> = emptyMap(),
    savedBackupFolders: List<BackupFolderEntity> = emptyList(),
    backedUpIds: Set<Long> = emptySet(),
    onRefreshDeviceFolders: () -> Unit = {},
    onOpenDeviceFolder: (DeviceMediaFolder) -> Unit = {},
    onToggleDeviceFolderAutoSync: (DeviceMediaFolder, Boolean) -> Unit = { _, _ -> },
    onSyncDeviceFolderNow: (DeviceMediaFolder) -> Unit = {},
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var deletingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var leavingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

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
        if (hasMediaPermission && deviceFolders.isEmpty()) {
            onRefreshDeviceFolders()
        }
    }
    val enabledBucketIds = remember(savedBackupFolders) {
        savedBackupFolders.filter { it.enabled }.map { it.bucketId }.toSet()
    }

    val sortedAlbums = remember(albums, sortMode) {
        when (sortMode) {
            AlbumSortMode.NAME_ASC -> albums.sortedBy { it.name.lowercase() }
            AlbumSortMode.MOST_ITEMS -> albums.sortedWith(
                compareByDescending<AlbumSummary> { it.itemCount }.thenBy { it.name.lowercase() },
            )
            AlbumSortMode.RECENT -> albums.sortedByDescending { it.updatedAt.ifBlank { it.createdAt } }
        }
    }

    val sortedSharedAlbums = remember(sharedAlbums, sortMode) {
        when (sortMode) {
            AlbumSortMode.NAME_ASC -> sharedAlbums.sortedBy { it.name.lowercase() }
            AlbumSortMode.MOST_ITEMS -> sharedAlbums.sortedWith(
                compareByDescending<AlbumSummary> { it.itemCount }.thenBy { it.name.lowercase() },
            )
            AlbumSortMode.RECENT -> sharedAlbums.sortedByDescending { it.updatedAt.ifBlank { it.createdAt } }
        }
    }

    val albumGridState = rememberLazyGridState()
    val effectiveAlbumCols = effectiveGridColumns(albumGridColumns.coerceIn(1, 4))
    val gridGap = if (albumGridColumns >= 3) 8.dp else 12.dp
    val cardShape = if (roundedGridCorners) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp)
    val albumRevealKey = remember(sortMode, albumGridColumns) { "albums_${sortMode.name}_$albumGridColumns" }

    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current
    val refreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = refreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topClearance),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            state = albumGridState,
            columns = PiksAdaptiveGridCells(baseColumns = albumGridColumns.coerceIn(1, 4)),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 14.dp + topClearance,
                bottom = 14.dp + bottomClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(gridGap),
            verticalArrangement = Arrangement.spacedBy(gridGap),
            modifier = Modifier.fillMaxSize(),
        ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Albums", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                    val subtitle = buildString {
                        append("${albums.size} ${if (albums.size == 1) "album" else "albums"}")
                        if (sharedAlbums.isNotEmpty()) {
                            append(" · ${sharedAlbums.size} shared")
                        }
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (albums.size + sharedAlbums.size > 1) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Sort albums",
                                    tint = c.muted,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = when (sortMode) {
                                        AlbumSortMode.RECENT -> "Recent"
                                        AlbumSortMode.NAME_ASC -> "A–Z"
                                        AlbumSortMode.MOST_ITEMS -> "Items"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.ink,
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                            ) {
                                AlbumSortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = mode.label,
                                                fontWeight = if (mode == sortMode) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (mode == sortMode) c.accent else c.ink,
                                            )
                                        },
                                        trailingIcon = if (mode == sortMode) {
                                            { Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp)) }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            sortMenuExpanded = false
                                            onSortModeChange(mode)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (albums.size + sharedAlbums.size > 0) {
                        val currentBase = albumGridColumns.coerceIn(1, 4)
                        val colIcon = when (currentBase) {
                            4 -> Icons.Outlined.Apps
                            3 -> Icons.Outlined.GridView
                            2 -> Icons.Outlined.Window
                            else -> Icons.Outlined.ViewAgenda
                        }
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    val next = when (currentBase) {
                                        4 -> 3
                                        3 -> 2
                                        2 -> 1
                                        else -> 4
                                    }
                                    onAlbumGridColumnsChange(next)
                                }
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = colIcon,
                                contentDescription = "Cycle album grid columns ($effectiveAlbumCols)",
                                tint = c.muted,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "$effectiveAlbumCols",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.ink,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.accent)
                            .clickable { showCreateDialog = true }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "New Album",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Smart Cloud Albums: Recently Uploaded & Favorites (exact same 4:3 card style + bubble-reveal animation)
        item(key = "smart_recently_uploaded") {
            SmartCloudAlbumCard(
                title = "Recently Uploaded",
                itemCount = recentlyUploadedCount,
                coverItem = recentlyUploadedCover,
                fallbackIcon = Icons.Outlined.Schedule,
                badgeTint = c.accent,
                vaultUnlocked = vaultUnlocked,
                shareKeyVersion = shareKeyVersion,
                imageLoader = imageLoader,
                cardShape = cardShape,
                modifier = Modifier.piksBubbleReveal(
                    itemKey = "smart_recently_uploaded",
                    revealKey = albumRevealKey,
                    staggerIndex = 0,
                    isScrolling = { albumGridState.isScrollInProgress },
                ),
                onClick = { onOpenSmartAlbum(SmartAlbumKind.RECENTLY_UPLOADED) },
            )
        }
        item(key = "smart_favorites") {
            SmartCloudAlbumCard(
                title = "Favorites",
                itemCount = favoritesCount,
                coverItem = favoritesCover,
                fallbackIcon = Icons.Filled.Favorite,
                badgeTint = Color(0xFFF43F5E),
                vaultUnlocked = vaultUnlocked,
                shareKeyVersion = shareKeyVersion,
                imageLoader = imageLoader,
                cardShape = cardShape,
                modifier = Modifier.piksBubbleReveal(
                    itemKey = "smart_favorites",
                    revealKey = albumRevealKey,
                    staggerIndex = 1,
                    isScrolling = { albumGridState.isScrollInProgress },
                ),
                onClick = { onOpenSmartAlbum(SmartAlbumKind.FAVORITES) },
            )
        }

        if (albums.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "your-albums-header") {
                Text(
                    text = "Your Albums",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
        }

        if (albums.isEmpty() && sharedAlbums.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "no-custom-albums") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Collections,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("No custom albums yet", style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text(
                            "Tap New Album to group trips, events, or shared collections.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(sortedAlbums, key = { _, it -> it.id }) { index, album ->
                var menuExpanded by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .piksBubbleReveal(
                            itemKey = album.id,
                            revealKey = albumRevealKey,
                            staggerIndex = if (index < 10) index else 0,
                            isScrolling = { albumGridState.isScrollInProgress },
                        )
                        .clip(cardShape)
                        .background(c.surface)
                        .border(1.dp, c.border, cardShape)
                        .clickable { onOpenAlbum(album.id) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(c.surfaceSubtle),
                        contentAlignment = Alignment.Center,
                    ) {
                        val coverId = album.coverMediaId
                        if (coverId == null) {
                            Icon(
                                imageVector = Icons.Outlined.Collections,
                                contentDescription = null,
                                tint = c.subtle,
                                modifier = Modifier.size(32.dp),
                            )
                        } else if (album.coverIsEncrypted && !vaultUnlocked) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Locked cover",
                                tint = c.warning,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            AsyncImage(
                                model = PiksAlbumCoverRequest(coverId, album.coverIsEncrypted, vaultUnlocked, shareKeyVersion),
                                contentDescription = album.name,
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (album.isShared) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = if (album.hasPublicLink) Icons.Outlined.Public else Icons.Outlined.People,
                                    contentDescription = "Shared",
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = "Shared",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = androidx.compose.ui.graphics.Color.White,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${album.itemCount} ${if (album.itemCount == 1) "item" else "items"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Album options",
                                    tint = c.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onShareAlbum(album)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        editingAlbum = album
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = c.danger) },
                                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.danger) },
                                    onClick = {
                                        menuExpanded = false
                                        deletingAlbum = album
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (sortedSharedAlbums.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "shared-albums-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.People,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Shared with me (${sortedSharedAlbums.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                    }
                }

                itemsIndexed(sortedSharedAlbums, key = { _, it -> "shared-${it.id}" }) { index, album ->
                    var menuExpanded by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .piksBubbleReveal(
                                itemKey = "shared-${album.id}",
                                revealKey = albumRevealKey,
                                staggerIndex = if (index < 8) index else 0,
                                isScrolling = { albumGridState.isScrollInProgress },
                            )
                            .clip(cardShape)
                            .background(c.surface)
                            .border(1.dp, c.border, cardShape)
                            .clickable { onOpenAlbum(album.id) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .background(c.surfaceSubtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            val coverId = album.coverMediaId
                            if (coverId == null) {
                                Icon(
                                    imageVector = Icons.Outlined.Collections,
                                    contentDescription = null,
                                    tint = c.subtle,
                                    modifier = Modifier.size(32.dp),
                                )
                            } else if (album.coverIsEncrypted && !vaultUnlocked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Locked cover",
                                    tint = c.warning,
                                    modifier = Modifier.size(28.dp),
                                )
                            } else {
                                AsyncImage(
                                    model = PiksAlbumCoverRequest(coverId, album.coverIsEncrypted, vaultUnlocked, shareKeyVersion),
                                    contentDescription = album.name,
                                    imageLoader = imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (album.canUpload) "Can upload" else "View only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = androidx.compose.ui.graphics.Color.White,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ownerName = album.ownerDisplayName ?: album.ownerUsername ?: "Owner"
                            val ownerAvatar = album.ownerId?.takeIf { it.isNotBlank() }?.let { uid ->
                                avatarUrlFor(uid, album.ownerAvatarUpdatedAt)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .border(0.8.dp, c.borderStrong, CircleShape),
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
                                    Text(
                                        text = "$ownerName · ${album.itemCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "Shared album options",
                                        tint = c.muted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Leave album", color = c.danger) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.danger) },
                                        onClick = {
                                            menuExpanded = false
                                            leavingAlbum = album
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Device Folders section (unified 4:3 album cards matching Piks Cloud albums)
        item(span = { GridItemSpan(maxLineSpan) }, key = "device-folders-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "On Device Folders",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    modifier = Modifier.weight(1f),
                )
                if (hasMediaPermission && deviceFolders.isNotEmpty()) {
                    Text(
                        text = "${deviceFolders.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.subtle,
                    )
                }
            }
        }

        if (!hasMediaPermission) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "device-folders-perm") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow photo access", style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text(
                            "Browse local device folders & sync them to Piks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    PiksPrimaryButton(
                        text = "Allow",
                        onClick = { permissionLauncher.launch(requiredPermissions) },
                    )
                }
            }
        } else {
            itemsIndexed(deviceFolders, key = { _, f -> "dev_${f.bucketId}" }) { devIdx, folder ->
                val isAutoSynced = folder.bucketId in enabledBucketIds
                val ids = deviceFolderItemIds[folder.bucketId].orEmpty()
                val syncedCount = remember(ids, backedUpIds) { ids.count { it in backedUpIds } }
                val allSynced = folder.itemCount > 0 && syncedCount >= folder.itemCount
                val isFavFolder = folder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID
                var folderMenuOpen by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .piksBubbleReveal(
                            itemKey = "dev_${folder.bucketId}",
                            revealKey = albumRevealKey,
                            staggerIndex = if (devIdx < 10) devIdx else 0,
                            isScrolling = { albumGridState.isScrollInProgress },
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

                        // Cloud Sync status badge (top-left)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    when {
                                        allSynced -> Color(0xCC0D9488)
                                        isAutoSynced || syncedCount > 0 -> c.accent.copy(alpha = 0.85f)
                                        else -> Color.Black.copy(alpha = 0.48f)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = when {
                                    allSynced -> Icons.Outlined.CloudDone
                                    isAutoSynced || syncedCount > 0 -> Icons.Outlined.CloudUpload
                                    else -> Icons.Outlined.CloudOff
                                },
                                contentDescription = if (allSynced) "Synced to Piks" else "On device",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                        }

                        if (isFavFolder) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = "Favorites",
                                    tint = Color(0xFFF43F5E),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    folder.itemCount == 0 -> "0 items"
                                    allSynced -> "${folder.itemCount} · Synced"
                                    syncedCount > 0 -> "$syncedCount/${folder.itemCount} synced"
                                    else -> "${folder.itemCount} ${if (folder.itemCount == 1) "item" else "items"}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (allSynced) c.success else c.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { folderMenuOpen = true },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Folder sync options",
                                    tint = c.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = folderMenuOpen,
                                onDismissRequest = { folderMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sync to Piks now") },
                                    leadingIcon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
                                    onClick = {
                                        folderMenuOpen = false
                                        onSyncDeviceFolderNow(folder)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isAutoSynced) "Turn off Auto-sync" else "Turn on Auto-sync") },
                                    leadingIcon = {
                                        Icon(
                                            if (isAutoSynced) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        folderMenuOpen = false
                                        onToggleDeviceFolderAutoSync(folder, !isAutoSynced)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    leavingAlbum?.let { album ->
        PiksConfirmDialog(
            title = "Leave \"${album.name}\"?",
            description = "You will no longer see this shared album. Any photos you uploaded stay in your own library.",
            confirmLabel = "Leave",
            danger = true,
            onConfirm = {
                leavingAlbum = null
                onLeaveSharedAlbum(album.id)
            },
            onDismiss = { leavingAlbum = null },
        )
    }

    if (showCreateDialog) {
        CreateAlbumSheet(
            vaultUnlocked = vaultUnlocked,
            shareKeyVersion = shareKeyVersion,
            imageLoader = imageLoader,
            onLoadLibraryMedia = onLoadLibraryMedia,
            onConfirm = { name, desc, mediaIds ->
                showCreateDialog = false
                onCreateAlbum(name, desc, mediaIds)
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    editingAlbum?.let { album ->
        AlbumFormDialog(
            title = "Edit Album",
            confirmLabel = "Save",
            initialName = album.name,
            initialDescription = album.description,
            onConfirm = { name, desc ->
                editingAlbum = null
                onRenameAlbum(album.id, name, desc)
            },
            onDismiss = { editingAlbum = null },
        )
    }

    deletingAlbum?.let { album ->
        PiksConfirmDialog(
            title = "Delete \"${album.name}\"?",
            description = "Photos and videos inside this album will remain safely in your library.",
            confirmLabel = "Delete Album",
            danger = true,
            onConfirm = {
                deletingAlbum = null
                onDeleteAlbum(album.id)
            },
            onDismiss = { deletingAlbum = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAlbumSheet(
    vaultUnlocked: Boolean,
    shareKeyVersion: Long,
    imageLoader: ImageLoader,
    onLoadLibraryMedia: suspend (cursor: String?) -> Pair<List<MediaItem>, String?>,
    onConfirm: (name: String, description: String, mediaIds: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var libraryItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var loadingMedia by remember { mutableStateOf(true) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun loadMore(reset: Boolean) {
        scope.launch {
            val cursor = if (reset) null else nextCursor
            if (!reset && cursor == null) return@launch
            loadingMedia = true
            val (fetched, next) = onLoadLibraryMedia(cursor)
            libraryItems = if (reset) {
                fetched
            } else {
                val existing = libraryItems.map { it.id }.toSet()
                libraryItems + fetched.filterNot { it.id in existing }
            }
            nextCursor = next
            loadingMedia = false
        }
    }

    LaunchedEffect(Unit) {
        loadMore(reset = true)
    }

    val cleanName = name.trim()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("New Album", style = MaterialTheme.typography.titleLarge, color = c.ink)
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = c.muted)
                }
            }

            PiksTextField(
                value = name,
                onValueChange = { name = it },
                label = "Album title",
                placeholder = "Summer Trip 2026",
            )
            PiksTextField(
                value = description,
                onValueChange = { description = it },
                label = "Description (optional)",
                placeholder = "Notes about this collection",
            )

            HorizontalDivider(color = c.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Photos & Videos (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink,
                    )
                    Text(
                        text = if (selectedIds.isEmpty()) {
                            "Skip to create an empty album, or tap items below."
                        } else {
                            "${selectedIds.size} ${if (selectedIds.size == 1) "item" else "items"} selected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedIds.isEmpty()) c.muted else c.accent,
                    )
                }
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = { selectedIds = emptySet() }) {
                        Text("Clear", color = c.accent)
                    }
                }
            }

            if (loadingMedia && libraryItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = c.accent)
                }
            } else if (libraryItems.isEmpty()) {
                Text(
                    text = "No photos or videos in your Piks library yet. You can create an empty album now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                ) {
                    itemsIndexed(libraryItems, key = { _, it -> it.id }) { idx, item ->
                        val isSelected = item.id in selectedIds
                        val isLocked = item.isEncrypted && !vaultUnlocked
                        if (idx == libraryItems.lastIndex && nextCursor != null && !loadingMedia) {
                            LaunchedEffect(nextCursor) { loadMore(reset = false) }
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.5.dp, c.accent, RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Locked encrypted item",
                                    tint = c.warning,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(
                                            PiksImageRequest(
                                                item = item,
                                                fullSize = false,
                                                vaultUnlocked = vaultUnlocked,
                                                shareKeyVersion = shareKeyVersion,
                                            ),
                                        )
                                        .size(220, 220)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .build(),
                                    contentDescription = item.filename ?: "Media item",
                                    imageLoader = imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (item.isVideo && !isLocked) {
                                Text(
                                    text = FormatUtils.formatDuration(item.durationSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.35f))
                                    .border(1.5.dp, if (isSelected) c.accent else Color.White, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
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
                    if (loadingMedia) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = c.accent)
                            }
                        }
                    }
                }
            }

            PiksPrimaryButton(
                text = if (selectedIds.isEmpty()) "Create Album" else "Create Album (${selectedIds.size})",
                enabled = cleanName.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = { onConfirm(cleanName, description.trim(), selectedIds.toList()) },
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SmartCloudAlbumCard(
    title: String,
    itemCount: Int,
    coverItem: MediaItem?,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeTint: Color,
    vaultUnlocked: Boolean,
    shareKeyVersion: Long,
    imageLoader: ImageLoader,
    cardShape: RoundedCornerShape = RoundedCornerShape(10.dp),
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(c.surface)
            .border(1.dp, c.border, cardShape)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .background(c.surfaceSubtle),
            contentAlignment = Alignment.Center,
        ) {
            if (coverItem == null) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = badgeTint.copy(alpha = 0.75f),
                    modifier = Modifier.size(30.dp),
                )
            } else if (coverItem.isEncrypted && !vaultUnlocked) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Locked cover",
                    tint = c.warning,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                AsyncImage(
                    model = PiksAlbumCoverRequest(coverItem.id, coverItem.isEncrypted, vaultUnlocked, shareKeyVersion),
                    contentDescription = title,
                    imageLoader = imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$itemCount ${if (itemCount == 1) "item" else "items"}",
                style = MaterialTheme.typography.bodySmall,
                color = c.subtle,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AlbumFormDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialDescription: String,
    onConfirm: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PiksTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Album name",
                    placeholder = "Summer Trip 2026",
                )
                PiksTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Description (optional)",
                    placeholder = "Notes about this collection",
                    singleLine = false,
                )
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = confirmLabel,
                enabled = name.trim().isNotEmpty(),
                onClick = { onConfirm(name.trim(), description.trim()) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}

@Composable
fun AlbumPickerDialog(
    albums: List<AlbumSummary>,
    itemCount: Int,
    onSelectAlbum: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var newAlbumName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = {
            Text(
                text = "Add $itemCount ${if (itemCount == 1) "item" else "items"} to Album",
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (albums.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(minOf(240, albums.size * 52).dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(albums, key = { it.id }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.surfaceSubtle)
                                    .clickable { onSelectAlbum(album.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.ink,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${album.itemCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Or create new album",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.muted,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PiksTextField(
                            value = newAlbumName,
                            onValueChange = { newAlbumName = it },
                            placeholder = "Album name",
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val trimmed = newAlbumName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateAndAdd(trimmed)
                                }
                            },
                            modifier = Modifier
                                .size(PiksControlHeight)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.accent),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Create and add", tint = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.muted) }
        },
    )
}
