package com.piks.android.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.db.BackupFolderEntity
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.BackupConditionEvaluator
import com.piks.android.data.upload.BackupDiagnosticBanner
import com.piks.android.data.upload.BackupDiagnosticSeverity
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.data.upload.MediaPermissionLevel
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.theme.PiksThemeColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSettingsScreen(
    settings: BackupSettings,
    albums: List<AlbumSummary> = emptyList(),
    savedFolders: List<BackupFolderEntity>,
    deviceFolders: List<DeviceMediaFolder>,
    loadingFolders: Boolean,
    backedUpCount: Int,
    pendingUploadCount: Int,
    diagnosticBanner: BackupDiagnosticBanner? = null,
    vaultStatus: VaultStatus,
    requireEncryption: Boolean = true,
    backgroundKeyPersisted: Boolean,
    imageLoader: ImageLoader,
    onRefreshFolders: () -> Unit,
    onToggleFolder: (DeviceMediaFolder, Boolean) -> Unit,
    onUpdateSettings: ((BackupSettings) -> BackupSettings) -> Unit,
    onToggleBgKeyPersistence: (Boolean) -> Unit,
    onTriggerBackupNow: () -> Unit,
    onOpenUploadQueue: () -> Unit,
    onBack: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACCESS_MEDIA_LOCATION)
            }
        }.toTypedArray()
    }

    var permissionLevel by remember { mutableStateOf(BackupConditionEvaluator.getMediaPermissionLevel(context)) }
    val hasMediaPermission = permissionLevel != MediaPermissionLevel.DENIED
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        permissionLevel = BackupConditionEvaluator.getMediaPermissionLevel(context)
        if (permissionLevel != MediaPermissionLevel.DENIED) onRefreshFolders()
    }

    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission && deviceFolders.isEmpty()) {
            onRefreshFolders()
        }
    }

    val enabledBucketIds = remember(savedFolders) {
        savedFolders.filter { it.enabled }.map { it.bucketId }.toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Readable column on tablets instead of edge-to-edge rows
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header with Material back navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to Settings",
                    tint = c.ink,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Background Backup", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                Text(
                    "Automatically upload new photos & videos to Piks",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }
        }

        // Permissions card if missing or Android 14+ partial selection only
        if (permissionLevel != MediaPermissionLevel.FULL) {
            val isPartial = permissionLevel == MediaPermissionLevel.PARTIAL
            PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = c.warning)
                        Text(
                            text = if (isPartial) "Full Photo Access Needed" else "Media Access Required",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                    }
                    Text(
                        text = if (isPartial) {
                            "Only selected photos are shared with Piks. Choose 'Allow all' so newly taken photos and videos can back up automatically."
                        } else {
                            "Grant photo, video, and notification permissions so Piks can monitor your Camera folder and show background upload progress."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    PiksPrimaryButton(
                        text = if (isPartial) "Allow All Photos & Videos" else "Grant Permissions",
                        onClick = { permissionLauncher.launch(requiredPermissions) },
                    )
                }
            }
        }

        // Master Auto-Backup Card + Status Stats
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (settings.autoBackupEnabled) c.accentSoft else c.surfaceSubtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = if (settings.autoBackupEnabled) c.accent else c.subtle,
                            )
                        }
                        Column {
                            Text("Automatic Background Backup", style = MaterialTheme.typography.titleMedium, color = c.ink)
                            Text(
                                text = if (settings.autoBackupEnabled) {
                                    "Watching ${enabledBucketIds.size} ${if (enabledBucketIds.size == 1) "folder" else "folders"}"
                                } else {
                                    "Off — manual uploads only"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoBackupEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasMediaPermission) {
                                permissionLauncher.launch(requiredPermissions)
                            }
                            onUpdateSettings { it.copy(autoBackupEnabled = enabled) }
                        },
                    )
                }

                // Live Backup Status Diagnostic Banner
                diagnosticBanner?.let { banner ->
                    val (tint, bg, icon) = when (banner.severity) {
                        BackupDiagnosticSeverity.HEALTHY -> Triple(c.success, c.successSoft, Icons.Outlined.CheckCircle)
                        BackupDiagnosticSeverity.ACTIVE -> Triple(c.accent, c.accentSoft, Icons.Outlined.CloudUpload)
                        BackupDiagnosticSeverity.WARNING -> Triple(c.warning, c.warningSoft, Icons.Outlined.Schedule)
                        BackupDiagnosticSeverity.ERROR -> Triple(c.danger, c.dangerSoft, Icons.Outlined.ErrorOutline)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = tint,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = banner.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                }

                // Stats strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatBox("Backed up", backedUpCount.toString(), Modifier.weight(1f))
                    StatBox("Queued", pendingUploadCount.toString(), Modifier.weight(1f))
                    StatBox("Folders", enabledBucketIds.size.toString(), Modifier.weight(1f))
                }

                if (settings.lastScanEpochMs > 0L) {
                    val lastScanStr = remember(settings.lastScanEpochMs) {
                        DateTimeFormatter.ofPattern("MMM d, h:mm a")
                            .format(Instant.ofEpochMilli(settings.lastScanEpochMs).atZone(ZoneId.systemDefault()))
                    }
                    Text(
                        text = "Last scanned: $lastScanStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PiksPrimaryButton(
                        text = "Back Up Now",
                        enabled = hasMediaPermission && enabledBucketIds.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = onTriggerBackupNow,
                    )
                    PiksSecondaryButton(
                        text = "View Queue",
                        onClick = onOpenUploadQueue,
                    )
                }
            }
        }

        // Upload Quality / Storage Saver Card
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (settings.uploadQuality == UploadQuality.STORAGE_SAVER) c.accentSoft else c.surfaceSubtle,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Compress,
                            contentDescription = null,
                            tint = if (settings.uploadQuality == UploadQuality.STORAGE_SAVER) c.accent else c.muted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Upload Quality", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            text = if (settings.uploadQuality == UploadQuality.STORAGE_SAVER) {
                                "Compresses media on-device before upload & encryption"
                            } else {
                                "Uploads full untouched original files"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }

                PiksSegmentedBar(
                    options = listOf(
                        UploadQuality.ORIGINAL to "Original",
                        UploadQuality.STORAGE_SAVER to "Storage Saver",
                    ),
                    selected = settings.uploadQuality,
                    onSelect = { quality ->
                        onUpdateSettings { it.copy(uploadQuality = quality) }
                    },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (settings.uploadQuality == UploadQuality.STORAGE_SAVER) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Apply compression to",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                        )
                        PiksSegmentedBar(
                            options = listOf(
                                StorageSaverTarget.BOTH to "Both",
                                StorageSaverTarget.IMAGES_ONLY to "Images only",
                                StorageSaverTarget.VIDEOS_ONLY to "Videos only",
                            ),
                            selected = settings.storageSaverTarget,
                            onSelect = { target ->
                                onUpdateSettings { it.copy(storageSaverTarget = target) }
                            },
                            equalWidth = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    val scopeNote = when (settings.storageSaverTarget) {
                        StorageSaverTarget.BOTH ->
                            "Photos capped at 16 MP (JPEG q82, EXIF preserved) · Videos transcoded to 1080p H.264. Originals kept if already smaller."
                        StorageSaverTarget.IMAGES_ONLY ->
                            "Photos capped at 16 MP (JPEG q82, EXIF preserved). Videos upload in Original quality."
                        StorageSaverTarget.VIDEOS_ONLY ->
                            "Videos above 1080p or high bitrate transcoded to 1080p H.264. Photos upload in Original quality."
                    }
                    Text(
                        text = scopeNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }
            }
        }

        // Upload Constraints & Encryption Card
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Backup Conditions & Encryption", style = MaterialTheme.typography.titleMedium, color = c.ink)

                SettingToggleRow(
                    icon = Icons.Outlined.Wifi,
                    title = "Wi-Fi only",
                    subtitle = "Pause automatic backups on cellular data",
                    checked = settings.wifiOnly,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnly = v) } },
                )
                HorizontalDivider(color = c.border)
                SettingToggleRow(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "Only while charging",
                    subtitle = "Wait until device is plugged in",
                    checked = settings.chargingOnly,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(chargingOnly = v) } },
                )
                HorizontalDivider(color = c.border)
                SettingToggleRow(
                    icon = Icons.Outlined.BatteryAlert,
                    title = "Pause on low battery (<15%)",
                    subtitle = "Skip automatic backup while battery is critically low",
                    checked = settings.batteryNotLow,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(batteryNotLow = v) } },
                )
                HorizontalDivider(color = c.border)
                SettingToggleRow(
                    icon = Icons.Outlined.CloudUpload,
                    title = "Include videos",
                    subtitle = "Automatically back up recorded videos in selected folders",
                    checked = settings.includeVideos,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(includeVideos = v) } },
                )
                if (albums.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    var targetAlbumExpanded by remember { mutableStateOf(false) }
                    val selectedAlbumLabel = albums.firstOrNull { it.id == settings.targetAlbumId }?.let { alb ->
                        if (alb.isSharedWithMe) "${alb.name} (Shared)" else alb.name
                    } ?: "None (Library only)"
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.PhotoAlbum, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                            Text("Target album", style = MaterialTheme.typography.titleSmall, color = c.ink)
                        }
                        ExposedDropdownMenuBox(
                            expanded = targetAlbumExpanded,
                            onExpandedChange = { targetAlbumExpanded = it },
                        ) {
                            OutlinedTextField(
                                value = selectedAlbumLabel,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetAlbumExpanded) },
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
                                expanded = targetAlbumExpanded,
                                onDismissRequest = { targetAlbumExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None (Library only)") },
                                    onClick = {
                                        onUpdateSettings { it.copy(targetAlbumId = "") }
                                        targetAlbumExpanded = false
                                    },
                                )
                                albums.forEach { album ->
                                    DropdownMenuItem(
                                        text = { Text(if (album.isSharedWithMe) "${album.name} (Shared)" else album.name) },
                                        onClick = {
                                            onUpdateSettings { it.copy(targetAlbumId = album.id) }
                                            targetAlbumExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = c.border)
                val effectiveEncryptBackup = requireEncryption || settings.encryptAutoBackup
                if (requireEncryption) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.success, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Encrypt auto-backups (PIKS1)", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text(
                                "Always on for all backups (managed by server admin)",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                        }
                        Text("Enforced", style = MaterialTheme.typography.labelMedium, color = c.success, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    SettingToggleRow(
                        icon = Icons.Outlined.Shield,
                        title = "Encrypt auto-backups (PIKS1)",
                        subtitle = "Zero-knowledge AES-256-GCM encrypt before uploading",
                        checked = settings.encryptAutoBackup,
                        enabled = vaultStatus != VaultStatus.NOT_SETUP,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(encryptAutoBackup = v) } },
                    )
                }
                if (effectiveEncryptBackup) {
                    HorizontalDivider(color = c.border)
                    SettingToggleRow(
                        icon = Icons.Outlined.Key,
                        title = "Keep Keystore key for background encryption",
                        subtitle = "Allows encrypted auto-backup while Piks is closed (stored wrapped in Android Keystore)",
                        checked = backgroundKeyPersisted,
                        onCheckedChange = onToggleBgKeyPersistence,
                    )
                }
            }
        }

        // Device Folders Selection Card
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Device Folders", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            "Choose which device albums to back up automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.borderStrong, RoundedCornerShape(6.dp))
                            .clickable(enabled = !loadingFolders, onClick = onRefreshFolders)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh folders",
                            tint = c.ink,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Refresh",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                if (loadingFolders) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = c.accent)
                    }
                } else if (deviceFolders.isEmpty()) {
                    Text(
                        text = if (hasMediaPermission) "No media folders found on this device." else "Grant media permissions to list device folders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                } else {
                    deviceFolders.forEach { folder ->
                        val checked = folder.bucketId in enabledBucketIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checked) c.accentSoft.copy(alpha = 0.55f) else c.surfaceSubtle.copy(alpha = 0.5f))
                                .border(1.dp, if (checked) c.accent.copy(alpha = 0.25f) else c.border, RoundedCornerShape(6.dp))
                                .clickable { onToggleFolder(folder, !checked) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(c.surfaceRaised),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (folder.latestThumbUri != null) {
                                    AsyncImage(
                                        model = folder.latestThumbUri,
                                        contentDescription = folder.displayName,
                                        imageLoader = imageLoader,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = c.subtle)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${folder.relativePath} · ${folder.itemCount} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.subtle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleFolder(folder, it) },
                            )
                        }
                    }
                }
            }
        }

        // Android Battery Optimization helper card with live Unrestricted status
        val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
        var isUnrestricted by remember {
            mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
        }
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Background Reliability", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    Text(
                        text = if (isUnrestricted) "Unrestricted ✓" else "Battery Optimized",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUnrestricted) c.success else c.warning,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = if (isUnrestricted) {
                        "Piks is exempted from Android battery restrictions so background uploads continue reliably even when the app is closed."
                    } else {
                        "Android may pause background uploads when the app is killed. Allow unrestricted battery usage for reliable background backups."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                @SuppressLint("BatteryLife")
                PiksSecondaryButton(
                    text = if (isUnrestricted) "Open App Battery Settings" else "Allow Unrestricted Background",
                    onClick = {
                        try {
                            if (!isUnrestricted) {
                                val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(req)
                            } else {
                                val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(details)
                            }
                        } catch (_: Exception) {
                            val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(details)
                        }
                        isUnrestricted = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
                    },
                )

                HorizontalDivider(color = c.border)

                SettingToggleRow(
                    icon = Icons.Outlined.Bolt,
                    title = "Always-On Instant Monitor",
                    subtitle = "Keeps a silent notification active so new photos upload immediately even on aggressive battery-saving phones (Xiaomi, Samsung, OnePlus).",
                    checked = settings.alwaysOnMonitor,
                    enabled = settings.autoBackupEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(alwaysOnMonitor = enabled) }
                    },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val c = PiksThemeColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.surfaceSubtle.copy(alpha = 0.7f))
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = c.ink, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.subtle)
    }
}

@Composable
private fun SettingToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = c.muted, modifier = Modifier.size(19.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.subtle)
            }
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
