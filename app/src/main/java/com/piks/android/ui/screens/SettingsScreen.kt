package com.piks.android.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import com.piks.android.ui.components.PiksLogo
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.width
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.BuildConfig
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.DiagnosticLogger
import com.piks.android.data.api.UserProfile
import com.piks.android.data.prefs.AppLockSettings
import com.piks.android.data.prefs.BackupSettings
import com.piks.android.data.prefs.FaceGroupingStrictness
import com.piks.android.data.prefs.GridAspect
import com.piks.android.data.prefs.GridDensity
import com.piks.android.data.prefs.GridSpacing
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.prefs.ThemeMode
import com.piks.android.data.prefs.UploadQuality
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.piks.android.data.upload.LocalCleanupProgress
import com.piks.android.data.upload.LocalCleanupScanResult
import com.piks.android.data.upload.LocalCleanupSummary
import com.piks.android.data.upload.ReclaimableLocalItem
import com.piks.android.data.upload.UploadNotifications
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.piks.android.media.MediaCacheStats
import com.piks.android.media.SmartSearchModelState
import com.piks.android.media.SmartSearchUiState
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksIconDriveStorage
import com.piks.android.ui.components.PiksIconVaultLocked
import com.piks.android.ui.components.PiksIconVaultShield
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.components.effectiveGridColumns
import com.piks.android.ui.theme.PIKS_ACCENT_PRESETS
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.ui.theme.parseAccentColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: UserProfile,
    avatarUrl: String?,
    uploadingAvatar: Boolean,
    imageLoader: ImageLoader,
    serverUrl: String,
    defaultFreeQuotaBytes: Long = 1_073_741_824L,
    themeMode: ThemeMode,
    mapTheme: ThemeMode = ThemeMode.SYSTEM,
    liquidGlassEnabled: Boolean = false,
    accentColorHex: String,
    gridDensity: GridDensity = GridDensity.CONDENSED,
    albumGridColumns: Int = 3,
    roundedGridCorners: Boolean,
    gridAspect: GridAspect,
    gridSpacing: GridSpacing,
    diagnostics: DiagnosticLogger? = null,
    vaultStatus: VaultStatus,
    backgroundKeyPersisted: Boolean,
    backupSettings: BackupSettings,
    backedUpCount: Int,
    maxCacheSizeMb: Int,
    maxThumbCacheSizeMb: Int,
    cacheStats: MediaCacheStats,
    localCleanupScan: LocalCleanupScanResult,
    scanningLocalCleanup: Boolean,
    localCleanupProgress: LocalCleanupProgress?,
    localCleanupSummary: LocalCleanupSummary?,
    appLockSettings: AppLockSettings,
    canUseBiometrics: Boolean,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetMapTheme: (ThemeMode) -> Unit = {},
    onSetLiquidGlassEnabled: (Boolean) -> Unit = {},
    onSetAccentColorHex: (String) -> Unit,
    onResetAccentColor: () -> Unit,
    onSetGridDensity: (GridDensity) -> Unit = {},
    onSetAlbumGridColumns: (Int) -> Unit = {},
    onSetRoundedGridCorners: (Boolean) -> Unit,
    onSetGridAspect: (GridAspect) -> Unit,
    onSetGridSpacing: (GridSpacing) -> Unit,
    onSetMaxCacheSizeMb: (Int) -> Unit,
    onSetMaxThumbCacheSizeMb: (Int) -> Unit,
    onClearCache: () -> Unit,
    onClearThumbCache: () -> Unit,
    onRefreshCacheStats: () -> Unit,
    onScanLocalCleanup: (clearSummary: Boolean) -> Unit,
    onClearLocalCleanupSummary: () -> Unit,
    onStartSystemLocalCleanup: (Int) -> Unit,
    onSystemLocalCleanupResult: (List<ReclaimableLocalItem>, Boolean) -> Unit,
    onDeleteLegacyLocalCleanup: () -> Unit,
    onSuppressNextAppLock: () -> Unit,
    onPickAvatar: () -> Unit,
    onDeleteAvatar: () -> Unit,
    onVerifyAppLockPin: (String) -> Boolean,
    onEnableAppLockWithPin: (String) -> Unit,
    onChangeAppLockPin: (String) -> Unit,
    onDisableAppLock: () -> Unit,
    onSetBiometricUnlock: (Boolean) -> Unit,
    onSetLinkVaultUnlock: (Boolean) -> Unit,
    biometricVaultEnabled: Boolean = false,
    onSetBiometricVaultUnlock: (Boolean) -> Unit = {},
    onSetAppLockTimeout: (Int) -> Unit,
    onLockAppNow: () -> Unit,
    onUpdateProfile: (displayName: String?, encryptByDefault: Boolean?, autoLockMinutes: Int?) -> Unit,
    onChangePassword: (current: String, newPw: String, onSuccess: () -> Unit) -> Unit,
    onOpenVaultSetup: () -> Unit,
    onOpenVaultUnlock: () -> Unit,
    onLockVault: () -> Unit,
    onOpenRotatePassphrase: () -> Unit,
    onToggleBgKeyPersistence: (Boolean) -> Unit,
    onOpenBackupSettings: () -> Unit,
    onOpenAdmin: () -> Unit = {},
    onRunSetupWizardAgain: () -> Unit = {},
    smartSearchEnabled: Boolean = false,
    smartSearchWifiOnly: Boolean = true,
    maxSearchIndexSizeMb: Int = SettingsStore.DEFAULT_MAX_SEARCH_INDEX_MB,
    smartSearchUiState: SmartSearchUiState = SmartSearchUiState(),
    faceGroupingStrictness: FaceGroupingStrictness = FaceGroupingStrictness.BALANCED,
    faceMatchAccessories: Boolean = false,
    onSetSmartSearchEnabled: (Boolean) -> Unit = {},
    onSetSmartSearchWifiOnly: (Boolean) -> Unit = {},
    onSetMaxSearchIndexSizeMb: (Int) -> Unit = {},
    onSetFaceGroupingStrictness: (FaceGroupingStrictness) -> Unit = {},
    onSetFaceMatchAccessories: (Boolean) -> Unit = {},
    onRegroupPeopleNow: (preserveNamed: Boolean) -> Unit = {},
    onDownloadSmartSearchModel: (forceOnCellular: Boolean) -> Unit = {},
    onIndexSmartSearchNow: () -> Unit = {},
    onRebuildSmartSearchIndex: () -> Unit = {},
    onDeleteSmartSearchModelAndIndex: () -> Unit = {},
    instantMessagesEnabled: Boolean = true,
    realtimeConnected: Boolean = false,
    onSetInstantMessages: (Boolean) -> Unit = {},
    onSendTestNotification: suspend () -> String = { "" },
    onLogout: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(UploadNotifications.canPostNotifications(context)) }
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var batteryUnrestricted by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    // Re-check after returning from system notification / battery settings
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = UploadNotifications.canPostNotifications(context)
        batteryUnrestricted = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
        onPauseOrDispose { }
    }
    var showMessageNotificationsSheet by remember { mutableStateOf(false) }
    var pinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showCacheSheet by remember { mutableStateOf(false) }
    var showThumbCacheSheet by remember { mutableStateOf(false) }
    var showCloudPlansSheet by remember { mutableStateOf(false) }
    var cloudBillingYearly by remember { mutableStateOf(false) }
    var showVaultSheet by remember { mutableStateOf(false) }
    var showAppLockSheet by remember { mutableStateOf(false) }
    var showSmartSearchSheet by remember { mutableStateOf(false) }
    var showFreeUpSpaceSheet by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showGridSheet by remember { mutableStateOf(false) }
    var showLegacyFreeUpConfirm by remember { mutableStateOf(false) }
    var pendingDeleteBatch by remember { mutableStateOf<List<ReclaimableLocalItem>>(emptyList()) }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val batch = pendingDeleteBatch
        pendingDeleteBatch = emptyList()
        onSystemLocalCleanupResult(batch, result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        onRefreshCacheStats()
        onScanLocalCleanup(false)
    }

    val isCustomAccent = PIKS_ACCENT_PRESETS.none { it.hex.equals(accentColorHex, ignoreCase = true) }
    val topClearance = LocalTopBarClearance.current
    val bottomClearance = LocalBottomBarClearance.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to c.accent.copy(alpha = if (c.isDark) 0.14f else 0.09f).compositeOver(c.canvas),
                    0.26f to c.accent.copy(alpha = 0.025f).compositeOver(c.canvas),
                    0.52f to c.canvas,
                    1.0f to c.canvas,
                ),
            )
            .verticalScroll(rememberScrollState())
            // Readable column on tablets instead of edge-to-edge rows
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp)
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp + topClearance,
                bottom = 24.dp + bottomClearance,
            ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            color = c.ink,
        )

        // 1. Account Card (with Sanka-style top accent gradient wash)
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(c.accent.copy(alpha = if (c.isDark) 0.16f else 0.10f), Color.Transparent),
                            ),
                        ),
                )
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEditProfileDialog = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clickable(enabled = !uploadingAvatar, onClick = onPickAvatar),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(c.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (uploadingAvatar) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else if (avatarUrl != null) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = user.displayName,
                                    imageLoader = imageLoader,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = FormatUtils.initials(user.displayName),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(c.surfaceRaised)
                                .border(1.dp, c.borderStrong, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Change avatar",
                                tint = c.ink,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = user.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (user.isAdmin) {
                                SettingsStatusBadge("ADMIN", c.accentInk, c.accentSoft)
                            }
                        }
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit profile",
                        tint = c.subtle,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // Subtle cloud storage summary
                val quotaFraction = if (user.quotaBytes > 0L) {
                    (user.usedBytes.toDouble() / user.quotaBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                } else {
                    null
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PiksIconDriveStorage(modifier = Modifier.size(15.dp))
                            Text("Cloud storage", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                        Text(
                            text = if (user.quotaBytes > 0L) {
                                "${FormatUtils.formatBytes(user.usedBytes)} / ${FormatUtils.formatBytes(user.quotaBytes)}"
                            } else {
                                "${FormatUtils.formatBytes(user.usedBytes)} used"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (quotaFraction != null) {
                        LinearProgressIndicator(
                            progress = { maxOf(0.02f, quotaFraction) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = if (quotaFraction > 0.9f) c.danger else c.accent,
                            trackColor = c.border,
                        )
                    }
                }
            }
            }
        }

        // 2. APPEARANCE (Theme + Single-Line Accent Swatches)
        SettingsSectionGroup(title = "APPEARANCE") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompactInlineSelectorRow(
                    label = "Theme",
                    options = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.DARK to "Dark",
                    ),
                    selected = themeMode,
                    onSelect = onSetThemeMode,
                )

                // Accent colors — all 8 presets + custom picker on ONE single compact line
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Accent", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        if (!accentColorHex.equals(SettingsStore.DEFAULT_ACCENT_COLOR_HEX, ignoreCase = true)) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(onClick = onResetAccentColor)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset accent", tint = c.muted, modifier = Modifier.size(13.dp))
                                Text("Reset", style = MaterialTheme.typography.labelSmall, color = c.muted)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PIKS_ACCENT_PRESETS.forEach { preset ->
                            val selected = accentColorHex.equals(preset.hex, ignoreCase = true)
                            val swatchColor = parseAccentColor(preset.hex)
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, c.ink, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable { onSetAccentColorHex(preset.hex) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = preset.name,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (isCustomAccent) c.accent else c.surfaceSubtle)
                                .border(
                                    width = if (isCustomAccent) 2.dp else 1.dp,
                                    color = if (isCustomAccent) c.ink else c.borderStrong,
                                    shape = CircleShape,
                                )
                                .clickable { showCustomAccentDialog = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Colorize,
                                contentDescription = "Custom hex color",
                                tint = if (isCustomAccent) Color.White else c.muted,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

            }

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            // Interface style switch: Material 3 (default) vs Liquid Glass (Sanka style + translucent header)
            val glassIconRotation by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (liquidGlassEnabled) 180f else 0f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                ),
                label = "glassStyleIconRotation",
            )
            val glassIconBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (liquidGlassEnabled) c.accentSoft else c.surfaceSubtle,
                animationSpec = androidx.compose.animation.core.tween(240),
                label = "glassStyleIconBg",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSetLiquidGlassEnabled(!liquidGlassEnabled) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassIconBg)
                        .border(
                            1.dp,
                            if (liquidGlassEnabled) c.accent.copy(alpha = 0.40f) else c.border,
                            RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = liquidGlassEnabled,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.72f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.65f))) togetherWith
                                (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                                    androidx.compose.animation.scaleOut(targetScale = 0.72f))
                        },
                        label = "piksGlassStyleIcon",
                    ) { glassOn ->
                        Icon(
                            imageVector = if (glassOn) Icons.Outlined.AutoAwesome else Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = if (glassOn) c.accent else c.muted,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = if (glassOn) glassIconRotation - 180f else glassIconRotation },
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Liquid Glass", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
                        androidx.compose.animation.AnimatedContent(
                            targetState = liquidGlassEnabled,
                            transitionSpec = {
                                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                                    androidx.compose.animation.scaleIn(initialScale = 0.85f)) togetherWith
                                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                                        androidx.compose.animation.scaleOut(targetScale = 0.85f))
                            },
                            label = "piksGlassModeBadge",
                        ) { glassOn ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (glassOn) c.accentSoft else c.surfaceSubtle)
                                    .border(1.dp, if (glassOn) c.accent.copy(alpha = 0.35f) else c.border, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (glassOn) "Glass" else "Material 3",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (glassOn) c.accentInk else c.muted,
                                )
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = liquidGlassEnabled,
                        label = "piksGlassModeSubtitle",
                    ) { glassOn ->
                        Text(
                            text = if (glassOn) {
                                "Floating auto-collapsing glass bar & frosted header"
                            } else {
                                "Conventional Material 3 bottom bar & frosted header"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                Switch(
                    checked = liquidGlassEnabled,
                    onCheckedChange = onSetLiquidGlassEnabled,
                )
            }

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            val gridSummary = buildString {
                append("${effectiveGridColumns(gridDensity.columns)} columns")
                append(if (gridAspect == GridAspect.PORTRAIT) " · Portrait" else " · Square")
                append(
                    when (gridSpacing) {
                        GridSpacing.NONE -> " · No gaps"
                        GridSpacing.TIGHT -> " · Tight"
                        GridSpacing.NORMAL -> ""
                        GridSpacing.WIDE -> " · Wide gaps"
                    },
                )
                if (roundedGridCorners) append(" · Rounded")
            }
            SettingsNavRow(
                title = "Photo grid",
                subtitle = gridSummary,
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.GridView, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = { showGridSheet = true },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            SettingsMenuRow(
                title = "Places map",
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.Map, tint = c.accent, containerColor = c.accentSoft)
                },
                options = listOf(
                    ThemeMode.SYSTEM to "Match app",
                    ThemeMode.LIGHT to "Light",
                    ThemeMode.DARK to "Dark",
                ),
                selected = mapTheme,
                onSelect = onSetMapTheme,
            )
        }

        // 3. NOTIFICATIONS
        SettingsSectionGroup(title = "NOTIFICATIONS") {
            val notifBadge = when {
                !notificationsAllowed -> Triple("BLOCKED", c.danger, c.dangerSoft)
                realtimeConnected -> Triple("LIVE", c.success, c.successSoft)
                instantMessagesEnabled -> Triple("CONNECTING", c.warning, c.warningSoft)
                else -> Triple("DELAYED", c.subtle, c.surfaceSubtle)
            }
            SettingsNavRow(
                title = "Message Notifications",
                subtitle = when {
                    !notificationsAllowed -> "Blocked in system settings — tap to fix"
                    instantMessagesEnabled -> "Instant alerts for shared album messages"
                    else -> "Checked about every 15 minutes"
                },
                badge = notifBadge,
                leading = {
                    SettingsIconBadge(
                        icon = Icons.Outlined.NotificationsActive,
                        tint = c.accent,
                        containerColor = c.accentSoft,
                    )
                },
                onClick = { showMessageNotificationsSheet = true },
            )
        }

        // 4. BACKUP & STORAGE
        SettingsSectionGroup(title = "BACKUP & STORAGE") {
            SettingsNavRow(
                title = "Background Auto-Backup",
                subtitle = if (backupSettings.autoBackupEnabled) {
                    buildString {
                        append("$backedUpCount backed up")
                        if (backupSettings.uploadQuality == UploadQuality.STORAGE_SAVER) append(" · Storage Saver")
                        if (backupSettings.wifiOnly) append(" · Wi-Fi")
                    }
                } else {
                    "Folders, Storage Saver & upload rules"
                },
                badge = if (backupSettings.autoBackupEnabled) Triple("ON", c.success, c.successSoft) else Triple("OFF", c.subtle, c.surfaceSubtle),
                leading = {
                    SettingsIconBadge(
                        icon = Icons.Outlined.CloudUpload,
                        tint = c.accent,
                        containerColor = c.accentSoft,
                    )
                },
                onClick = onOpenBackupSettings,
            )

            if (user.isAdmin) {
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsNavRow(
                    title = "Administration",
                    subtitle = "Users, quotas, storage & server policies",
                    leading = {
                        SettingsIconBadge(icon = Icons.Outlined.AdminPanelSettings, tint = c.accent, containerColor = c.accentSoft)
                    },
                    onClick = onOpenAdmin,
                )
            }

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            val maxBytes = maxCacheSizeMb.toLong() * 1024L * 1024L
            SettingsNavRow(
                title = "App Media Cache",
                subtitle = if (maxCacheSizeMb == 0) {
                    "Off"
                } else {
                    "${FormatUtils.formatBytes(cacheStats.usedBytes)} used · ${FormatUtils.formatBytes(maxBytes)} max"
                },
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.Storage, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = {
                    onRefreshCacheStats()
                    showCacheSheet = true
                },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            val maxThumbBytes = maxThumbCacheSizeMb.toLong() * 1024L * 1024L
            SettingsNavRow(
                title = "Thumbnail Cache",
                subtitle = if (maxThumbCacheSizeMb == 0) {
                    "Off"
                } else {
                    "${FormatUtils.formatBytes(cacheStats.thumbUsedBytes)} used · ${FormatUtils.formatBytes(maxThumbBytes)} max"
                },
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.Image, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = {
                    onRefreshCacheStats()
                    showThumbCacheSheet = true
                },
            )

        }

        // 5. SECURITY & PRIVACY
        SettingsSectionGroup(title = "SECURITY & PRIVACY") {
            val vaultBadge = when (vaultStatus) {
                VaultStatus.UNLOCKED -> Triple("UNLOCKED", c.success, c.successSoft)
                VaultStatus.LOCKED -> Triple("LOCKED", c.warning, c.warningSoft)
                VaultStatus.NOT_SETUP -> Triple("OFF", c.subtle, c.surfaceSubtle)
                VaultStatus.LOADING -> null
            }
            SettingsNavRow(
                title = "Encryption Vault",
                subtitle = when (vaultStatus) {
                    VaultStatus.UNLOCKED -> "Zero-knowledge AES-256-GCM active"
                    VaultStatus.LOCKED -> "Tap to unlock or manage vault settings"
                    VaultStatus.NOT_SETUP -> "Set up zero-knowledge encryption"
                    VaultStatus.LOADING -> "Checking vault…"
                },
                badge = vaultBadge,
                leading = {
                    SettingsIconBadge(
                        icon = if (vaultStatus == VaultStatus.LOCKED) Icons.Outlined.Lock else Icons.Outlined.Shield,
                        tint = c.accent,
                        containerColor = c.accentSoft,
                    )
                },
                onClick = {
                    if (vaultStatus == VaultStatus.NOT_SETUP) {
                        onOpenVaultSetup()
                    } else {
                        showVaultSheet = true
                    }
                },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            SettingsNavRow(
                title = "App & Vault Lock",
                subtitle = if (appLockSettings.enabled) {
                    buildString {
                        append("PIN")
                        if (appLockSettings.biometricEnabled && canUseBiometrics) append(" & Biometrics")
                        append(" · Unlocks App & Vault")
                        append(
                            when (appLockSettings.timeoutSeconds) {
                                0 -> " · Immediate"
                                30 -> " · After 30s"
                                60 -> " · After 1m"
                                else -> " · After 5m"
                            },
                        )
                    }
                } else {
                    "PIN & biometric unlock for App & Vault"
                },
                badge = if (appLockSettings.enabled) Triple("ON", c.accentInk, c.accentSoft) else Triple("OFF", c.subtle, c.surfaceSubtle),
                leading = {
                    SettingsIconBadge(
                        icon = Icons.Outlined.PhoneAndroid,
                        tint = c.accent,
                        containerColor = c.accentSoft,
                    )
                },
                onClick = {
                    if (!appLockSettings.enabled) {
                        pinDialogMode = PinDialogMode.SETUP
                    } else {
                        showAppLockSheet = true
                    }
                },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            val ssSubtitle = if (!smartSearchEnabled) {
                "Opt-in on-device AI & text search (uncensored)"
            } else {
                when (val ms = smartSearchUiState.modelState) {
                    is SmartSearchModelState.Downloading -> "Downloading model · ${(ms.progress * 100f).toInt()}%"
                    is SmartSearchModelState.Ready -> if (smartSearchUiState.indexingActive) {
                        "Indexing items (${smartSearchUiState.indexingCompleted}/${smartSearchUiState.indexingTotal})…"
                    } else {
                        "Ready · ${smartSearchUiState.indexedCount} items · ${FormatUtils.formatBytes(smartSearchUiState.indexSizeBytes)} index"
                    }
                    is SmartSearchModelState.Failed -> ms.message
                    is SmartSearchModelState.NotDownloaded -> "Model not downloaded yet (~86 MB)"
                }
            }
            val ssBadge = if (!smartSearchEnabled) {
                Triple("OFF", c.subtle, c.surfaceSubtle)
            } else {
                when (val ms = smartSearchUiState.modelState) {
                    is SmartSearchModelState.Ready -> Triple("ON", c.success, c.successSoft)
                    is SmartSearchModelState.Downloading -> Triple("${(ms.progress * 100f).toInt()}%", c.accentInk, c.accentSoft)
                    is SmartSearchModelState.Failed -> Triple("WAIT", c.warning, c.warningSoft)
                    is SmartSearchModelState.NotDownloaded -> Triple("GET", c.accentInk, c.accentSoft)
                }
            }
            SettingsNavRow(
                title = "Smart Search & People",
                subtitle = ssSubtitle,
                badge = ssBadge,
                leading = {
                    SettingsIconBadge(
                        icon = Icons.Outlined.AutoAwesome,
                        tint = c.accent,
                        containerColor = c.accentSoft,
                    )
                },
                onClick = { showSmartSearchSheet = true },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            SettingsNavRow(
                title = "Account Password",
                subtitle = "Change your sign-in password",
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.Key, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = { showChangePasswordDialog = true },
            )
        }

        // 6. ABOUT
        SettingsSectionGroup(title = "ABOUT") {
            val isPiksCloud = SettingsStore.isCloudServerUrl(serverUrl)
            val displayServer = SettingsStore.displayServerLabel(serverUrl)
            val currentTier = user.subscriptionTier.lowercase()
            val effectiveGrantedBytes: Long? = when {
                user.isAdmin -> null
                user.adminGrantedQuotaBytes != null -> user.adminGrantedQuotaBytes
                currentTier == "free" && (user.quotaBytes == 0L || (defaultFreeQuotaBytes > 0L && user.quotaBytes > defaultFreeQuotaBytes)) ->
                    user.quotaBytes
                else -> null
            }
            if (isPiksCloud || user.isAdmin) {
                val freeQuotaLabel = if (user.quotaBytes > 0L) {
                    com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(user.quotaBytes)
                } else {
                    "Unlimited"
                }
                val tierLabel = if (user.isAdmin) {
                    val adminCap = if (user.quotaBytes > 0L) {
                        com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(user.quotaBytes)
                    } else {
                        "Unlimited"
                    }
                    "Admin · $adminCap"
                } else {
                    when (currentTier) {
                        "starter" -> "Starter · 50 GB"
                        "plus" -> "Plus · 100 GB"
                        "pro" -> "Pro · 250 GB"
                        "proplus" -> "Pro+ · 500 GB"
                        "max" -> "Max · 1 TB"
                        else -> if (effectiveGrantedBytes != null) {
                            val lbl = if (effectiveGrantedBytes == 0L) {
                                "Unlimited"
                            } else {
                                com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(effectiveGrantedBytes)
                            }
                            "Granted · $lbl free"
                        } else {
                            "Free · $freeQuotaLabel"
                        }
                    }
                }
                val planBadge: Triple<String, Color, Color>? = when {
                    user.isAdmin -> Triple("ADMIN", c.accentInk, c.accentSoft)
                    effectiveGrantedBytes != null && currentTier == "free" -> Triple("GRANTED", c.success, c.successSoft)
                    else -> null
                }
                SettingsNavRow(
                    title = "Piks Cloud Plan",
                    subtitle = "$tierLabel · View storage tiers",
                    badge = planBadge,
                    leading = {
                        SettingsIconBadge(icon = Icons.Outlined.CloudUpload, tint = c.accent, containerColor = c.accentSoft)
                    },
                    onClick = { showCloudPlansSheet = true },
                )

                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))
            }
            SettingsNavRow(
                title = "Server",
                subtitle = displayServer,
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.Dns, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = { showFolderDialog = true },
            )

            HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

            SettingsNavRow(
                title = "Run Setup Wizard Again",
                subtitle = "Revisit Vault, Auto-Backup & App Lock setup",
                leading = {
                    SettingsIconBadge(icon = Icons.Outlined.AutoFixHigh, tint = c.accent, containerColor = c.accentSoft)
                },
                onClick = onRunSetupWizardAgain,
            )

            if (diagnostics != null) {
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 16.dp))

                SettingsNavRow(
                    title = "Diagnostics",
                    subtitle = "Recent app events you can copy or share",
                    leading = {
                        SettingsIconBadge(icon = Icons.Outlined.BugReport, tint = c.accent, containerColor = c.accentSoft)
                    },
                    onClick = { showDiagnosticsSheet = true },
                )
            }
        }

        // Sign out stands on its own so it is never tapped by accident inside a list
        OutlinedButton(
            onClick = { showSignOutConfirm = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, c.danger.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.danger),
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign out", style = MaterialTheme.typography.labelLarge)
        }

        // Subtle version footer
        Text(
            text = "Piks v${BuildConfig.VERSION_NAME} · @${user.username}",
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        )
    }

    // --- Focused Sub-Sheets & Dialogs ---

    if (showGridSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGridSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Photo grid", style = MaterialTheme.typography.titleLarge, color = c.ink)
                // Counts match what the grid shows here: wider screens (tablets, landscape) fit more columns
                PhotoGridPreview(
                    columns = effectiveGridColumns(gridDensity.columns),
                    portrait = gridAspect == GridAspect.PORTRAIT,
                    spacing = gridSpacing,
                    rounded = roundedGridCorners,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Columns",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                    )
                    PiksSegmentedBar(
                        options = listOf(
                            GridDensity.LARGE,
                            GridDensity.COMFORTABLE,
                            GridDensity.COMPACT,
                            GridDensity.CONDENSED,
                            GridDensity.DENSE,
                            GridDensity.ULTRA,
                            GridDensity.MICRO,
                        ).map { it to effectiveGridColumns(it.columns).toString() },
                        selected = gridDensity,
                        onSelect = onSetGridDensity,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Album columns",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                    )
                    PiksSegmentedBar(
                        options = listOf(1, 2, 3, 4).map { it to effectiveGridColumns(it).toString() },
                        selected = albumGridColumns.coerceIn(1, 4),
                        onSelect = onSetAlbumGridColumns,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                CompactInlineSelectorRow(
                    label = "Tile shape",
                    options = listOf(
                        GridAspect.SQUARE to "Square",
                        GridAspect.PORTRAIT to "Portrait",
                    ),
                    selected = gridAspect,
                    onSelect = onSetGridAspect,
                )
                CompactInlineSelectorRow(
                    label = "Spacing",
                    options = listOf(
                        GridSpacing.NONE to "None",
                        GridSpacing.TIGHT to "Tight",
                        GridSpacing.NORMAL to "Normal",
                        GridSpacing.WIDE to "Wide",
                    ),
                    selected = gridSpacing,
                    onSelect = onSetGridSpacing,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Rounded corners", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Switch(checked = roundedGridCorners, onCheckedChange = onSetRoundedGridCorners)
                }
            }
        }
    }

    if (showMessageNotificationsSheet) {
        MessageNotificationsSheet(
            permissionGranted = notificationsAllowed,
            batteryUnrestricted = batteryUnrestricted,
            instantEnabled = instantMessagesEnabled,
            connected = realtimeConnected,
            onSetInstant = onSetInstantMessages,
            onSendTest = onSendTestNotification,
            onDismiss = { showMessageNotificationsSheet = false },
        )
    }

    if (showDiagnosticsSheet && diagnostics != null) {
        var entries by remember { mutableStateOf(diagnostics.snapshot()) }
        val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
        ModalBottomSheet(
            onDismissRequest = { showDiagnosticsSheet = false },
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
                    Column {
                        Text("Diagnostics", style = MaterialTheme.typography.titleLarge, color = c.ink)
                        Text(
                            text = "Piks v${BuildConfig.VERSION_NAME} · ${entries.size} events",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { entries = diagnostics.snapshot() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh logs", tint = c.muted)
                        }
                        IconButton(
                            onClick = {
                                val text = diagnostics.exportText()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Piks Diagnostics", text))
                                Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy logs", tint = c.accent)
                        }
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Piks Android Diagnostics v${BuildConfig.VERSION_NAME}")
                                    putExtra(Intent.EXTRA_TEXT, diagnostics.exportText())
                                }
                                context.startActivity(Intent.createChooser(intent, "Share diagnostics"))
                            },
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share logs", tint = c.accent)
                        }
                        IconButton(
                            onClick = {
                                diagnostics.clear()
                                entries = emptyList()
                            },
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear logs", tint = c.danger)
                        }
                    }
                }

                HorizontalDivider(color = c.border)

                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No diagnostic events recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = entry.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = timeFmt.format(Date(entry.timestampMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = c.subtle,
                                    )
                                }
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = c.ink,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showCacheSheet) {
        val maxBytes = maxCacheSizeMb.toLong() * 1024L * 1024L
        val usageFraction = if (maxBytes > 0L) {
            (cacheStats.usedBytes.toDouble() / maxBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        ModalBottomSheet(
            onDismissRequest = { showCacheSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("App Media Cache", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "Viewed photos & video chunks are cached locally so replays don't re-download or re-decrypt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Used: ${FormatUtils.formatBytes(cacheStats.usedBytes)}", style = MaterialTheme.typography.labelMedium, color = c.ink)
                        Text(
                            if (maxCacheSizeMb == 0) "Cache Off" else "Limit: ${FormatUtils.formatBytes(maxBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.subtle,
                        )
                    }
                    if (maxCacheSizeMb > 0) {
                        LinearProgressIndicator(
                            progress = { usageFraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.accent,
                            trackColor = c.border,
                        )
                    }
                    if (cacheStats.vaultBytes > 0L) {
                        Text(
                            text = "Includes ${FormatUtils.formatBytes(cacheStats.vaultBytes)} decrypted Vault cache (wiped automatically when Vault locks).",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Maximum cache size", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    PiksSegmentedBar(
                        options = listOf(0 to "Off", 256 to "256M", 512 to "512M", 1024 to "1G", 2048 to "2G", 5120 to "5G"),
                        selected = maxCacheSizeMb,
                        onSelect = onSetMaxCacheSizeMb,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PiksSecondaryButton(
                    text = "Clear Cache (${FormatUtils.formatBytes(cacheStats.usedBytes)})",
                    enabled = cacheStats.usedBytes > 0L,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClearCache,
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showThumbCacheSheet) {
        val maxThumbBytes = maxThumbCacheSizeMb.toLong() * 1024L * 1024L
        val thumbUsageFraction = if (maxThumbBytes > 0L) {
            (cacheStats.thumbUsedBytes.toDouble() / maxThumbBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
        ModalBottomSheet(
            onDismissRequest = { showThumbCacheSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Thumbnail Cache", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "Dedicated cache for gallery thumbnails so streaming videos or full-size photos never evict them. Encrypted thumbnails stay cached as ciphertext across Vault locks and decrypt instantly on unlock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Used: ${FormatUtils.formatBytes(cacheStats.thumbUsedBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                        )
                        Text(
                            if (maxThumbCacheSizeMb == 0) "Cache Off" else "Limit: ${FormatUtils.formatBytes(maxThumbBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.subtle,
                        )
                    }
                    if (maxThumbCacheSizeMb > 0) {
                        LinearProgressIndicator(
                            progress = { thumbUsageFraction },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.accent,
                            trackColor = c.border,
                        )
                    }
                    if (cacheStats.thumbCipherBytes > 0L) {
                        Text(
                            text = "Includes ${FormatUtils.formatBytes(cacheStats.thumbCipherBytes)} encrypted thumbnail ciphertext (safe while Vault is locked).",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Maximum thumbnail cache size", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    PiksSegmentedBar(
                        options = listOf(0 to "Off", 50 to "50M", 100 to "100M", 250 to "250M", 500 to "500M", 1024 to "1G"),
                        selected = maxThumbCacheSizeMb,
                        onSelect = onSetMaxThumbCacheSizeMb,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PiksSecondaryButton(
                    text = "Clear Thumbnail Cache (${FormatUtils.formatBytes(cacheStats.thumbUsedBytes)})",
                    enabled = cacheStats.thumbUsedBytes > 0L,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClearThumbCache,
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showCloudPlansSheet) {
        val currentTier = user.subscriptionTier.lowercase()
        val effectiveGrantedBytes: Long? = when {
            user.isAdmin -> null
            user.adminGrantedQuotaBytes != null -> user.adminGrantedQuotaBytes
            currentTier == "free" && (user.quotaBytes == 0L || (defaultFreeQuotaBytes > 0L && user.quotaBytes > defaultFreeQuotaBytes)) ->
                user.quotaBytes
            else -> null
        }
        val freeQuotaLabel = com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(defaultFreeQuotaBytes)
        data class PaidTierRow(
            val id: String,
            val title: String,
            val tagline: String,
            val monthly: String,
            val yearly: String,
            val icon: ImageVector,
            val accentColor: Color,
            val recommended: Boolean = false,
        )
        val paidTiers = listOf(
            PaidTierRow("starter", "Starter · 50 GB", "Everyday backup for your favorite moments", "$1.99 / mo", "$19.90 / yr", Icons.Outlined.Cloud, Color(0xFF0E7490)),
            PaidTierRow("plus", "Plus · 100 GB", "For growing personal photo libraries", "$2.99 / mo", "$29.90 / yr", Icons.Outlined.CloudUpload, Color(0xFF2979FF)),
            PaidTierRow("pro", "Pro · 250 GB", "Best value for photos & videos", "$5.49 / mo", "$54.90 / yr", Icons.Outlined.AutoAwesome, Color(0xFF6366F1), recommended = true),
            PaidTierRow("proplus", "Pro+ · 500 GB", "For heavy photo & 4K video libraries", "$7.99 / mo", "$79.90 / yr", Icons.Outlined.Bolt, Color(0xFF059669)),
            PaidTierRow("max", "Max · 1 TB", "Massive encrypted archive for everything", "$10.99 / mo", "$109.90 / yr", Icons.Outlined.WorkspacePremium, Color(0xFFF59E0B)),
        )
        ModalBottomSheet(
            onDismissRequest = { showCloudPlansSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Piks Cloud Storage Plans", style = MaterialTheme.typography.titleLarge, color = c.ink)
                PiksCloudPlansHeroGraphic()
                Text(
                    text = "All plans include end-to-end zero-knowledge encryption, shared albums, and access on iOS, Android & Web.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )

                PiksSegmentedBar(
                    options = listOf(false to "Monthly", true to "Yearly · 2 mos free"),
                    selected = cloudBillingYearly,
                    onSelect = { cloudBillingYearly = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (user.isAdmin) {
                    val adminCap = if (user.quotaBytes > 0L) {
                        com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(user.quotaBytes)
                    } else {
                        "Unlimited Storage"
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.accentSoft)
                            .border(1.5.dp, c.accent, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Admin · $adminCap", style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Text("ADMIN", style = MaterialTheme.typography.labelSmall, color = c.accentInk, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "Administrator account — full cloud storage managed directly on your server.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                } else if (effectiveGrantedBytes != null) {
                    val grantLabel = if (effectiveGrantedBytes == 0L) {
                        "Unlimited"
                    } else {
                        com.piks.android.data.api.SetupStatusResponse.formatCompactQuota(effectiveGrantedBytes)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.successSoft)
                            .border(1.5.dp, c.success.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Free Grant · $grantLabel", style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Text("GRANTED", style = MaterialTheme.typography.labelSmall, color = c.success, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = if (effectiveGrantedBytes == 0L) {
                                    "You were granted unlimited storage for free. You can still upgrade to a paid plan anytime."
                                } else {
                                    "You were granted $grantLabel for free. You can still upgrade to a paid plan anytime."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                } else {
                    val isFreeCurrent = currentTier == "free"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isFreeCurrent) c.accentSoft else c.surfaceSubtle)
                            .border(
                                width = if (isFreeCurrent) 1.5.dp else 1.dp,
                                color = if (isFreeCurrent) c.accent else c.border,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Free · $freeQuotaLabel", style = MaterialTheme.typography.titleSmall, color = c.ink)
                                if (isFreeCurrent) {
                                    Text("CURRENT", style = MaterialTheme.typography.labelSmall, color = c.accent, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("$0 · Included with Piks Cloud sign-up", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                    }
                }

                paidTiers.forEach { tier ->
                    val isCurrent = !user.isAdmin && currentTier == tier.id
                    val priceText = if (cloudBillingYearly) tier.yearly else tier.monthly
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) c.accentSoft else c.surfaceSubtle)
                            .border(
                                width = if (isCurrent || tier.recommended) 1.5.dp else 1.dp,
                                color = if (isCurrent) c.accent else if (tier.recommended) tier.accentColor.copy(alpha = 0.75f) else c.border,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(tier.accentColor, tier.accentColor.copy(alpha = 0.68f)),
                                        ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(tier.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(tier.title, style = MaterialTheme.typography.titleSmall, color = c.ink)
                                    if (tier.recommended && !isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(tier.accentColor)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                "BEST VALUE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                                Text(tier.tagline, style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                            if (isCurrent) {
                                SettingsStatusBadge("CURRENT", c.accentInk, c.accentSoft)
                            } else {
                                AnimatedContent(
                                    targetState = priceText,
                                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                                    label = "tier_price",
                                ) { shown ->
                                    Text(shown, style = MaterialTheme.typography.labelLarge, color = c.ink, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "In-app subscription upgrades are live on iOS App Store; Google Play Billing coming soon.",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showVaultSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVaultSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Zero-Knowledge Vault", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (vaultStatus == VaultStatus.LOCKED) {
                        PiksPrimaryButton(
                            text = "Unlock Vault",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showVaultSheet = false
                                onOpenVaultUnlock()
                            },
                        )
                    } else if (vaultStatus == VaultStatus.UNLOCKED) {
                        PiksSecondaryButton(
                            text = "Lock Now",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onLockVault()
                                showVaultSheet = false
                            },
                        )
                        if (!(user.authKeyVersion == 1 && user.hasPassword)) {
                            PiksSecondaryButton(
                                text = "Change Passphrase",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showVaultSheet = false
                                    onOpenRotatePassphrase()
                                },
                            )
                        }
                    }
                }
                if (vaultStatus == VaultStatus.UNLOCKED && user.authKeyVersion == 1 && user.hasPassword) {
                    Text(
                        text = "Your Vault key is automatically synced with your account password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }

                HorizontalDivider(color = c.border)
                if (user.requireEncryption) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("End-to-End Encryption", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text(
                                "Always on for all uploads (managed by server admin)",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                        }
                        Text(
                            "Enforced",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.success,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    SettingsSwitchRow(
                        title = "Encrypt uploads by default",
                        subtitle = "Use PIKS1 encryption for manual uploads",
                        checked = user.encryptByDefault,
                        onCheckedChange = { onUpdateProfile(null, it, null) },
                    )
                }
                HorizontalDivider(color = c.border)
                Text(
                    text = "Vault unlock is unified with App & Vault Lock. Enable PIN or Biometrics under App & Vault Lock to protect access to Piks and your encrypted media.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showAppLockSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAppLockSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("App & Vault Lock", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "One unlock secures both Piks and your zero-knowledge Encryption Vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Unlock with Biometrics", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        Text(
                            text = if (canUseBiometrics) "Fingerprint or face unlock for App & Vault" else "No biometrics enrolled on device",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                    Switch(
                        checked = appLockSettings.biometricEnabled && canUseBiometrics,
                        enabled = canUseBiometrics,
                        onCheckedChange = onSetBiometricUnlock,
                    )
                }
                HorizontalDivider(color = c.border)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lock after leaving app", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    PiksSegmentedBar(
                        options = listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m"),
                        selected = appLockSettings.timeoutSeconds,
                        onSelect = onSetAppLockTimeout,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PiksSecondaryButton(
                        text = "Change PIN",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showAppLockSheet = false
                            pinDialogMode = PinDialogMode.CHANGE
                        },
                    )
                    PiksSecondaryButton(
                        text = "Lock Now",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showAppLockSheet = false
                            onLockAppNow()
                        },
                    )
                }
                PiksPrimaryButton(
                    text = "Disable App Lock",
                    danger = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        showAppLockSheet = false
                        pinDialogMode = PinDialogMode.DISABLE_VERIFY
                    },
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showSmartSearchSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSmartSearchSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                var showRegroupDialog by remember { mutableStateOf(false) }

                Text("Smart Search & People", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "Search your photos and videos by objects, scenes, or text inside them. Everything runs privately on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Smart Private Search", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
                        Text("Private on-device search for photos & videos", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                    }
                    Switch(
                        checked = smartSearchEnabled,
                        onCheckedChange = onSetSmartSearchEnabled,
                    )
                }

                HorizontalDivider(color = c.border)

                when (val ms = smartSearchUiState.modelState) {
                    is SmartSearchModelState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ms.stage, style = MaterialTheme.typography.bodySmall, color = c.muted)
                            LinearProgressIndicator(
                                progress = { ms.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = c.accent,
                                trackColor = c.surfaceSubtle,
                            )
                        }
                    }
                    is SmartSearchModelState.Ready -> {
                        Text(
                            text = "Ready · ${smartSearchUiState.indexedCount} items indexed (${FormatUtils.formatBytes(smartSearchUiState.diskUsageBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.success,
                        )
                    }
                    is SmartSearchModelState.Failed -> {
                        Text(ms.message, style = MaterialTheme.typography.bodySmall, color = c.warning)
                        PiksSecondaryButton(
                            text = "Download Now",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onDownloadSmartSearchModel(true) },
                        )
                    }
                    is SmartSearchModelState.NotDownloaded -> {
                        Text(
                            text = "One-time download (~86 MB) stored locally on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        PiksPrimaryButton(
                            text = "Download Search Model (~86 MB)",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onDownloadSmartSearchModel(true) },
                        )
                    }
                }

                if (!smartSearchUiState.lastError.isNullOrBlank()) {
                    Text(
                        text = smartSearchUiState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warning,
                    )
                }

                // Local Search Index Storage Size & Configurable Cap
                val maxIdxBytes = maxSearchIndexSizeMb.toLong() * 1024L * 1024L
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Search Index Limit", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (maxIdxBytes > 0L) {
                                "${FormatUtils.formatBytes(smartSearchUiState.indexSizeBytes)} / ${FormatUtils.formatBytes(maxIdxBytes)}"
                            } else {
                                "${FormatUtils.formatBytes(smartSearchUiState.indexSizeBytes)} · Unlimited"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (maxIdxBytes > 0L) {
                        val frac = (smartSearchUiState.indexSizeBytes.toFloat() / maxIdxBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { if (smartSearchUiState.indexSizeBytes > 0L) maxOf(0.02f, frac) else 0f },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (frac > 0.9f) c.warning else c.accent,
                            trackColor = c.surfaceSubtle,
                        )
                    }
                    PiksSegmentedBar(
                        options = listOf(
                            10 to "10 MB",
                            25 to "25 MB",
                            50 to "50 MB",
                            100 to "100 MB",
                            0 to "Max",
                        ),
                        selected = maxSearchIndexSizeMb,
                        onSelect = onSetMaxSearchIndexSizeMb,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (smartSearchUiState.indexingActive) {
                    val total = smartSearchUiState.indexingTotal.coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { (smartSearchUiState.indexingCompleted.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = c.accent,
                            trackColor = c.surfaceSubtle,
                        )
                        Text(
                            text = "Indexing on device: ${smartSearchUiState.indexingCompleted} / ${smartSearchUiState.indexingTotal} items",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                } else if (smartSearchEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PiksSecondaryButton(
                                text = "Index New Items",
                                modifier = Modifier.weight(1f),
                                onClick = onIndexSmartSearchNow,
                            )
                            if (smartSearchUiState.indexedCount > 0) {
                                PiksSecondaryButton(
                                    text = "Full Rescan",
                                    modifier = Modifier.weight(1f),
                                    onClick = onRebuildSmartSearchIndex,
                                )
                            }
                        }
                        Text(
                            text = "Index New Items scans only new photos & videos. Full Rescan re-indexes your entire library.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.subtle,
                        )
                    }
                }

                HorizontalDivider(color = c.border)

                // Plain-English People & Face Grouping Sensitivity Controls
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "People & Face Grouping",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Choose how strict face matching should be. Named people and their cover photos sync end-to-end encrypted with your account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    PiksSegmentedBar(
                        options = FaceGroupingStrictness.entries.map { it to it.label },
                        selected = faceGroupingStrictness,
                        onSelect = onSetFaceGroupingStrictness,
                    )
                    Text(
                        text = faceGroupingStrictness.hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Match faces wearing masks or glasses",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Matches eyes & forehead when lower face is covered. Turn off for stricter separation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                        }
                        Switch(
                            checked = faceMatchAccessories,
                            onCheckedChange = onSetFaceMatchAccessories,
                        )
                    }
                    PiksSecondaryButton(
                        text = "Re-group People…",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showRegroupDialog = true },
                    )
                    Text(
                        text = "Keeps your existing named people by default, or lets you start fresh from scratch.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                }

                if (showRegroupDialog) {
                    AlertDialog(
                        onDismissRequest = { showRegroupDialog = false },
                        containerColor = c.surface,
                        title = { Text("Re-group People", style = MaterialTheme.typography.titleLarge, color = c.ink) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "How would you like to re-group faces with your current settings?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )
                                PiksPrimaryButton(
                                    text = "Keep Existing Names",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        showRegroupDialog = false
                                        onRegroupPeopleNow(true)
                                    },
                                )
                                Text(
                                    text = "Keeps all named people, custom covers, and learned face profiles, and re-groups unnamed faces.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                )
                                PiksSecondaryButton(
                                    text = "Start Fresh (Clear All Names)",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        showRegroupDialog = false
                                        onRegroupPeopleNow(false)
                                    },
                                )
                                Text(
                                    text = "Removes all existing names and groups, then re-detects every face from scratch.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.danger,
                                )
                            }
                        },
                        confirmButton = {},
                        dismissButton = {
                            TextButton(onClick = { showRegroupDialog = false }) { Text("Cancel", color = c.muted) }
                        },
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showCustomAccentDialog) {
        var hexDraft by remember(accentColorHex) { mutableStateOf(accentColorHex) }
        val previewColor = parseAccentColor(hexDraft)
        val validHex = SettingsStore.normalizeAccentHex(hexDraft)
        AlertDialog(
            onDismissRequest = { showCustomAccentDialog = false },
            containerColor = c.surfaceRaised,
            shape = RoundedCornerShape(10.dp),
            title = { Text("Custom Accent Color", style = MaterialTheme.typography.titleLarge, color = c.ink) },
            text = {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, c.borderStrong, CircleShape),
                    )
                    PiksTextField(
                        value = hexDraft,
                        onValueChange = { hexDraft = it.uppercase().take(7) },
                        label = "Hex color",
                        placeholder = "#448AFF",
                        modifier = Modifier.weight(1f),
                    )
                }
            },
            confirmButton = {
                PiksPrimaryButton(
                    text = "Apply",
                    enabled = validHex != null,
                    onClick = {
                        validHex?.let { onSetAccentColorHex(it) }
                        showCustomAccentDialog = false
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showCustomAccentDialog = false }) { Text("Cancel", color = c.muted) }
            },
        )
    }

    if (showFolderDialog) {
        val userFolder = user.username.lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            containerColor = c.surfaceRaised,
            shape = RoundedCornerShape(10.dp),
            title = { Text("Server & storage", style = MaterialTheme.typography.titleLarge, color = c.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = SettingsStore.displayServerLabel(serverUrl),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Your uploads are organized under your username folder in the configured storage directory:",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.border, RoundedCornerShape(6.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = buildString {
                                appendLine("$userFolder/")
                                appendLine("├── 2026/12/")
                                appendLine("│   └── a1b2c3d4_photo.jpg")
                                appendLine("└── vault/2026/12/")
                                appendLine("    ├── <uuid>.piks.enc")
                                append("    └── <uuid>.thumb.piks.enc")
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = c.ink,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("Close", color = c.accent) }
            },
        )
    }

    if (showFreeUpSpaceSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                if (localCleanupProgress == null) {
                    onClearLocalCleanupSummary()
                    showFreeUpSpaceSheet = false
                }
            },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Free Up Device Space", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text(
                    text = "Removes local copies from your phone for photos and videos already safely backed up to Piks. Your cloud copies remain untouched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )

                // Live progress bar while removing or verifying
                localCleanupProgress?.let { prog ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = prog.stage,
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (prog.total > 0 && prog.processed > 0 && prog.processed < prog.total) {
                            LinearProgressIndicator(
                                progress = { (prog.processed.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = c.accent,
                                trackColor = c.border,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = c.accent,
                                trackColor = c.border,
                            )
                        }
                    }
                }

                // Post-cleanup confirmation summary card with exact photo & video counts
                localCleanupSummary?.let { summary ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.successSoft)
                            .border(1.dp, c.success.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Cleanup complete",
                            tint = c.success,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Freed ${FormatUtils.formatBytes(summary.bytesFreed)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${summary.photosDeleted} ${if (summary.photosDeleted == 1) "photo" else "photos"} and " +
                                    "${summary.videosDeleted} ${if (summary.videosDeleted == 1) "video" else "videos"} deleted from this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink,
                            )
                            Text(
                                text = "Your cloud copies remain safely stored on Piks.",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                        }
                    }
                }

                if (localCleanupProgress == null) {
                    if (scanningLocalCleanup) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = c.accent)
                        }
                    } else if (localCleanupScan.items.isEmpty()) {
                        if (localCleanupSummary == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .padding(16.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("All clean!", style = MaterialTheme.typography.titleSmall, color = c.ink)
                                    Text(
                                        text = "There are no backed-up local files remaining on this device to remove.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                    )
                                }
                            }
                        }
                        PiksPrimaryButton(
                            text = "Done",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onClearLocalCleanupSummary()
                                showFreeUpSpaceSheet = false
                            },
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = FormatUtils.formatBytes(localCleanupScan.totalBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.ink,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${localCleanupScan.photoCount} ${if (localCleanupScan.photoCount == 1) "photo" else "photos"} · " +
                                    "${localCleanupScan.videoCount} ${if (localCleanupScan.videoCount == 1) "video" else "videos"} ready to remove",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }

                        val batch = localCleanupScan.items.take(100)
                        val batchBytes = batch.sumOf { it.sizeBytes }
                        PiksPrimaryButton(
                            text = if (localCleanupScan.items.size > 100) {
                                "Free Up Next 100 (${FormatUtils.formatBytes(batchBytes)})"
                            } else {
                                "Free Up ${FormatUtils.formatBytes(batchBytes)}"
                            },
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    try {
                                        pendingDeleteBatch = batch
                                        onStartSystemLocalCleanup(batch.size)
                                        onSuppressNextAppLock()
                                        val pi = MediaStore.createDeleteRequest(
                                            context.contentResolver,
                                            batch.map { it.uri },
                                        )
                                        deleteRequestLauncher.launch(
                                            IntentSenderRequest.Builder(pi.intentSender).build(),
                                        )
                                    } catch (_: Exception) {
                                        pendingDeleteBatch = emptyList()
                                        onSystemLocalCleanupResult(emptyList(), false)
                                    }
                                } else {
                                    showLegacyFreeUpConfirm = true
                                }
                            },
                        )

                        PiksSecondaryButton(
                            text = "Rescan Device",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onScanLocalCleanup(true) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showLegacyFreeUpConfirm) {
        PiksConfirmDialog(
            title = "Free up ${FormatUtils.formatBytes(localCleanupScan.totalBytes)}?",
            description = "Delete ${localCleanupScan.items.size} backed-up items from this device? Cloud copies on Piks remain untouched.",
            confirmLabel = "Delete Local Copies",
            danger = true,
            onConfirm = {
                showLegacyFreeUpConfirm = false
                onDeleteLegacyLocalCleanup()
            },
            onDismiss = { showLegacyFreeUpConfirm = false },
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialDisplayName = user.displayName,
            hasAvatar = user.hasAvatar,
            onPickAvatar = {
                showEditProfileDialog = false
                onPickAvatar()
            },
            onRemoveAvatar = {
                onDeleteAvatar()
                showEditProfileDialog = false
            },
            onSave = { newName ->
                onUpdateProfile(newName, null, null)
                showEditProfileDialog = false
            },
            onDismiss = { showEditProfileDialog = false },
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onSubmit = { current, next, onDone ->
                onChangePassword(current, next) {
                    onDone()
                    showChangePasswordDialog = false
                }
            },
            onDismiss = { showChangePasswordDialog = false },
        )
    }

    if (showSignOutConfirm) {
        PiksConfirmDialog(
            title = "Sign out of Piks?",
            description = "Your session cookie and local Vault keys will be cleared from this device. Background auto-backup will pause until you sign back in.",
            confirmLabel = "Sign Out",
            danger = true,
            onConfirm = {
                showSignOutConfirm = false
                onLogout()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }

    pinDialogMode?.let { mode ->
        AppLockPinDialog(
            mode = mode,
            onVerifyCurrentPin = onVerifyAppLockPin,
            onSetNewPin = { newPin ->
                if (mode == PinDialogMode.SETUP) {
                    onEnableAppLockWithPin(newPin)
                } else {
                    onChangeAppLockPin(newPin)
                }
                pinDialogMode = null
            },
            onDisableConfirmed = {
                onDisableAppLock()
                pinDialogMode = null
            },
            onDismiss = { pinDialogMode = null },
        )
    }
}

@Composable
private fun <T> CompactInlineSelectorRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = c.ink,
            maxLines = 1,
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(c.surfaceSubtle)
                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (value, text) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) c.accentSoft else Color.Transparent)
                        .then(
                            if (active) {
                                Modifier.border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(value) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) c.accentInk else c.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    val c = PiksThemeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Sanka-style top accent gradient wash that adapts live to the selected accent color
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    c.accent.copy(alpha = if (c.isDark) 0.14f else 0.085f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    badge: Triple<String, Color, Color>? = null,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
                badge?.let { (label, fg, bg) -> SettingsStatusBadge(label, fg, bg) }
            }
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = leading,
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = c.subtle,
                modifier = Modifier.size(18.dp),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun SettingsStatusBadge(label: String, fg: Color, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.subtle)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EditProfileDialog(
    initialDisplayName: String,
    hasAvatar: Boolean,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var name by remember { mutableStateOf(initialDisplayName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = { Text("Edit Profile", style = MaterialTheme.typography.titleLarge, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PiksTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Display name",
                    placeholder = "Your name",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PiksSecondaryButton(
                        text = if (hasAvatar) "Change Photo" else "Add Photo",
                        modifier = Modifier.weight(1f),
                        onClick = onPickAvatar,
                    )
                    if (hasAvatar) {
                        TextButton(onClick = onRemoveAvatar) {
                            Text("Remove", color = c.danger)
                        }
                    }
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = "Save",
                enabled = name.trim().isNotEmpty() && name.trim() != initialDisplayName,
                onClick = { onSave(name.trim()) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}

@Composable
private fun ChangePasswordDialog(
    onSubmit: (current: String, newPw: String, onDone: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = { Text("Change Account Password", style = MaterialTheme.typography.titleLarge, color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PiksTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; error = null },
                    label = "Current password",
                    isPassword = true,
                )
                PiksTextField(
                    value = newPw,
                    onValueChange = { newPw = it; error = null },
                    label = "New password",
                    placeholder = "At least 8 characters",
                    isPassword = true,
                )
                PiksTextField(
                    value = confirmPw,
                    onValueChange = { confirmPw = it; error = null },
                    label = "Confirm new password",
                    isPassword = true,
                )
                if (!error.isNullOrBlank()) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = "Update Password",
                enabled = currentPw.isNotEmpty() && newPw.length >= 8 && confirmPw.isNotEmpty(),
                onClick = {
                    if (newPw != confirmPw) {
                        error = "Passwords do not match"
                        return@PiksPrimaryButton
                    }
                    error = null
                    onSubmit(currentPw, newPw) {
                        currentPw = ""
                        newPw = ""
                        confirmPw = ""
                    }
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}

/** Settings row that shows the current choice on the right and opens a dropdown of options. */
@Composable
private fun <T> SettingsMenuRow(
    title: String,
    leading: @Composable () -> Unit,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val c = PiksThemeColors.current
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selected }?.second.orEmpty()
    ListItem(
        modifier = Modifier.clickable { expanded = true },
        headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink) },
        leadingContent = leading,
        trailingContent = {
            // Menu anchored to the current value so it opens right where the user tapped
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedLabel, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    Icon(
                        imageVector = Icons.Outlined.ArrowDropDown,
                        contentDescription = null,
                        tint = c.subtle,
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    options.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            trailingIcon = {
                                if (value == selected) {
                                    Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent)
                                }
                            },
                            onClick = {
                                expanded = false
                                onSelect(value)
                            },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
/** Miniature of the gallery grid that updates live as grid options change. */
@Composable
private fun PhotoGridPreview(
    columns: Int,
    portrait: Boolean,
    spacing: GridSpacing,
    rounded: Boolean,
) {
    val c = PiksThemeColors.current
    val accent = c.accent
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.canvas)
            .border(1.dp, c.border, RoundedCornerShape(12.dp)),
    ) {
        // Real gaps scaled to the preview's smaller size
        val gap = spacing.dpValue.dp.toPx() * 0.6f
        val tileW = (size.width - gap * (columns - 1)) / columns
        val tileH = if (portrait) tileW * 4f / 3f else tileW
        val radius = if (rounded) 6.dp.toPx() else 0f
        var y = 0f
        var row = 0
        while (y < size.height) {
            for (col in 0 until columns) {
                val shade = 0.16f + ((row * columns + col) * 7 % 5) * 0.09f
                drawRoundRect(
                    color = accent.copy(alpha = shade),
                    topLeft = androidx.compose.ui.geometry.Offset(col * (tileW + gap), y),
                    size = androidx.compose.ui.geometry.Size(tileW, tileH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            }
            y += tileH + gap
            row += 1
        }
    }
}

/** Animated editorial hero illustration for the Piks Cloud Plans modal (matches iOS 1:1). */
@Composable
private fun PiksCloudPlansHeroGraphic() {
    val c = PiksThemeColors.current
    val transition = rememberInfiniteTransition(label = "cloud_hero")
    val floatOffset by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "float",
    )
    val pulseScale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val sparkleAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkle",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF2979FF).copy(alpha = if (c.isDark) 0.34f else 0.18f),
                        Color(0xFF6366F1).copy(alpha = if (c.isDark) 0.28f else 0.14f),
                        c.surfaceRaised,
                    ),
                ),
            )
            .border(1.dp, c.accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(152.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .border(1.2.dp, c.accent.copy(alpha = 0.22f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(112.dp)
                .scale(pulseScale)
                .clip(CircleShape)
                .border(1.dp, Color(0xFF6366F1).copy(alpha = 0.18f), CircleShape),
        )
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFF60A5FA),
            modifier = Modifier
                .offset(x = (-78).dp, y = (-26 + floatOffset).dp)
                .size(16.dp)
                .alpha(sparkleAlpha),
        )
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFFA78BFA),
            modifier = Modifier
                .offset(x = 80.dp, y = (-30 - floatOffset).dp)
                .size(18.dp)
                .alpha(1.45f - sparkleAlpha),
        )
        Icon(
            Icons.Outlined.Shield,
            contentDescription = null,
            tint = Color(0xFF10B981),
            modifier = Modifier
                .offset(x = 74.dp, y = (24 + floatOffset * 0.6f).dp)
                .size(16.dp),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.offset(y = floatOffset.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Cloud,
                    contentDescription = null,
                    tint = if (c.isDark) Color.White.copy(alpha = 0.16f) else c.accent.copy(alpha = 0.20f),
                    modifier = Modifier.size(78.dp),
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color.White)
                        .border(1.dp, c.border, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    PiksLogo(modifier = Modifier.size(30.dp))
                }
            }
            Text(
                text = "Private Zero-Knowledge Cloud",
                style = MaterialTheme.typography.titleSmall,
                color = c.ink,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Celebration Thank You dialog shown after activating a Piks Cloud subscription. */
@Composable
fun SubscriptionThankYouDialog(
    planName: String,
    storageLabel: String,
    priceLabel: String,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(accentColor, accentColor.copy(alpha = 0.72f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Text(
                    "Thank You for Subscribing!",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    textAlign = TextAlign.Center,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Your encrypted cloud storage is active right away.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceSubtle)
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Plan", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        Text(planName, style = MaterialTheme.typography.titleSmall, color = c.ink)
                    }
                    HorizontalDivider(color = c.border)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Storage Unlocked", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        Text("$storageLabel Encrypted", style = MaterialTheme.typography.titleSmall, color = accentColor)
                    }
                    if (priceLabel.isNotBlank()) {
                        HorizontalDivider(color = c.border)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Billing", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            Text(priceLabel, style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = "Start Using My Storage",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
        },
    )
}

/** Reusable Free Up Device Space bottom sheet (used in Library -> Utilities). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeUpDeviceSpaceSheet(
    localCleanupScan: LocalCleanupScanResult,
    scanningLocalCleanup: Boolean,
    localCleanupProgress: LocalCleanupProgress?,
    localCleanupSummary: LocalCleanupSummary?,
    onScanLocalCleanup: (clearSummary: Boolean) -> Unit,
    onClearLocalCleanupSummary: () -> Unit,
    onStartSystemLocalCleanup: (Int) -> Unit,
    onSystemLocalCleanupResult: (List<ReclaimableLocalItem>, Boolean) -> Unit,
    onDeleteLegacyLocalCleanup: () -> Unit,
    onSuppressNextAppLock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    var showLegacyConfirm by remember { mutableStateOf(false) }
    var pendingDeleteBatch by remember { mutableStateOf<List<ReclaimableLocalItem>>(emptyList()) }
    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val batch = pendingDeleteBatch
        pendingDeleteBatch = emptyList()
        onSystemLocalCleanupResult(batch, result.resultCode == Activity.RESULT_OK)
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (localCleanupProgress == null) {
                onClearLocalCleanupSummary()
                onDismiss()
            }
        },
        containerColor = c.surface,
        contentColor = c.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Free Up Device Space", style = MaterialTheme.typography.titleLarge, color = c.ink)
            Text(
                text = "Removes local copies from your phone for photos and videos already safely backed up to Piks. Your cloud copies remain untouched.",
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
            )

            localCleanupProgress?.let { prog ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceSubtle)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(text = prog.stage, style = MaterialTheme.typography.labelMedium, color = c.ink)
                    if (prog.total > 0) {
                        LinearProgressIndicator(
                            progress = { (prog.processed.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.accent,
                            trackColor = c.border,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.accent,
                            trackColor = c.border,
                        )
                    }
                }
            }

            localCleanupSummary?.let { summary ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.successSoft)
                        .border(1.dp, c.success.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(18.dp))
                        Text("Freed ${FormatUtils.formatBytes(summary.bytesFreed)}", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    }
                    Text(
                        text = "Removed ${summary.totalDeleted} local ${if (summary.totalDeleted == 1) "copy" else "copies"} from your phone. Cloud copies on Piks are safe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            if (localCleanupProgress == null) {
                if (scanningLocalCleanup) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                        Text("Scanning backed-up media on this phone…", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                } else if (localCleanupScan.items.isEmpty()) {
                    if (localCleanupSummary == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(20.dp))
                            Column {
                                Text("All clean!", style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Text(
                                    text = "No backed-up local photos or videos are taking up space on this phone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )
                            }
                        }
                    }
                    PiksPrimaryButton(
                        text = "Done",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onClearLocalCleanupSummary()
                            onDismiss()
                        },
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceSubtle)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = FormatUtils.formatBytes(localCleanupScan.totalBytes),
                            style = MaterialTheme.typography.headlineSmall,
                            color = c.ink,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${localCleanupScan.photoCount} ${if (localCleanupScan.photoCount == 1) "photo" else "photos"} · " +
                                "${localCleanupScan.videoCount} ${if (localCleanupScan.videoCount == 1) "video" else "videos"} ready to remove",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }

                    val batch = localCleanupScan.items.take(100)
                    val batchBytes = batch.sumOf { it.sizeBytes }
                    PiksPrimaryButton(
                        text = if (localCleanupScan.items.size > 100) {
                            "Free Up Next 100 (${FormatUtils.formatBytes(batchBytes)})"
                        } else {
                            "Free Up ${FormatUtils.formatBytes(batchBytes)}"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                try {
                                    pendingDeleteBatch = batch
                                    onStartSystemLocalCleanup(batch.size)
                                    onSuppressNextAppLock()
                                    val pi = MediaStore.createDeleteRequest(
                                        context.contentResolver,
                                        batch.map { it.uri },
                                    )
                                    deleteRequestLauncher.launch(
                                        IntentSenderRequest.Builder(pi.intentSender).build(),
                                    )
                                } catch (_: Exception) {
                                    pendingDeleteBatch = emptyList()
                                    onSystemLocalCleanupResult(emptyList(), false)
                                }
                            } else {
                                showLegacyConfirm = true
                            }
                        },
                    )

                    PiksSecondaryButton(
                        text = "Rescan Device",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onScanLocalCleanup(true) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }

    if (showLegacyConfirm) {
        PiksConfirmDialog(
            title = "Free up ${FormatUtils.formatBytes(localCleanupScan.totalBytes)}?",
            description = "Delete ${localCleanupScan.items.size} backed-up items from this device? Cloud copies on Piks remain untouched.",
            confirmLabel = "Delete Local Copies",
            danger = true,
            onConfirm = {
                showLegacyConfirm = false
                onDeleteLegacyLocalCleanup()
            },
            onDismiss = { showLegacyConfirm = false },
        )
    }
}
