package com.piks.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.prefs.SettingsStore
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.DeviceMediaFolder
import com.piks.android.ui.components.PiksLogo
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.viewmodel.InitialSetupConfig

@Composable
fun InitialSetupWizardScreen(
    displayName: String,
    vaultStatus: VaultStatus,
    requireEncryption: Boolean = true,
    canUseBiometrics: Boolean,
    hasExistingPin: Boolean,
    deviceFolders: List<DeviceMediaFolder>,
    loadingFolders: Boolean,
    initialMaxCacheSizeMb: Int = SettingsStore.DEFAULT_MAX_CACHE_MB,
    initialMaxThumbCacheSizeMb: Int = SettingsStore.DEFAULT_MAX_THUMB_CACHE_MB,
    initialSmartSearchEnabled: Boolean = false,
    initialSmartSearchWifiOnly: Boolean = true,
    onLoadDeviceFolders: () -> Unit,
    onOpenVaultSetup: () -> Unit,
    onOpenVaultUnlock: () -> Unit,
    onFinish: (InitialSetupConfig) -> Unit,
    onSkip: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current

    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 6

    // Step 1: Encryption — ALWAYS defaults to ON (even on rerun of the wizard)
    var encryptByDefault by remember { mutableStateOf(true) }
    // Step 2: Auto Backup — NO folder is preselected (even on rerun); user must pick >= 1 folder when ON
    var autoBackupEnabled by remember { mutableStateOf(false) }
    var wifiOnly by remember { mutableStateOf(true) }
    var includeVideos by remember { mutableStateOf(true) }
    var encryptAutoBackup by remember { mutableStateOf(true) }
    var encryptAutoBackupTouched by remember { mutableStateOf(false) }
    var selectedFolderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Step 3: Storage Quality (default: Storage Saver / Images Only)
    var uploadQuality by remember { mutableStateOf(UploadQuality.STORAGE_SAVER) }
    var storageSaverTarget by remember { mutableStateOf(StorageSaverTarget.IMAGES_ONLY) }
    // Step 4: Local Cache (defaults: 2 GB Media Cache, 500 MB Thumbnail Cache)
    var maxCacheSizeMb by remember { mutableIntStateOf(initialMaxCacheSizeMb) }
    var maxThumbCacheSizeMb by remember { mutableIntStateOf(initialMaxThumbCacheSizeMb) }
    // Step 5: App Lock & Biometrics + Vault unlock
    var appLockEnabled by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var biometricEnabled by remember(canUseBiometrics) { mutableStateOf(canUseBiometrics) }
    var linkVaultUnlock by remember { mutableStateOf(true) }
    var biometricVaultUnlock by remember(canUseBiometrics) { mutableStateOf(canUseBiometrics) }
    // Step 6: Optional On-Device Smart Private Search (default OFF)
    var smartSearchEnabled by remember { mutableStateOf(initialSmartSearchEnabled) }
    var smartSearchWifiOnly by remember { mutableStateOf(initialSmartSearchWifiOnly) }

    var stepError by remember { mutableStateOf<String?>(null) }
    var showNoEncryptionConfirm by remember { mutableStateOf(false) }
    var showSkipNoVaultConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(encryptByDefault) {
        if (!encryptAutoBackupTouched) {
            encryptAutoBackup = encryptByDefault
        }
    }

    LaunchedEffect(vaultStatus) {
        if (vaultStatus == VaultStatus.UNLOCKED) {
            stepError = null
        }
    }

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

    fun checkMediaGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasMediaPermission by remember { mutableStateOf(checkMediaGranted()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasMediaPermission = checkMediaGranted()
        if (hasMediaPermission) {
            onLoadDeviceFolders()
        }
    }

    LaunchedEffect(autoBackupEnabled, hasMediaPermission) {
        if (autoBackupEnabled && hasMediaPermission) {
            onLoadDeviceFolders()
        }
    }

    val vaultRelevant = encryptByDefault || vaultStatus != VaultStatus.NOT_SETUP
    val encryptionBlockedByMissingVault = step == 0 && encryptByDefault && vaultStatus == VaultStatus.NOT_SETUP
    val backupBlockedByMissingFolder = step == 1 && autoBackupEnabled && selectedFolderIds.isEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        c.accent.copy(alpha = if (c.isDark) 0.16f else 0.09f),
                        Color.Transparent,
                    ),
                    radius = 900f,
                ),
            )
            .piksTopBarPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 460.dp),
            ) {
                // Top bar: brand + progress + Skip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PiksLogo(modifier = Modifier.size(28.dp))
                        Column {
                            Text(
                                text = "Welcome, $displayName",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Quick Setup · Step ${step + 1} of $totalSteps",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            if (vaultStatus == VaultStatus.NOT_SETUP) {
                                showSkipNoVaultConfirm = true
                            } else {
                                onSkip()
                            }
                        },
                    ) {
                        Text("Skip", color = c.muted, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Animated step progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(totalSteps) { index ->
                        val barColor by animateColorAsState(
                            targetValue = if (index <= step) c.accent else c.border,
                            animationSpec = tween(240),
                            label = "wiz_bar_col_$index",
                        )
                        val barHeight by animateDpAsState(
                            targetValue = if (index == step) 6.dp else 4.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "wiz_bar_h_$index",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .clip(RoundedCornerShape(3.dp))
                                .background(barColor),
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Step content
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        if (forward) {
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(140)))
                        } else {
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(140)))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "setupWizardStep",
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (currentStep) {
                            0 -> EncryptionStep(
                                encryptByDefault = if (requireEncryption) true else encryptByDefault,
                                requireEncryption = requireEncryption,
                                vaultStatus = vaultStatus,
                                onToggleEncrypt = { enabled ->
                                    if (!requireEncryption) {
                                        encryptByDefault = enabled
                                        stepError = null
                                    }
                                },
                                onOpenVaultSetup = onOpenVaultSetup,
                                onOpenVaultUnlock = onOpenVaultUnlock,
                            )

                            1 -> AutoBackupStep(
                                autoBackupEnabled = autoBackupEnabled,
                                wifiOnly = wifiOnly,
                                includeVideos = includeVideos,
                                showEncryptToggle = !requireEncryption && vaultRelevant,
                                encryptAutoBackup = if (requireEncryption) true else encryptAutoBackup,
                                hasMediaPermission = hasMediaPermission,
                                deviceFolders = deviceFolders,
                                loadingFolders = loadingFolders,
                                selectedFolderIds = selectedFolderIds,
                                onToggleAutoBackup = { enabled ->
                                    autoBackupEnabled = enabled
                                    stepError = null
                                    if (enabled) {
                                        if (!hasMediaPermission) {
                                            permissionLauncher.launch(requiredPermissions)
                                        } else {
                                            onLoadDeviceFolders()
                                        }
                                    }
                                },
                                onToggleFolder = { bucketId, selected ->
                                    selectedFolderIds = if (selected) {
                                        selectedFolderIds + bucketId
                                    } else {
                                        selectedFolderIds - bucketId
                                    }
                                    stepError = null
                                },
                                onRefreshFolders = onLoadDeviceFolders,
                                onToggleWifiOnly = { wifiOnly = it },
                                onToggleIncludeVideos = { includeVideos = it },
                                onToggleEncryptAutoBackup = {
                                    encryptAutoBackupTouched = true
                                    encryptAutoBackup = it
                                },
                                onRequestPermissions = { permissionLauncher.launch(requiredPermissions) },
                            )

                            2 -> StorageQualityStep(
                                uploadQuality = uploadQuality,
                                storageSaverTarget = storageSaverTarget,
                                onSelectQuality = { uploadQuality = it },
                                onSelectSaverTarget = { storageSaverTarget = it },
                            )

                            3 -> LocalCacheStep(
                                maxCacheSizeMb = maxCacheSizeMb,
                                maxThumbCacheSizeMb = maxThumbCacheSizeMb,
                                onSelectMaxCache = { maxCacheSizeMb = it },
                                onSelectMaxThumbCache = { maxThumbCacheSizeMb = it },
                            )

                            4 -> AppLockStep(
                                appLockEnabled = appLockEnabled,
                                hasExistingPin = hasExistingPin,
                                pin = pin,
                                confirmPin = confirmPin,
                                canUseBiometrics = canUseBiometrics,
                                biometricEnabled = biometricEnabled,
                                showVaultUnlockOption = vaultRelevant,
                                vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED,
                                linkVaultUnlock = linkVaultUnlock,
                                biometricVaultUnlock = biometricVaultUnlock,
                                onToggleAppLock = {
                                    appLockEnabled = it
                                    stepError = null
                                },
                                onPinChange = { next ->
                                    if (next.length <= 6 && next.all(Char::isDigit)) {
                                        pin = next
                                        stepError = null
                                    }
                                },
                                onConfirmPinChange = { next ->
                                    if (next.length <= 6 && next.all(Char::isDigit)) {
                                        confirmPin = next
                                        stepError = null
                                    }
                                },
                                onToggleBiometric = { biometricEnabled = it },
                                onToggleLinkVault = { linkVaultUnlock = it },
                                onToggleBiometricVault = { biometricVaultUnlock = it },
                            )

                            else -> SmartSearchStep(
                                enabled = smartSearchEnabled,
                                wifiOnly = smartSearchWifiOnly,
                                onToggleEnabled = { smartSearchEnabled = it },
                                onToggleWifiOnly = { smartSearchWifiOnly = it },
                            )
                        }

                        if (!stepError.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.dangerSoft)
                                    .border(1.dp, c.danger.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = stepError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.danger,
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            // Bottom navigation buttons
            Row(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (step > 0) {
                    PiksSecondaryButton(
                        text = "Back",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            stepError = null
                            step -= 1
                        },
                    )
                }

                val isLastStep = step == totalSteps - 1
                PiksPrimaryButton(
                    text = if (isLastStep) "Finish Setup" else "Next",
                    enabled = !encryptionBlockedByMissingVault && !backupBlockedByMissingFolder,
                    modifier = Modifier.weight(if (step > 0) 1.4f else 1f),
                    onClick = {
                        stepError = null
                        if (step == 0 && encryptByDefault && vaultStatus == VaultStatus.NOT_SETUP) {
                            stepError = "Set up your Vault passphrase first before pressing Next."
                            return@PiksPrimaryButton
                        }
                        if (step == 0 && !encryptByDefault) {
                            showNoEncryptionConfirm = true
                            return@PiksPrimaryButton
                        }
                        if (step == 1 && autoBackupEnabled && selectedFolderIds.isEmpty()) {
                            stepError = "Select at least one folder to back up before continuing."
                            return@PiksPrimaryButton
                        }
                        if (step == 4) {
                            if (appLockEnabled && !hasExistingPin) {
                                if (pin.length !in 4..6) {
                                    stepError = "Enter a 4 to 6 digit PIN to enable App Lock."
                                    return@PiksPrimaryButton
                                }
                                if (pin != confirmPin) {
                                    stepError = "PINs do not match."
                                    return@PiksPrimaryButton
                                }
                            } else if (appLockEnabled && pin.isNotEmpty()) {
                                if (pin.length !in 4..6) {
                                    stepError = "New PIN must be 4 to 6 digits."
                                    return@PiksPrimaryButton
                                }
                                if (pin != confirmPin) {
                                    stepError = "PINs do not match."
                                    return@PiksPrimaryButton
                                }
                            }
                        }
                        if (!isLastStep) {
                            step += 1
                            return@PiksPrimaryButton
                        }

                        // Final step validation
                        if (appLockEnabled && !hasExistingPin) {
                            if (pin.length !in 4..6) {
                                stepError = "Enter a 4 to 6 digit PIN to enable App Lock."
                                return@PiksPrimaryButton
                            }
                            if (pin != confirmPin) {
                                stepError = "PINs do not match."
                                return@PiksPrimaryButton
                            }
                        } else if (appLockEnabled && pin.isNotEmpty()) {
                            if (pin.length !in 4..6) {
                                stepError = "New PIN must be 4 to 6 digits."
                                return@PiksPrimaryButton
                            }
                            if (pin != confirmPin) {
                                stepError = "PINs do not match."
                                return@PiksPrimaryButton
                            }
                        }

                        val chosenFolders = if (autoBackupEnabled) {
                            deviceFolders.filter { it.bucketId in selectedFolderIds }
                        } else {
                            emptyList()
                        }

                        onFinish(
                            InitialSetupConfig(
                                encryptByDefault = encryptByDefault,
                                autoBackupEnabled = autoBackupEnabled,
                                selectedBackupFolders = chosenFolders,
                                wifiOnly = wifiOnly,
                                includeVideos = includeVideos,
                                encryptAutoBackup = autoBackupEnabled && vaultRelevant && encryptAutoBackup,
                                uploadQuality = uploadQuality,
                                storageSaverTarget = storageSaverTarget,
                                maxCacheSizeMb = maxCacheSizeMb,
                                maxThumbCacheSizeMb = maxThumbCacheSizeMb,
                                appLockEnabled = appLockEnabled,
                                appLockPin = pin.takeIf { it.length in 4..6 },
                                biometricEnabled = appLockEnabled && canUseBiometrics && biometricEnabled,
                                linkVaultUnlock = appLockEnabled && vaultRelevant && linkVaultUnlock,
                                biometricVaultUnlock = !appLockEnabled && canUseBiometrics && vaultRelevant && biometricVaultUnlock,
                                smartSearchEnabled = smartSearchEnabled,
                                smartSearchWifiOnly = smartSearchWifiOnly,
                            ),
                        )
                    },
                )
            }
        }
    }

    if (showNoEncryptionConfirm) {
        AlertDialog(
            onDismissRequest = { showNoEncryptionConfirm = false },
            containerColor = c.surface,
            titleContentColor = c.ink,
            textContentColor = c.muted,
            title = { Text("Proceed without encryption?") },
            text = {
                Text(
                    "Your new photos and videos will be uploaded without end-to-end encryption. You can enable zero-knowledge encryption anytime later in Settings.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNoEncryptionConfirm = false
                        stepError = null
                        step += 1
                    },
                ) {
                    Text("Proceed without encryption", color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoEncryptionConfirm = false }) {
                    Text("Cancel", color = c.muted)
                }
            },
        )
    }

    if (showSkipNoVaultConfirm) {
        AlertDialog(
            onDismissRequest = { showSkipNoVaultConfirm = false },
            containerColor = c.surface,
            titleContentColor = c.ink,
            textContentColor = c.muted,
            title = { Text("Skip setup without encryption?") },
            text = {
                Text(
                    "Encryption is still not active because you haven't set a Vault passphrase yet. Uploads will not be end-to-end encrypted until you set up your Vault in Settings.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSkipNoVaultConfirm = false
                        onSkip()
                    },
                ) {
                    Text("Skip anyway", color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSkipNoVaultConfirm = false }) {
                    Text("Cancel", color = c.muted)
                }
            },
        )
    }
}

