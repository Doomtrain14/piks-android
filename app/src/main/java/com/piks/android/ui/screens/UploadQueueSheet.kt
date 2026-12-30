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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.piks.android.media.PiksImageRequest
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.viewmodel.DownloadTaskItem
import com.piks.android.viewmodel.DownloadTaskStatus
import com.piks.android.viewmodel.TransfersTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UploadQueueSheet(
    tasks: List<UploadTaskEntity>,
    downloadTasks: List<DownloadTaskItem> = emptyList(),
    activeTab: TransfersTab = TransfersTab.UPLOADS,
    onSelectTab: (TransfersTab) -> Unit = {},
    shareKeyVersion: Long = 0L,
    albums: List<AlbumSummary>,
    imageLoader: ImageLoader,
    defaultEncrypt: Boolean,
    encryptionRequired: Boolean = true,
    defaultQuality: UploadQuality,
    defaultSaverTarget: StorageSaverTarget,
    defaultAlbumId: String?,
    vaultStatus: VaultStatus,
    diagnosticBanner: BackupDiagnosticBanner? = null,
    isStagingUploads: Boolean = false,
    stagingUploadsLabel: String? = null,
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
    onRetryDownload: (String) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onRetryFailedDownloads: () -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    var selectedAlbumId by remember(defaultAlbumId) { mutableStateOf(defaultAlbumId.orEmpty()) }
    var albumMenuOpen by remember { mutableStateOf(false) }
    // Temporary per-upload overrides initialized from main Settings (never mutates SettingsStore)
    var sessionEncrypt by remember(defaultEncrypt, encryptionRequired) {
        mutableStateOf(if (encryptionRequired) true else defaultEncrypt)
    }
    var sessionQuality by remember(defaultQuality) { mutableStateOf(defaultQuality) }
    var sessionSaverTarget by remember(defaultSaverTarget) { mutableStateOf(defaultSaverTarget) }
    var showCancelShareConfirm by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayTasks = remember(tasks) { UploadQueueOrdering.sortForDisplay(tasks) }
    val activeDownloadCount = remember(downloadTasks) { downloadTasks.count { it.status.isActive } }
    val effectiveTab = if (pendingSharedUris.isNotEmpty()) TransfersTab.UPLOADS else activeTab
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
        sheetState = sheetState,
        onDismissRequest = {
            if (pendingSharedUris.isNotEmpty()) {
                showCancelShareConfirm = true
            } else {
                onDismiss()
            }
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
                Icon(
                    imageVector = if (effectiveTab == TransfersTab.DOWNLOADS) Icons.Outlined.CloudDownload else Icons.Outlined.CloudUpload,
                    contentDescription = null,
                    tint = c.accent,
                )
                Column {
                    Text(
                        text = if (pendingSharedUris.isNotEmpty()) "Confirm Shared Upload" else "Transfers",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.ink,
                    )
                    Text(
                        text = if (effectiveTab == TransfersTab.DOWNLOADS) {
                            if (activeDownloadCount > 0) "$activeDownloadCount active · up to 3 concurrent downloads" else "${downloadTasks.size} downloads"
                        } else {
                            modeSummary
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            if (pendingSharedUris.isEmpty()) {
                PiksSegmentedBar(
                    options = listOf(
                        TransfersTab.UPLOADS to "Uploads (${tasks.size})",
                        TransfersTab.DOWNLOADS to "Downloads (${downloadTasks.size})",
                    ),
                    selected = effectiveTab,
                    onSelect = onSelectTab,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (effectiveTab == TransfersTab.DOWNLOADS) {
                val hasFailedDownloads = downloadTasks.any {
                    it.status == DownloadTaskStatus.FAILED || it.status == DownloadTaskStatus.CANCELLED
                }
                val hasDoneDownloads = downloadTasks.any { it.status.isFinished }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Download Queue (${downloadTasks.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasFailedDownloads) {
                            TextButton(onClick = onRetryFailedDownloads) {
                                Text("Retry failed", color = c.accent)
                            }
                        }
                        if (hasDoneDownloads) {
                            TextButton(onClick = onClearCompletedDownloads) {
                                Text("Clear done", color = c.muted)
                            }
                        }
                    }
                }

                if (downloadTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, tint = c.subtle, modifier = Modifier.size(28.dp))
                            Text(
                                text = "No active or recent downloads.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink,
                            )
                            Text(
                                text = "Download any photo or video to see live per-item progress here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(downloadTasks, key = { it.id }) { dl ->
                            DownloadTaskRow(
                                task = dl,
                                vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED,
                                shareKeyVersion = shareKeyVersion,
                                imageLoader = imageLoader,
                                onRetry = { onRetryDownload(dl.id) },
                                onCancel = { onCancelDownload(dl.id) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
            } else {

            // Compact 1-row session options bar (this upload only — never mutates user defaults)
            var qualityMenuOpen by remember { mutableStateOf(false) }
            val qualityChipText = if (sessionQuality == UploadQuality.ORIGINAL) {
                "Original"
            } else {
                when (sessionSaverTarget) {
                    StorageSaverTarget.IMAGES_ONLY -> "Saver · Photos"
                    StorageSaverTarget.VIDEOS_ONLY -> "Saver · Videos"
                    StorageSaverTarget.BOTH -> "Saver · Both"
                }
            }
            val albumChipText = albums.firstOrNull { it.id == selectedAlbumId }?.name ?: "No album"

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // When admin enforces encryption, hide any option to turn encryption off;
                // only surface an Unlock Vault action chip if Vault is currently locked.
                if (!encryptionRequired) {
                    val encNeedsVault = sessionEncrypt && vaultStatus != VaultStatus.UNLOCKED
                    val encFg = when {
                        encNeedsVault -> c.warning
                        sessionEncrypt -> c.accentInk
                        else -> c.muted
                    }
                    val encBg = when {
                        encNeedsVault -> c.warningSoft
                        sessionEncrypt -> c.accentSoft
                        else -> c.surfaceSubtle
                    }
                    val encBorder = when {
                        encNeedsVault -> c.warning.copy(alpha = 0.45f)
                        sessionEncrypt -> c.accent.copy(alpha = 0.4f)
                        else -> c.border
                    }
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(encBg)
                            .border(1.dp, encBorder, CircleShape)
                            .clickable {
                                val next = !sessionEncrypt
                                sessionEncrypt = next
                                if (next && vaultStatus == VaultStatus.NOT_SETUP) {
                                    onOpenVaultSetup()
                                } else if (next && vaultStatus == VaultStatus.LOCKED) {
                                    onOpenVaultUnlock()
                                }
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = encFg, modifier = Modifier.size(14.dp))
                        Text(
                            text = when {
                                encNeedsVault -> "Encrypt (Locked)"
                                sessionEncrypt -> "Encrypted"
                                else -> "Standard"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = encFg,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else if (vaultStatus != VaultStatus.UNLOCKED) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(c.warningSoft)
                            .border(1.dp, c.warning.copy(alpha = 0.45f), CircleShape)
                            .clickable {
                                if (vaultStatus == VaultStatus.NOT_SETUP) {
                                    onOpenVaultSetup()
                                } else {
                                    onOpenVaultUnlock()
                                }
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.warning, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (vaultStatus == VaultStatus.NOT_SETUP) "Set Up Vault" else "Unlock Vault",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.warning,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                // Compact Quality + Storage Saver Target dropdown chip
                Box {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.border, CircleShape)
                            .clickable { qualityMenuOpen = true }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                        Text(
                            text = qualityChipText,
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp))
                    }
                    DropdownMenu(expanded = qualityMenuOpen, onDismissRequest = { qualityMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Original quality") },
                            trailingIcon = if (sessionQuality == UploadQuality.ORIGINAL) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                sessionQuality = UploadQuality.ORIGINAL
                                qualityMenuOpen = false
                            },
                        )
                        HorizontalDivider(color = c.border)
                        listOf(
                            StorageSaverTarget.IMAGES_ONLY to "Storage Saver · Photos only",
                            StorageSaverTarget.VIDEOS_ONLY to "Storage Saver · Videos only",
                            StorageSaverTarget.BOTH to "Storage Saver · Photos & Videos",
                        ).forEach { (target, label) ->
                            val selected = sessionQuality == UploadQuality.STORAGE_SAVER && sessionSaverTarget == target
                            DropdownMenuItem(
                                text = { Text(label) },
                                trailingIcon = if (selected) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    sessionQuality = UploadQuality.STORAGE_SAVER
                                    sessionSaverTarget = target
                                    qualityMenuOpen = false
                                },
                            )
                        }
                    }
                }

                // Compact Target Album dropdown chip
                if (albums.isNotEmpty()) {
                    val hasAlbum = selectedAlbumId.isNotBlank()
                    Box {
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(if (hasAlbum) c.accentSoft else c.surfaceSubtle)
                                .border(1.dp, if (hasAlbum) c.accent.copy(alpha = 0.4f) else c.border, CircleShape)
                                .clickable { albumMenuOpen = true }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoAlbum,
                                contentDescription = null,
                                tint = if (hasAlbum) c.accentInk else c.muted,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = albumChipText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasAlbum) c.accentInk else c.muted,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (hasAlbum) c.accentInk else c.muted,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        DropdownMenu(expanded = albumMenuOpen, onDismissRequest = { albumMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("No album (Library only)") },
                                trailingIcon = if (!hasAlbum) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    selectedAlbumId = ""
                                    albumMenuOpen = false
                                },
                            )
                            HorizontalDivider(color = c.border)
                            albums.forEach { album ->
                                DropdownMenuItem(
                                    text = { Text(if (album.isSharedWithMe) "${album.name} (Shared)" else album.name) },
                                    trailingIcon = if (selectedAlbumId == album.id) {
                                        { Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        selectedAlbumId = album.id
                                        albumMenuOpen = false
                                    },
                                )
                            }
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
                            danger = true,
                            modifier = Modifier.weight(1f),
                            onClick = { showCancelShareConfirm = true },
                        )
                        PiksPrimaryButton(
                            text = "Upload ${pendingSharedUris.size}",
                            modifier = Modifier.weight(1f),
                            loading = isStagingUploads,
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
                    text = if (isStagingUploads) (stagingUploadsLabel ?: "Preparing media…") else "Select Photos & Videos",
                    modifier = Modifier.fillMaxWidth(),
                    loading = isStagingUploads,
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

            if (isStagingUploads) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stagingUploadsLabel ?: "Preparing media for upload…",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accentInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                        color = c.accent,
                        trackColor = c.accent.copy(alpha = 0.2f),
                    )
                }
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

    if (showCancelShareConfirm && pendingSharedUris.isNotEmpty()) {
        val count = pendingSharedUris.size
        PiksConfirmDialog(
            title = "Cancel shared upload?",
            description = "Discard $count staged shared ${if (count == 1) "item" else "items"}? They will not be uploaded to Piks.",
            confirmLabel = "Discard",
            danger = true,
            onConfirm = {
                showCancelShareConfirm = false
                onCancelSharedUpload()
                onDismiss()
            },
            onDismiss = { showCancelShareConfirm = false },
        )
    }
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTaskItem,
    vaultUnlocked: Boolean,
    shareKeyVersion: Long,
    imageLoader: ImageLoader,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val statusColor = when (task.status) {
        DownloadTaskStatus.COMPLETED -> c.success
        DownloadTaskStatus.FAILED -> c.danger
        DownloadTaskStatus.CANCELLED -> c.subtle
        else -> c.accent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceSubtle.copy(alpha = 0.7f))
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceRaised)
                    .border(1.dp, c.border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (task.item.isEncrypted && !vaultUnlocked) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.warning, modifier = Modifier.size(18.dp))
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(
                                PiksImageRequest(
                                    item = task.item,
                                    fullSize = false,
                                    vaultUnlocked = vaultUnlocked,
                                    shareKeyVersion = shareKeyVersion,
                                ),
                            )
                            .size(120, 120)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = task.displayName,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val pctPart = if (task.status.isActive) " ${task.progress}%" else ""
                val sizePart = if (task.fileSize > 0L) " · ${FormatUtils.formatBytes(task.fileSize)}" else ""
                val encPart = if (task.item.isEncrypted) " · E2EE" else ""
                Text(
                    text = "${task.stage}$pctPart$sizePart$encPart",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when (task.status) {
                DownloadTaskStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Saved",
                        tint = c.success,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DownloadTaskStatus.FAILED, DownloadTaskStatus.CANCELLED -> {
                    IconButton(onClick = onRetry, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Retry download", tint = c.accent, modifier = Modifier.size(18.dp))
                    }
                }
                else -> {
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancel download", tint = c.muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (task.status.isActive) {
            LinearProgressIndicator(
                progress = { (task.progress / 100f).coerceIn(0.02f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = c.accent,
                trackColor = c.border,
            )
        }
        if (task.status == DownloadTaskStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
            Text(
                text = task.errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = c.danger,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
