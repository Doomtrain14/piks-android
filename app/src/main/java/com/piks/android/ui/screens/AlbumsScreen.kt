package com.piks.android.ui.screens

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.prefs.AlbumSortMode
import com.piks.android.media.PiksAlbumCoverRequest
import com.piks.android.ui.components.EmptyStateArtwork
import com.piks.android.ui.components.EmptyStateKind
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksControlHeight
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksTextField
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
    vaultStatus: VaultStatus,
    shareKeyVersion: Long = 0L,
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, avatarUpdatedAt: String?) -> String? = { _, _ -> null },
    onOpenAlbum: (String) -> Unit,
    onCreateAlbum: (name: String, description: String) -> Unit,
    onRenameAlbum: (id: String, name: String, description: String) -> Unit,
    onDeleteAlbum: (String) -> Unit,
    onShareAlbum: (AlbumSummary) -> Unit = {},
    onLeaveSharedAlbum: (String) -> Unit = {},
) {
    val c = PiksThemeColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var deletingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var leavingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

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
    val albumRevealKey = remember(sortMode) { "albums_${sortMode.name}" }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            state = albumGridState,
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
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
                    PiksPrimaryButton(
                        text = "New Album",
                        onClick = { showCreateDialog = true },
                    )
                }
            }
        }

        if (albums.isEmpty() && sharedAlbums.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EmptyStateArtwork(kind = EmptyStateKind.ALBUMS)
                    Text("No albums yet", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Create albums to organize trips, events, or encrypted collections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surface)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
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
        AlbumFormDialog(
            title = "New Album",
            confirmLabel = "Create",
            initialName = "",
            initialDescription = "",
            onConfirm = { name, desc ->
                showCreateDialog = false
                onCreateAlbum(name, desc)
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