@Composable
private fun WizardStepIllustration(
    primaryIcon: ImageVector,
    secondaryIcon: ImageVector,
    accentIcon: ImageVector,
    tint: Color,
) {
    val c = PiksThemeColors.current
    var appeared by remember(primaryIcon) { mutableStateOf(false) }
    LaunchedEffect(primaryIcon) { appeared = true }
    val popScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.78f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "wiz_pop",
    )
    val transition = rememberInfiniteTransition(label = "wiz_float")
    val floatY by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(2300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wiz_float_y",
    )
    val haloScale by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wiz_halo_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        tint.copy(alpha = if (c.isDark) 0.20f else 0.12f),
                        c.surfaceRaised,
                    ),
                ),
            )
            .border(1.dp, tint.copy(alpha = 0.24f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(134.dp)
                .scale(haloScale)
                .clip(CircleShape)
                .border(1.5.dp, tint.copy(alpha = 0.18f), CircleShape)
                .background(tint.copy(alpha = 0.08f)),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .offset(y = (-floatY * 0.7f).dp)
                    .scale(popScale)
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(secondaryIcon, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .offset(y = floatY.dp)
                    .scale(popScale)
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.78f))))
                    .border(2.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(primaryIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Box(
                modifier = Modifier
                    .offset(y = (-floatY * 0.7f).dp)
                    .scale(popScale)
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(accentIcon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun WizardStepHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    secondaryIcon: ImageVector = Icons.Outlined.Photo,
    accentIcon: ImageVector = Icons.Outlined.CheckCircle,
    illustrationTint: Color? = null,
) {
    val c = PiksThemeColors.current
    val tint = illustrationTint ?: c.accent
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WizardStepIllustration(
            primaryIcon = icon,
            secondaryIcon = secondaryIcon,
            accentIcon = accentIcon,
            tint = tint,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
    }
}

@Composable
private fun WizardToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(description, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EncryptionStep(
    encryptByDefault: Boolean,
    requireEncryption: Boolean = true,
    vaultStatus: VaultStatus,
    onToggleEncrypt: (Boolean) -> Unit,
    onOpenVaultSetup: () -> Unit,
    onOpenVaultUnlock: () -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = Icons.Outlined.Shield,
        secondaryIcon = Icons.Outlined.Photo,
        accentIcon = Icons.Outlined.Lock,
        illustrationTint = c.success,
        title = "Private by Default",
        subtitle = "Your photos are scrambled on your phone before they ever leave — only you can view them.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (requireEncryption) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Automatic Privacy Lock", style = MaterialTheme.typography.titleSmall, color = c.ink)
                        Text(
                            "Always on. Neither Piks nor your cloud storage provider can ever peek at your photos or videos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    Text(
                        "Always On",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.success,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                WizardToggleRow(
                    title = "Keep uploads private",
                    description = "Locks every photo and video on your phone before uploading so only you can view them.",
                    checked = encryptByDefault,
                    onCheckedChange = onToggleEncrypt,
                )
            }

            if (encryptByDefault || vaultStatus != VaultStatus.NOT_SETUP) {
                HorizontalDivider(color = c.border)
                when (vaultStatus) {
                    VaultStatus.UNLOCKED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = c.success,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "You're all set — your private key is ready.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.success,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    VaultStatus.NOT_SETUP -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Create a secret passphrase below before tapping Next to protect your private library.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (encryptByDefault) c.warning else c.muted,
                                fontWeight = if (encryptByDefault) FontWeight.Medium else FontWeight.Normal,
                            )
                            PiksPrimaryButton(
                                text = "Create Private Passphrase",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onOpenVaultSetup,
                            )
                        }
                    }

                    VaultStatus.LOCKED -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Unlock your existing private library once on this phone so backups and previews work automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            PiksSecondaryButton(
                                text = "Unlock Vault Now",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onOpenVaultUnlock,
                            )
                        }
                    }

                    VaultStatus.LOADING -> {
                        Text(
                            text = "Checking your Encryption Vault status…",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoBackupStep(
    autoBackupEnabled: Boolean,
    wifiOnly: Boolean,
    includeVideos: Boolean,
    showEncryptToggle: Boolean,
    encryptAutoBackup: Boolean,
    hasMediaPermission: Boolean,
    deviceFolders: List<DeviceMediaFolder>,
    loadingFolders: Boolean,
    selectedFolderIds: Set<String>,
    onToggleAutoBackup: (Boolean) -> Unit,
    onToggleFolder: (bucketId: String, selected: Boolean) -> Unit,
    onRefreshFolders: () -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleIncludeVideos: (Boolean) -> Unit,
    onToggleEncryptAutoBackup: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = Icons.Outlined.CloudUpload,
        secondaryIcon = Icons.Outlined.PhoneAndroid,
        accentIcon = Icons.Outlined.CloudDone,
        title = "Automatic Backup",
        subtitle = "Save new memories safely to Piks without lifting a finger. Just pick which phone folders to watch.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            WizardToggleRow(
                title = "Back up automatically",
                description = "Saves new photos and videos in the background, even when the app is closed.",
                checked = autoBackupEnabled,
                onCheckedChange = onToggleAutoBackup,
            )

            if (autoBackupEnabled) {
                if (!hasMediaPermission) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.warningSoft)
                            .border(1.dp, c.warning.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = null,
                            tint = c.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Media access is required to choose backup folders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink,
                            )
                        }
                        TextButton(onClick = onRequestPermissions) {
                            Text("Grant", color = c.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    HorizontalDivider(color = c.border)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Select folders to back up (required)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.ink,
                                )
                                Text(
                                    text = if (selectedFolderIds.isEmpty()) {
                                        "Choose at least one folder before pressing Next."
                                    } else {
                                        "${selectedFolderIds.size} folder${if (selectedFolderIds.size == 1) "" else "s"} selected"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selectedFolderIds.isEmpty()) c.warning else c.success,
                                )
                            }
                            IconButton(onClick = onRefreshFolders, enabled = !loadingFolders) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh folders", tint = c.muted)
                            }
                        }

                        if (loadingFolders) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                                Text("Scanning device folders…", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        } else if (deviceFolders.isEmpty()) {
                            Text(
                                text = "No photo or video folders found on this device yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, RoundedCornerShape(8.dp)),
                            ) {
                                deviceFolders.forEachIndexed { idx, folder ->
                                    val checked = folder.bucketId in selectedFolderIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleFolder(folder.bucketId, !checked) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Folder,
                                            contentDescription = null,
                                            tint = if (checked) c.accent else c.muted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = c.ink,
                                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                            Text(
                                                text = "${folder.itemCount} item${if (folder.itemCount == 1) "" else "s"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.subtle,
                                            )
                                        }
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { onToggleFolder(folder.bucketId, it) },
                                        )
                                    }
                                    if (idx < deviceFolders.lastIndex) {
                                        HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 10.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = c.border)

                WizardToggleRow(
                    title = "Wi-Fi only",
                    description = "Waits for Wi-Fi before uploading to avoid mobile data charges.",
                    checked = wifiOnly,
                    onCheckedChange = onToggleWifiOnly,
                )

                HorizontalDivider(color = c.border)

                WizardToggleRow(
                    title = "Include videos",
                    description = "Backs up recorded videos alongside your photos.",
                    checked = includeVideos,
                    onCheckedChange = onToggleIncludeVideos,
                )

                if (showEncryptToggle) {
                    HorizontalDivider(color = c.border)

                    WizardToggleRow(
                        title = "Encrypt auto-backups",
                        description = "Encrypts automatic uploads in the background using your Vault key stored in Android Keystore.",
                        checked = encryptAutoBackup,
                        onCheckedChange = onToggleEncryptAutoBackup,
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalCacheStep(
    maxCacheSizeMb: Int,
    maxThumbCacheSizeMb: Int,
    onSelectMaxCache: (Int) -> Unit,
    onSelectMaxThumbCache: (Int) -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = Icons.Outlined.Bolt,
        secondaryIcon = Icons.Outlined.PhoneAndroid,
        accentIcon = Icons.Outlined.Photo,
        title = "Fast Browsing",
        subtitle = "Piks keeps small temporary copies on your phone so scrolling feels instant, even on slow internet.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Photos & Videos Space (Recommended: 2 GB)", style = MaterialTheme.typography.titleSmall, color = c.ink)
                Text(
                    text = "Keeps photos and videos you recently opened ready to view again without re-downloading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                PiksSegmentedBar(
                    options = listOf(0 to "Off", 512 to "512M", 1024 to "1G", 2048 to "2G", 5120 to "5G"),
                    selected = maxCacheSizeMb,
                    onSelect = onSelectMaxCache,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            HorizontalDivider(color = c.border)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preview Thumbnails (Recommended: 500 MB)", style = MaterialTheme.typography.titleSmall, color = c.ink)
                Text(
                    text = "Keeps tiny gallery previews stored safely on your phone so your timeline loads immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                PiksSegmentedBar(
                    options = listOf(0 to "Off", 100 to "100M", 250 to "250M", 500 to "500M", 1024 to "1G"),
                    selected = maxThumbCacheSizeMb,
                    onSelect = onSelectMaxThumbCache,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StorageQualityStep(
    uploadQuality: UploadQuality,
    storageSaverTarget: StorageSaverTarget,
    onSelectQuality: (UploadQuality) -> Unit,
    onSelectSaverTarget: (StorageSaverTarget) -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = Icons.Outlined.AutoAwesome,
        secondaryIcon = Icons.Outlined.Photo,
        accentIcon = Icons.Outlined.Storage,
        title = "Photo Quality & Space",
        subtitle = "Keep exact camera files or gently slim them down so much more fits in your cloud storage.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose your quality", style = MaterialTheme.typography.titleSmall, color = c.ink)
                PiksSegmentedBar(
                    options = listOf(
                        UploadQuality.STORAGE_SAVER to "Storage Saver",
                        UploadQuality.ORIGINAL to "Original",
                    ),
                    selected = uploadQuality,
                    onSelect = onSelectQuality,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = if (uploadQuality == UploadQuality.STORAGE_SAVER) {
                        "Great everyday quality (crisp up to 16 MP photos & 1080p video) while using far less storage space."
                    } else {
                        "Saves the exact, untouched file straight from your camera with zero size reduction."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }

            if (uploadQuality == UploadQuality.STORAGE_SAVER) {
                HorizontalDivider(color = c.border)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Apply Storage Saver to", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    PiksSegmentedBar(
                        options = listOf(
                            StorageSaverTarget.IMAGES_ONLY to "Photos only",
                            StorageSaverTarget.VIDEOS_ONLY to "Videos only",
                            StorageSaverTarget.BOTH to "Both",
                        ),
                        selected = storageSaverTarget,
                        onSelect = onSelectSaverTarget,
                        equalWidth = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = when (storageSaverTarget) {
                            StorageSaverTarget.IMAGES_ONLY -> "Saves space on photos while keeping videos untouched."
                            StorageSaverTarget.VIDEOS_ONLY -> "Saves space on videos while keeping photos untouched."
                            StorageSaverTarget.BOTH -> "Saves space on both photos and videos."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLockStep(
    appLockEnabled: Boolean,
    hasExistingPin: Boolean,
    pin: String,
    confirmPin: String,
    canUseBiometrics: Boolean,
    biometricEnabled: Boolean,
    showVaultUnlockOption: Boolean,
    vaultUnlocked: Boolean,
    linkVaultUnlock: Boolean,
    biometricVaultUnlock: Boolean,
    onToggleAppLock: (Boolean) -> Unit,
    onPinChange: (String) -> Unit,
    onConfirmPinChange: (String) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleLinkVault: (Boolean) -> Unit,
    onToggleBiometricVault: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = if (canUseBiometrics) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
        secondaryIcon = Icons.Outlined.PhoneAndroid,
        accentIcon = Icons.Outlined.Shield,
        title = "Quick Unlock",
        subtitle = "Add a simple PIN or fingerprint lock so nobody picking up your phone can open your private gallery.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            WizardToggleRow(
                title = "Lock Piks with PIN or Biometrics",
                description = "One quick unlock opens the app and all your private photos automatically.",
                checked = appLockEnabled,
                onCheckedChange = onToggleAppLock,
            )

            if (appLockEnabled) {
                HorizontalDivider(color = c.border)

                if (hasExistingPin) {
                    Text(
                        text = "An App Lock PIN is already saved on this device. Leave blank to keep it, or enter a new PIN below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }

                PiksTextField(
                    value = pin,
                    onValueChange = onPinChange,
                    label = if (hasExistingPin) "New PIN (optional)" else "Create PIN (4–6 digits)",
                    placeholder = "Enter 4–6 digits",
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )

                PiksTextField(
                    value = confirmPin,
                    onValueChange = onConfirmPinChange,
                    label = "Confirm PIN",
                    placeholder = "Re-enter PIN",
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )

                if (canUseBiometrics) {
                    HorizontalDivider(color = c.border)
                    WizardToggleRow(
                        title = "Biometric unlock",
                        description = "Use your fingerprint or face to unlock both Piks and your encrypted Vault.",
                        checked = biometricEnabled,
                        onCheckedChange = onToggleBiometric,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartSearchStep(
    enabled: Boolean,
    wifiOnly: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current

    WizardStepHeader(
        icon = Icons.Outlined.AutoAwesome,
        secondaryIcon = Icons.Outlined.Search,
        accentIcon = Icons.Outlined.Shield,
        title = "Smart Private Search (Optional)",
        subtitle = "Find photos and videos by what's inside them — like \"sunset\", \"receipt\", \"cat\", or text inside screenshots. Runs 100% locally with zero cloud AI and zero keyword blocks.",
    )

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WizardToggleRow(
                title = "Enable On-Device Smart Search",
                description = "Indexes photos privately on your phone using MobileCLIP-S0 + offline text OCR.",
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )

            if (enabled) {
                HorizontalDivider(color = c.border)
                WizardToggleRow(
                    title = "Download AI model on Wi-Fi only",
                    description = "One-time ~86 MB model download; avoids mobile data.",
                    checked = wifiOnly,
                    onCheckedChange = onToggleWifiOnly,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceSubtle)
                        .padding(12.dp),
                ) {
                    Text(
                        text = "Your search index is end-to-end encrypted with your Vault key so it syncs privately across your Android and iOS devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            } else {
                Text(
                    text = "You can turn Smart Private Search on or delete its model anytime in Settings → Security & Privacy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }
        }
    }
}
