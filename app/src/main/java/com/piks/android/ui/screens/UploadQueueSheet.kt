package com.piks.android.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.db.UploadQueueOrdering
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.BackupDiagnosticBanner
import com.piks.android.data.upload.BackupDiagnosticSeverity
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadQueueSheet(
    tasks: List<UploadTaskEntity>,
    albums: List<AlbumSummary>,
    imageLoader: ImageLoader,
    defaultEncrypt: Boolean,
    defaultQuality: UploadQuality,
    defaultSaverTarget: StorageSaverTarget,
    defaultAlbumId: String?,
    vaultStatus: VaultStatus,
    diagnosticBanner: BackupDiagnosticBanner? = null,
    pendingSharedUris: List<Uri> = emptyList(),
    onConfirmSharedUpload: (
        uris: List<Uri>,
        encrypt: Boolean,
        quality: UploadQuality,
        saverTarget: StorageSaverTarget,
        albumId: String?,
    ) -> Unit = { _, _, _, _, _ -> },
    onCancelSharedUpload: () -> Unit = {},
    onPickMedia: (
        encrypt: Boolean,
        quality: UploadQuality,
        saverTarget: StorageSaverTarget,
        albumId: String?,
    ) -> Unit,
    onOpenVaultSetup: () -> Unit,
    onOpenVaultUnlock: () -> Unit,
    onRetryAll: () -> Unit,
    onRetryTask: (Long) -> Unit,
    onCancelTask: (Long) -> Unit,
    onClearCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    var selectedAlbumId by remember(defaultAlbumId) { mutableStateOf(defaultAlbumId.orEmpty()) }
    var albumMenuOpen by remember { mutableStateOf(false) }
    // Temporary per-upload overrides initialized from main Settings (never mutates SettingsStore)
    var sessionEncrypt by remember(defaultEncrypt) { mutableStateOf(defaultEncrypt) }
    var sessionQuality by remember(defaultQuality) { mutableStateOf(defaultQuality) }
    var sessionSaverTarget by remember(defaultSaverTarget) { mutableStateOf(defaultSaverTarget) }

    val displayTasks = remember(tasks) { UploadQueueOrdering.sortForDisplay(tasks) }
    val selectedAlbumName = albums.firstOrNull { it.id == selectedAlbumId }?.let { alb ->
        if (alb.isSharedWithMe) "${alb.name} (Shared)" else alb.name
    } ?: "No album (Library only)"
    val hasFailedOrPaused = displayTasks.any {
        it.status == UploadTaskStatus.FAILED || it.status == UploadTaskStatus.PAUSED_VAULT_LOCKED
    }
    val hasCompleted = displayTasks.any { UploadTaskStatus.isFinished(it.status) }
    val modeSummary = buildString {
        append(if (sessionEncrypt) "Encrypted" else "Standard")
        append(" · ")
        append(if (sessionQuality == UploadQuality.STORAGE_SAVER) "Storage Saver" else "Original quality")
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (pendingSharedUris.isNotEmpty()) onCancelSharedUpload()
            onDismiss()
        },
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = c.accent)
                Column {
                    Text(
                        text = if (pendingSharedUris.isNotEmpty()) "Confirm Shared Upload" else "Background Uploads",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.ink,
                    )
                    Text(
                        text = modeSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            // Per-upload encryption toggle (matches iOS UploadQueueSheet)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (sessionEncrypt) c.accent else c.muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text("Encrypt with Vault (PIKS1)", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        if (sessionEncrypt && vaultStatus != VaultStatus.UNLOCKED) {
                            Text(
                                text = if (vaultStatus == VaultStatus.NOT_SETUP) "Vault setup required" else "Vault locked — unlock before uploading",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.warning,
                            )
                        }
                    }
                }
                Switch(
                    checked = sessionEncrypt,
                    onCheckedChange = { next ->
                        sessionEncrypt = next
                        if (next && vaultStatus == VaultStatus.NOT_SETUP) {
                            onOpenVaultSetup()
                        } else if (next && vaultStatus == VaultStatus.LOCKED) {
                            onOpenVaultUnlock()
                        }
                    },
                )
            }

            // Temporary quality toggle (defaults to main Settings, applies ONLY to this upload)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Upload quality", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    Text(
                        text = "This upload only",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                }
                PiksSegmentedBar(
                    options = listOf(
                        UploadQuality.ORIGINAL to "Original",
                        UploadQuality.STORAGE_SAVER to "Storage Saver",
                    ),
                    selected = sessionQuality,
                    onSelect = { sessionQuality = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (sessionQuality == UploadQuality.STORAGE_SAVER) {
                    PiksSegmentedBar(
                        options = listOf(
                            StorageSaverTarget.IMAGES_ONLY to "Photos only",
                            StorageSaverTarget.VIDEOS_ONLY to "Videos only",
                            StorageSaverTarget.BOTH to "Both",
                        ),
                        selected = sessionSaverTarget,
                        onSelect = { sessionSaverTarget = it },
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Target album selector using Material 3 ExposedDropdownMenuBox
            if (albums.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = albumMenuOpen,
                    onExpandedChange = { albumMenuOpen = it },
                ) {
                    OutlinedTextField(
                        value = selectedAlbumName,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text("Target album") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = albumMenuOpen) },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.borderStrong,
                            focusedContainerColor = c.surface,
                            unfocusedContainerColor = c.surfaceSubtle.copy(alpha = 0.65f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = albumMenuOpen,
                        onDismissRequest = { albumMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("No album (Library only)") },
                            onClick = {
                                selectedAlbumId = ""
                                albumMenuOpen = false
                            },
                        )
                        albums.forEach { album ->
                            DropdownMenuItem(
                                text = { Text(if (album.isSharedWithMe) "${album.name} (Shared)" else album.name) },
                                onClick = {
                                    selectedAlbumId = album.id
                                    albumMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            // Staged Share-to-Piks confirmation card (never auto-uploads until user confirms)
            if (pendingSharedUris.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceSubtle.copy(alpha = 0.7f))
                        .border(1.dp, c.accent.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Ready to upload ${pendingSharedUris.size} shared ${if (pendingSharedUris.size == 1) "item" else "items"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(pendingSharedUris.take(16)) { uri ->
                            SharedMediaPreviewTile(
                                uri = uri,
                                imageLoader = imageLoader,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PiksSecondaryButton(
                            text = "Cancel",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onCancelSharedUpload()
                                onDismiss()
                            },
                        )
                        PiksPrimaryButton(
                            text = "Upload ${pendingSharedUris.size}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (sessionEncrypt && vaultStatus == VaultStatus.NOT_SETUP) {
                                    onOpenVaultSetup()
                                    return@PiksPrimaryButton
                                }
                                if (sessionEncrypt && vaultStatus == VaultStatus.LOCKED) {
                                    onOpenVaultUnlock()
                                    return@PiksPrimaryButton
                                }
                                onConfirmSharedUpload(
                                    pendingSharedUris,
                                    sessionEncrypt,
                                    sessionQuality,
                                    sessionSaverTarget,
                                    selectedAlbumId.takeIf { it.isNotBlank() },
                                )
                            },
                        )
                    }
                }
            } else {
                PiksPrimaryButton(
                    text = "Select Photos & Videos",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (sessionEncrypt && vaultStatus == VaultStatus.NOT_SETUP) {
                            onOpenVaultSetup()
                            return@PiksPrimaryButton
                        }
                        if (sessionEncrypt && vaultStatus == VaultStatus.LOCKED) {
                            onOpenVaultUnlock()
                            return@PiksPrimaryButton
                        }
                        onPickMedia(
                            sessionEncrypt,
                            sessionQuality,
                            sessionSaverTarget,
                            selectedAlbumId.takeIf { it.isNotBlank() },
                        )
                    },
                )
            }

            HorizontalDivider(color = c.border)

            // Show live WorkManager / condition status banner when waiting, warning, or errored
            if (diagnosticBanner != null && diagnosticBanner.severity != BackupDiagnosticSeverity.HEALTHY) {
                val (tint, bg, icon) = when (diagnosticBanner.severity) {
                    BackupDiagnosticSeverity.ACTIVE -> Triple(c.accent, c.accentSoft, Icons.Outlined.CloudUpload)
                    BackupDiagnosticSeverity.WARNING -> Triple(c.warning, c.warningSoft, Icons.Outlined.Schedule)
                    BackupDiagnosticSeverity.ERROR -> Triple(c.danger, c.dangerSoft, Icons.Outlined.ErrorOutline)
                    BackupDiagnosticSeverity.HEALTHY -> Triple(c.success, c.successSoft, Icons.Outlined.CheckCircle)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = diagnosticBanner.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = tint,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = diagnosticBanner.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                }
            }

            // Queue header + actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Upload Queue (${tasks.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.ink,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasFailedOrPaused) {
                        TextButton(onClick = onRetryAll) {
                            Text("Retry failed", color = c.accent)
                        }
                    }
                    if (hasCompleted) {
                        TextButton(onClick = onClearCompleted) {
                            Text("Clear done", color = c.muted)
                        }
                    }
                }
            }

            if (displayTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Queue is empty. Pick media above, share from Gallery, or turn on Auto-Backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(displayTasks, key = { it.id }) { task ->
                        UploadTaskRow(
                            task = task,
                            imageLoader = imageLoader,
                            onRetry = { onRetryTask(task.id) },
                            onCancel = { onCancelTask(task.id) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SharedMediaPreviewTile(
    uri: Uri,
    imageLoader: ImageLoader,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val mime = remember(uri) { context.contentResolver.getType(uri).orEmpty() }
    val isVid = remember(uri, mime) {
        mime.startsWith("video/") || uri.toString().lowercase().let { s ->
            s.contains(".mp4") || s.contains(".mov") || s.contains(".mkv") || s.contains(".webm") || s.contains("/video/")
        }
    }
    var videoThumb by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var imageFailed by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri, isVid, imageFailed) {
        if (isVid || imageFailed) {
            videoThumb = withContext(Dispatchers.IO) {
                decodeLocalVideoThumb(context, uri, 192)
            }
        }
    }

    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceRaised)
            .border(1.dp, c.border, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (isVid || imageFailed) {
            val frame = videoThumb
            if (frame != null) {
                Image(
                    bitmap = remember(frame) { frame.asImageBitmap() },
                    contentDescription = "Shared video",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.Videocam,
                    contentDescription = "Shared video",
                    tint = c.muted,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .size(160, 160)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = "Shared photo",
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun decodeLocalVideoThumb(context: Context, uri: Uri, maxPx: Int): Bitmap? {
    val retriever = MediaMetadataRetriever()
    try {
        var opened = false
        try {
            retriever.setDataSource(context, uri)
            opened = true
        } catch (_: Throwable) {
            // Fall back to ParcelFileDescriptor for third-party FileProvider share URIs
            try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    opened = true
                }
            } catch (_: Throwable) {
            }
        }
        if (opened) {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    500_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxPx,
                    maxPx,
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxPx,
                    maxPx,
                )
            } else {
                null
            } ?: retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(-1L)

            if (raw != null) {
                return if (maxOf(raw.width, raw.height) > maxPx) {
                    val scale = maxPx.toFloat() / maxOf(raw.width, raw.height).toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        raw,
                        (raw.width * scale).toInt().coerceAtLeast(1),
                        (raw.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                    if (scaled !== raw) raw.recycle()
                    scaled
                } else {
                    raw
                }
            }
        }
    } catch (_: Throwable) {
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }

    // Final fallback via ContentResolver.loadThumbnail (API 29+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            return context.contentResolver.loadThumbnail(uri, Size(maxPx, maxPx), null)
        } catch (_: Throwable) {
        }
    }
    return null
}

@Composable
private fun UploadTaskRow(
    task: UploadTaskEntity,
    imageLoader: ImageLoader,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val isActive = task.status == UploadTaskStatus.HASHING ||
        task.status == UploadTaskStatus.COMPRESSING ||
        task.status == UploadTaskStatus.ENCRYPTING ||
        task.status == UploadTaskStatus.UPLOADING ||
        task.status == UploadTaskStatus.QUEUED

    val statusColor = when (task.status) {
        UploadTaskStatus.DONE -> c.success
        UploadTaskStatus.DUPLICATE -> c.subtle
        UploadTaskStatus.FAILED -> c.danger
        UploadTaskStatus.PAUSED_VAULT_LOCKED -> c.warning
        else -> c.accent
    }

    val statusLabel = when (task.status) {
        UploadTaskStatus.QUEUED -> "Queued"
        UploadTaskStatus.HASHING -> "Hashing…"
        UploadTaskStatus.COMPRESSING -> "Compressing…"
        UploadTaskStatus.ENCRYPTING -> "Encrypting…"
        UploadTaskStatus.UPLOADING -> "Uploading ${task.progress}%"
        UploadTaskStatus.PAUSED_VAULT_LOCKED -> "Paused · Unlock Vault"
        UploadTaskStatus.DONE -> if (task.compress) "Synced (Saver)" else "Synced"
        UploadTaskStatus.DUPLICATE -> "Duplicate skipped"
        UploadTaskStatus.FAILED -> task.errorMessage ?: "Failed"
        UploadTaskStatus.CANCELLED -> "Cancelled"
        else -> task.status
    }

    // Extract a small video frame thumbnail off the main thread for video queue items
    var videoThumb by remember(task.id, task.uriString) { mutableStateOf<Bitmap?>(null) }
    var imageFailed by remember(task.id, task.uriString) { mutableStateOf(false) }
    if (task.mediaType == "video") {
        LaunchedEffect(task.id, task.uriString) {
            videoThumb = withContext(Dispatchers.IO) {
                decodeLocalVideoThumb(context, Uri.parse(task.uriString), 160)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceSubtle.copy(alpha = 0.65f))
            .border(1.dp, c.border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.surfaceRaised),
                contentAlignment = Alignment.Center,
            ) {
                if (task.mediaType == "video") {
                    val frame = videoThumb
                    if (frame != null) {
                        Image(
                            bitmap = remember(frame) { frame.asImageBitmap() },
                            contentDescription = task.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            tint = c.muted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                } else if (!imageFailed) {
                    val req = remember(task.uriString) {
                        ImageRequest.Builder(context)
                            .data(Uri.parse(task.uriString))
                            .size(128, 128)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = task.displayName,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (task.encrypt) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Encrypted",
                            tint = c.success,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = task.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.ink,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = FormatUtils.formatBytes(task.fileSize),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                    Text("·", style = MaterialTheme.typography.labelSmall, color = c.subtle)
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when (task.status) {
                UploadTaskStatus.DONE -> Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Done",
                    tint = c.success,
                    modifier = Modifier.size(20.dp),
                )
                UploadTaskStatus.FAILED, UploadTaskStatus.PAUSED_VAULT_LOCKED -> {
                    IconButton(onClick = onRetry, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (task.status == UploadTaskStatus.PAUSED_VAULT_LOCKED) Icons.Outlined.Lock else Icons.Outlined.Refresh,
                            contentDescription = "Retry",
                            tint = statusColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                UploadTaskStatus.QUEUED -> {
                    IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = c.subtle, modifier = Modifier.size(16.dp))
                    }
                }
                else -> {}
            }
        }

        if (isActive && task.progress > 0) {
            LinearProgressIndicator(
                progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = c.accent,
                trackColor = c.border,
            )
        }
    }
}
