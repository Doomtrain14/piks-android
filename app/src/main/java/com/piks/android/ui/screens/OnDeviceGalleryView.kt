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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.upload.DeviceMediaEntry
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.DeviceMediaScanner
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.theme.PiksThemeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnDeviceGalleryView(
    folders: List<DeviceMediaFolder>,
    loadingFolders: Boolean,
    folderItemIds: Map<String, Set<Long>>,
    savedBackupFolders: List<BackupFolderEntity>,
    backedUpIds: Set<Long>,
    activeUploadIds: Set<Long>,
    selectedFolder: DeviceMediaFolder?,
    folderItems: List<DeviceMediaEntry>,
    loadingFolderItems: Boolean,
    imageLoader: ImageLoader,
    onRefreshFolders: () -> Unit,
    onOpenFolder: (DeviceMediaFolder) -> Unit,
    onCloseFolder: () -> Unit,
    onToggleFolderAutoSync: (DeviceMediaFolder, Boolean) -> Unit,
    onSyncFolderToPiks: (DeviceMediaFolder) -> Unit,
    onSyncEntriesToPiks: (List<DeviceMediaEntry>) -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        hasPermission = grants.values.all { it }
        if (hasPermission) {
            onRefreshFolders()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && folders.isEmpty() && !loadingFolders) {
            onRefreshFolders()
        }
    }

    val enabledBucketIds = remember(savedBackupFolders) {
        savedBackupFolders.filter { it.enabled }.map { it.bucketId }.toSet()
    }

    var previewEntry by remember { mutableStateOf<DeviceMediaEntry?>(null) }

    if (!hasPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "Browse On-Device Folders",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                    )
                    Text(
                        text = "Allow photo and video access to browse your local device folders, view cloud sync status, and sync folders or Favorites to Piks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    PiksPrimaryButton(
                        text = "Grant Photo Access",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { permissionLauncher.launch(requiredPermissions) },
                    )
                }
            }
        }
        return
    }

    if (selectedFolder != null) {
        val syncedCount = remember(folderItems, backedUpIds) {
            folderItems.count { it.mediaStoreId in backedUpIds }
        }
        val unsyncedCount = (folderItems.size - syncedCount).coerceAtLeast(0)
        val isAutoSynced = selectedFolder.bucketId in enabledBucketIds

        Column(modifier = Modifier.fillMaxSize()) {
            // Folder detail top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onCloseFolder) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "All folders",
                        tint = c.ink,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (selectedFolder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID) {
                            Icon(
                                imageVector = Icons.Outlined.Favorite,
                                contentDescription = null,
                                tint = Color(0xFFF43F5E),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = selectedFolder.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "$syncedCount of ${folderItems.size} synced to Piks",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unsyncedCount == 0 && folderItems.isNotEmpty()) c.success else c.muted,
                    )
                }
                if (unsyncedCount > 0) {
                    PiksPrimaryButton(
                        text = "Sync ($unsyncedCount)",
                        onClick = { onSyncFolderToPiks(selectedFolder) },
                    )
                }
            }

            // Auto-sync banner for this folder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceRaised)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-sync folder to Piks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (isAutoSynced) "New items in this folder sync automatically" else "Turn on to keep this folder synced to Piks Cloud",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }
                Switch(
                    checked = isAutoSynced,
                    onCheckedChange = { onToggleFolderAutoSync(selectedFolder, it) },
                )
            }

            if (loadingFolderItems) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accent, modifier = Modifier.size(28.dp))
                }
            } else if (folderItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (selectedFolder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID) {
                            "No favorite photos or videos on this device yet."
                        } else {
                            "This folder is empty."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(folderItems, key = { it.mediaStoreId }) { entry ->
                        val isSynced = entry.mediaStoreId in backedUpIds
                        val isSyncing = !isSynced && entry.mediaStoreId in activeUploadIds
                        OnDeviceMediaTile(
                            entry = entry,
                            isSynced = isSynced,
                            isSyncing = isSyncing,
                            imageLoader = imageLoader,
                            onClick = { previewEntry = entry },
                        )
                    }
                }
            }
        }
    } else {
        // Folders list view
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Device Folders",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                    )
                    Text(
                        text = "Browse local photos & toggle folders to sync to Piks",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                IconButton(onClick = onRefreshFolders, enabled = !loadingFolders) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh folders",
                        tint = c.muted,
                    )
                }
            }

            if (loadingFolders && folders.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accent, modifier = Modifier.size(28.dp))
                }
            } else if (folders.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No device folders found.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(folders, key = { it.bucketId }) { folder ->
                        val isAutoSynced = folder.bucketId in enabledBucketIds
                        val ids = folderItemIds[folder.bucketId].orEmpty()
                        val syncedCount = remember(ids, backedUpIds) {
                            ids.count { it in backedUpIds }
                        }
                        val allSynced = folder.itemCount > 0 && syncedCount >= folder.itemCount
                        val isFavFolder = folder.bucketId == DeviceMediaScanner.FAVORITES_BUCKET_ID

                        PiksSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFolder(folder) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surfaceSubtle),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (folder.latestThumbUri != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(folder.latestThumbUri)
                                                .size(160)
                                                .build(),
                                            contentDescription = folder.displayName,
                                            imageLoader = imageLoader,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isFavFolder) Icons.Outlined.Favorite else Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = if (isFavFolder) Color(0xFFF43F5E) else c.muted,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    if (isFavFolder) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Favorite,
                                                contentDescription = "Favorites",
                                                tint = Color(0xFFF43F5E),
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = folder.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${folder.itemCount} item${if (folder.itemCount == 1) "" else "s"} · ${folder.relativePath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.subtle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                allSynced -> Icons.Outlined.CloudDone
                                                syncedCount > 0 -> Icons.Outlined.CloudUpload
                                                else -> Icons.Outlined.CloudOff
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                allSynced -> c.success
                                                syncedCount > 0 -> c.accent
                                                else -> c.subtle
                                            },
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = when {
                                                folder.itemCount == 0 -> "Empty"
                                                allSynced -> "Synced to Piks"
                                                syncedCount > 0 -> "$syncedCount / ${folder.itemCount} synced"
                                                else -> "On device only"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                allSynced -> c.success
                                                syncedCount > 0 -> c.accent
                                                else -> c.subtle
                                            },
                                        )
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Switch(
                                        checked = isAutoSynced,
                                        onCheckedChange = { onToggleFolderAutoSync(folder, it) },
                                    )
                                    Text(
                                        text = if (isAutoSynced) "Synced" else "Sync",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAutoSynced) c.accent else c.subtle,
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    // Quick local item preview & single-item Sync to Piks sheet
    val inspecting = previewEntry
    if (inspecting != null) {
        val isSynced = inspecting.mediaStoreId in backedUpIds
        val isSyncing = !isSynced && inspecting.mediaStoreId in activeUploadIds
        ModalBottomSheet(
            onDismissRequest = { previewEntry = null },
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceSubtle),
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(inspecting.uri)
                            .size(900)
                            .build(),
                        contentDescription = inspecting.displayName,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = inspecting.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = when {
                            isSynced -> Icons.Outlined.CloudDone
                            isSyncing -> Icons.Outlined.CloudUpload
                            else -> Icons.Outlined.CloudOff
                        },
                        contentDescription = null,
                        tint = when {
                            isSynced -> c.success
                            isSyncing -> c.accent
                            else -> c.muted
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = when {
                            isSynced -> "Synced to Piks Cloud"
                            isSyncing -> "Syncing to Piks Cloud…"
                            else -> "On device only · ${FormatUtils.formatBytes(inspecting.fileSize)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isSynced -> c.success
                            isSyncing -> c.accent
                            else -> c.muted
                        },
                    )
                }
                HorizontalDivider(color = c.border)
                if (!isSynced && !isSyncing) {
                    PiksPrimaryButton(
                        text = "Sync to Piks",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onSyncEntriesToPiks(listOf(inspecting))
                            previewEntry = null
                        },
                    )
                } else {
                    PiksSecondaryButton(
                        text = "Close",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { previewEntry = null },
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun OnDeviceMediaTile(
    entry: DeviceMediaEntry,
    isSynced: Boolean,
    isSyncing: Boolean,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceSubtle)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(entry.uri)
                .size(320)
                .build(),
            contentDescription = entry.displayName,
            imageLoader = imageLoader,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Cloud Sync Status Badge (top-left)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .size(20.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(
                    when {
                        isSynced -> Color(0xCC0D9488)
                        isSyncing -> c.accent.copy(alpha = 0.85f)
                        else -> Color.Black.copy(alpha = 0.45f)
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
                    else -> "Not synced to Piks Cloud"
                },
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
        }

        if (entry.mediaType == "video") {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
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
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }
    }
}
