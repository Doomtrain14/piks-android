package com.piks.android

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.spring
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.MediaItem
import com.piks.android.data.db.UploadOrigin
import com.piks.android.data.db.UploadTaskStatus
import com.piks.android.data.prefs.StorageSaverTarget
import com.piks.android.data.prefs.UploadQuality
import com.piks.android.data.upload.BackupConditionEvaluator
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import com.piks.android.ui.components.AnimatedPiksLogo
import com.piks.android.ui.components.LocalBottomBarClearance
import com.piks.android.ui.components.LocalTopBarClearance
import com.piks.android.ui.components.NavSection
import com.piks.android.ui.components.PiksAppShell
import com.piks.android.ui.components.PiksPasswordConfirmDialog
import com.piks.android.ui.components.PiksToastBanner
import com.piks.android.ui.components.PiksHeaderHeight
import com.piks.android.ui.components.PiksShellLayout
import com.piks.android.ui.components.currentPiksShellLayout
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.screens.AdminScreen
import com.piks.android.ui.screens.AlbumChatSheet
import com.piks.android.ui.screens.AlbumPickerDialog
import com.piks.android.ui.screens.AlbumsScreen
import com.piks.android.ui.screens.AppLockScreen
import com.piks.android.ui.screens.AuthScreen
import com.piks.android.ui.screens.BackupSettingsScreen
import com.piks.android.ui.screens.GalleryScreen
import com.piks.android.ui.screens.InitialSetupWizardScreen
import com.piks.android.ui.screens.LibraryScreen
import com.piks.android.ui.screens.LightboxScreen
import com.piks.android.ui.screens.OnDeviceFolderDetailView
import com.piks.android.viewmodel.SmartAlbumKind
import com.piks.android.ui.screens.PhotoEditorScreen
import com.piks.android.ui.screens.PlacesScreen
import com.piks.android.ui.screens.SearchScreen
import com.piks.android.ui.screens.SettingsScreen
import com.piks.android.ui.screens.ShareAlbumSheet
import com.piks.android.ui.screens.UploadQueueSheet
import com.piks.android.ui.screens.VaultRotatePassphraseDialog
import com.piks.android.ui.screens.VaultSetupDialog
import com.piks.android.ui.screens.VaultUnlockDialog
import com.piks.android.ui.theme.PiksTheme
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.viewmodel.PiksViewModel

class MainActivity : FragmentActivity() {
    private val viewModel: PiksViewModel by viewModels {
        PiksViewModel.Factory((application as PiksApplication).container)
    }

    private var pendingSharedUris by mutableStateOf<List<Uri>>(emptyList())

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val accentColorHex by viewModel.accentColorHex.collectAsState()
            PiksTheme(themeMode = themeMode, accentColorHex = accentColorHex) {
                PiksRootApp(
                    viewModel = viewModel,
                    pendingSharedUris = pendingSharedUris,
                    onConsumeSharedUris = { pendingSharedUris = emptyList() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.getBooleanExtra("open_upload_queue", false)) {
            viewModel.openUploadSheet()
        }
        if (intent.getBooleanExtra("open_downloads_queue", false)) {
            viewModel.openDownloadsSheet()
        }
        if (intent.getBooleanExtra("open_vault_unlock", false)) {
            viewModel.openVaultUnlock()
        }
        intent.getStringExtra("open_album_chat_id")?.takeIf { it.isNotBlank() }?.let { albumId ->
            viewModel.openAlbumChatById(albumId)
        }

        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && data.scheme.equals("piks", ignoreCase = true)) {
                val host = data.host?.lowercase().orEmpty()
                viewModel.container.diagnostics.log("DeepLink", "Handled piks://$host")
                when (host) {
                    "upload-queue", "share" -> viewModel.openUploadSheet()
                    "downloads" -> viewModel.openDownloadsSheet()
                    "vault-unlock" -> viewModel.openVaultUnlock()
                }
            }
        }

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) {
                    pendingSharedUris = listOf(uri)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val extraUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                val uris = (
                    if (!extraUris.isNullOrEmpty()) {
                        extraUris
                    } else {
                        val clip = intent.clipData
                        if (clip != null && clip.itemCount > 0) {
                            (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                        } else {
                            emptyList()
                        }
                    }
                ).distinct()
                if (uris.isNotEmpty()) {
                    pendingSharedUris = uris
                }
            }
        }
    }
}

@Composable
private fun PiksRootApp(
    viewModel: PiksViewModel,
    pendingSharedUris: List<Uri>,
    onConsumeSharedUris: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val mapTheme by viewModel.mapTheme.collectAsState()
    val recentTags by viewModel.recentTags.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val albumSortMode by viewModel.albumSortMode.collectAsState()
    val accentColorHex by viewModel.accentColorHex.collectAsState()
    val gridDensity by viewModel.gridDensity.collectAsState()
    val albumGridColumns by viewModel.albumGridColumns.collectAsState()
    val roundedGridCorners by viewModel.roundedGridCorners.collectAsState()
    val liquidGlassEnabled by viewModel.liquidGlassEnabled.collectAsState()
    val faceGroupingStrictness by viewModel.faceGroupingStrictness.collectAsState()
    val faceMatchAccessories by viewModel.faceMatchAccessories.collectAsState()
    val peopleUiState by viewModel.container.faceClustering.state.collectAsState()
    val instantMessagesEnabled by viewModel.instantMessagesEnabled.collectAsState()
    val gridAspect by viewModel.gridAspect.collectAsState()
    val gridSpacing by viewModel.gridSpacing.collectAsState()
    val backupSettings by viewModel.backupSettings.collectAsState()
    val maxCacheSizeMb by viewModel.maxCacheSizeMb.collectAsState()
    val maxThumbCacheSizeMb by viewModel.maxThumbCacheSizeMb.collectAsState()
    val cacheStats by viewModel.cacheStats.collectAsState()
    val appLockSettings by viewModel.appLockSettings.collectAsState()
    val smartSearchEnabled by viewModel.smartSearchEnabled.collectAsState()
    val smartSearchWifiOnly by viewModel.smartSearchWifiOnly.collectAsState()
    val maxSearchIndexSizeMb by viewModel.maxSearchIndexSizeMb.collectAsState()
    val smartSearchUiState by viewModel.smartSearchUiState.collectAsState()
    val isAppLocked by viewModel.isAppLocked.collectAsState()
    val vaultStatus by viewModel.vaultStatus.collectAsState()
    val vaultAutoLockDeadlineMs by viewModel.vaultAutoLockDeadlineMs.collectAsState()
    val bgKeyPersisted by viewModel.backgroundKeyPersisted.collectAsState()
    val biometricVaultEnabled by viewModel.biometricVaultEnabled.collectAsState()
    val context = LocalContext.current
    val metaVersion by viewModel.metaVersion.collectAsState()
    val shareKeyVersion by viewModel.shareKeyVersion.collectAsState()
    val placeNameVersion by viewModel.container.placeNameResolver.version.collectAsState()
    val uploadQueue by viewModel.uploadQueue.collectAsState()
    val pendingUploadCount by viewModel.pendingUploadCount.collectAsState()
    val backedUpCount by viewModel.backedUpCount.collectAsState()
    val backedUpMediaStoreIds by viewModel.backedUpMediaStoreIds.collectAsState()
    val activeUploadMediaStoreIds by viewModel.activeUploadMediaStoreIds.collectAsState()
    val localFavoriteIds by viewModel.localFavoriteIds.collectAsState()
    val savedBackupFolders by viewModel.savedBackupFolders.collectAsState()
    val uploadWorkerDiagnostic by viewModel.uploadWorkerDiagnostic.collectAsState()
    val conditionRefreshTick by viewModel.conditionRefreshTick.collectAsState()

    val backupDiagnosticBanner = remember(
        backupSettings,
        savedBackupFolders,
        uploadQueue,
        pendingUploadCount,
        uploadWorkerDiagnostic,
        conditionRefreshTick,
        state.isOnline,
    ) {
        val pausedVaultCount = uploadQueue.count { it.status == UploadTaskStatus.PAUSED_VAULT_LOCKED }
        val failedCount = uploadQueue.count { it.status == UploadTaskStatus.FAILED }
        val enabledFolderCount = savedBackupFolders.count { it.enabled }
        val permLevel = BackupConditionEvaluator.getMediaPermissionLevel(context)
        val blocker = BackupConditionEvaluator.evaluate(context, backupSettings)
        BackupConditionEvaluator.resolveDiagnosticBanner(
            autoBackupEnabled = backupSettings.autoBackupEnabled,
            alwaysOnMonitor = backupSettings.alwaysOnMonitor,
            permissionLevel = permLevel,
            enabledFolderCount = enabledFolderCount,
            pendingCount = pendingUploadCount,
            pausedVaultCount = pausedVaultCount,
            failedCount = failedCount,
            blocker = blocker,
            worker = uploadWorkerDiagnostic,
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Open Upload Sheet for incoming Android Share-sheet URIs so the user can review & confirm before uploading
    LaunchedEffect(pendingSharedUris, state.user?.id, state.showInitialSetupWizard) {
        val currentUser = state.user
        if (currentUser != null && !state.showInitialSetupWizard && pendingSharedUris.isNotEmpty()) {
            viewModel.openUploadSheet()
        }
    }

    // Photo Picker launcher for manual background uploads
    var pendingPickEncrypt by remember { mutableStateOf(false) }
    var pendingPickQuality by remember { mutableStateOf(UploadQuality.ORIGINAL) }
    var pendingPickSaverTarget by remember { mutableStateOf(StorageSaverTarget.BOTH) }
    var pendingPickAlbumId by remember { mutableStateOf<String?>(null) }
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.enqueueManualUploads(
                uris = uris,
                encrypt = pendingPickEncrypt,
                uploadQuality = pendingPickQuality,
                storageSaverTarget = pendingPickSaverTarget,
                albumId = pendingPickAlbumId,
                origin = UploadOrigin.MANUAL,
            )
        }
    }

    // Single image picker for profile picture
    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.uploadProfileAvatar(uri)
        }
    }

    // Request Android 13+ POST_NOTIFICATIONS runtime permission once signed in so
    // shared album chat messages, uploads, and downloads can post to the system notification bar.
    val notifContext = LocalContext.current
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.onNotificationPermissionGranted()
        }
    }
    var askedNotificationPerm by remember { mutableStateOf(false) }
    LaunchedEffect(state.user?.id, state.showInitialSetupWizard) {
        if (state.user != null && !state.showInitialSetupWizard && !askedNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                notifContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPerm = true
                viewModel.container.appLockManager.suppressNextLockOnce()
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Give the boot logo transformation (~1.35s) a clean moment to complete without flickering away
    var minSplashDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1500L)
        minSplashDone = true
    }

    // Boot splash with clean morphing logo + brand title & tagline
    if (state.booting || !minSplashDone) {
        val c = PiksThemeColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AnimatedPiksLogo(modifier = Modifier.size(84.dp), continuousPulse = true)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "piks.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                    ),
                    color = c.ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Private. Fast. Simple.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp,
                    ),
                    color = c.muted,
                )
            }
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                color = c.subtle,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            )
        }
        return
    }

    // Full-screen PIN / Biometric App Lock gate
    if (isAppLocked) {
        AppLockScreen(
            expectedPinLength = remember(isAppLocked) { viewModel.getAppLockPinLength() },
            biometricEnabled = appLockSettings.biometricEnabled,
            canUseBiometrics = remember { viewModel.canUseBiometrics() },
            onVerifyPin = viewModel::verifyAppLockPin,
            onBiometricActiveChange = { active ->
                viewModel.container.appLockManager.setBiometricPromptActive(active)
            },
            onUnlockStarted = {
                viewModel.container.appLockManager.markUnlockedNow()
            },
            onUnlocked = viewModel::unlockApp,
        )
        return
    }

    val user = state.user
    if (user == null) {
        AuthScreen(
            initialServerUrl = state.serverUrl,
            setupStatus = state.setupStatus,
            serverConnected = state.serverConnected,
            serverConnecting = state.serverConnecting,
            serverError = state.serverError,
            lastCheckedServerUrl = state.lastCheckedServerUrl,
            serverCheckLatencyMs = state.serverCheckLatencyMs,
            authSubmitting = state.authSubmitting,
            authError = state.authError,
            onConnectServer = viewModel::checkServer,
            onLogin = viewModel::login,
            onRegister = viewModel::register,
            onGoogleSignIn = { serverUrl, idToken, displayName ->
                viewModel.signInWithGoogle(serverUrl, idToken, displayName)
            },
            onAuthError = viewModel::setAuthError,
            onSuppressNextAppLock = { viewModel.container.appLockManager.suppressNextLockOnce() },
            onToggleTheme = viewModel::toggleTheme,
        )
        return
    }

    val albumMap = remember(state.albums) { state.albums.associateBy { it.id } }
    val matchingAlbums = remember(state.albums, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            emptyList()
        } else {
            state.albums.filter { alb ->
                alb.name.lowercase().contains(q) || alb.description.lowercase().contains(q)
            }
        }
    }

    // Warm reverse-geocoded place names for unlocked encrypted GPS photos while searching
    LaunchedEffect(state.searchQuery, state.items, vaultStatus, metaVersion) {
        if (state.searchQuery.isBlank() || vaultStatus != VaultStatus.UNLOCKED) return@LaunchedEffect
        val resolver = viewModel.container.placeNameResolver
        val toResolve = state.items.mapNotNull { item ->
            if (!item.isEncrypted) return@mapNotNull null
            val exif = viewModel.container.vaultManager.getCachedMetadata(item.id)?.exif ?: return@mapNotNull null
            val lat = exif.latitude ?: return@mapNotNull null
            val lng = exif.longitude ?: return@mapNotNull null
            if (resolver.getCached(lat, lng) != null) null else Pair(lat, lng)
        }.distinctBy { resolver.coordKey(it.first, it.second) }.take(12)
        for ((lat, lng) in toResolve) {
            resolver.resolve(lat, lng)
        }
    }

    // Apply client-side search filtering for encrypted items and merge on-device Smart Search hits
    val visibleItems = remember(
        state.items,
        state.searchQuery,
        state.smartSearchHits,
        state.smartSearchExtraItems,
        state.typeFilter,
        state.encFilter,
        state.section,
        state.selectedAlbumId,
        state.activeSmartAlbum,
        vaultStatus,
        metaVersion,
        placeNameVersion,
        albumMap,
    ) {
        val q = state.searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            state.items
        } else {
            val resolver = viewModel.container.placeNameResolver
            val hitIds = state.smartSearchHits.map { it.mediaId }.toHashSet()
            val standardMatches = state.items.filter { item ->
                if (item.id in hitIds) {
                    true
                } else if (!item.isEncrypted) {
                    true
                } else {
                    val albumMatch = item.albumIds.orEmpty().any { id ->
                        val alb = albumMap[id]
                        alb != null && (alb.name.lowercase().contains(q) || alb.description.lowercase().contains(q))
                    }
                    if (albumMatch) {
                        true
                    } else if (vaultStatus != VaultStatus.UNLOCKED) {
                        false
                    } else {
                        val meta = viewModel.container.vaultManager.getCachedMetadata(item.id)
                        if (meta == null) {
                            false
                        } else {
                            val place = resolver.getCached(meta.exif?.latitude, meta.exif?.longitude).orEmpty()
                            val haystack = buildString {
                                append(meta.filename).append(' ')
                                append(meta.exif?.cameraMake.orEmpty()).append(' ')
                                append(meta.exif?.cameraModel.orEmpty()).append(' ')
                                append(place).append(' ')
                                append(meta.tags.joinToString(" "))
                            }.lowercase()
                            haystack.contains(q)
                        }
                    }
                }
            }
            if (state.smartSearchHits.isEmpty()) {
                standardMatches
            } else {
                val itemsById = state.items.associateBy { it.id }
                val merged = ArrayList<MediaItem>(standardMatches.size + state.smartSearchHits.size)
                val seen = HashSet<String>()
                fun matchesActiveFilters(item: MediaItem): Boolean {
                    if (state.typeFilter == "photo" && item.isVideo) return false
                    if (state.typeFilter == "video" && !item.isVideo) return false
                    if (state.encFilter == "true" && !item.isEncrypted) return false
                    if (state.encFilter == "false" && item.isEncrypted) return false
                    if (state.section == NavSection.FAVORITES ||
                        (state.section == NavSection.ALBUMS && state.activeSmartAlbum == SmartAlbumKind.FAVORITES)
                    ) {
                        if (!item.isFavorite) return false
                    }
                    if (state.section == NavSection.ALBUMS && state.activeSmartAlbum == null && state.selectedAlbumId != null) {
                        if (item.albumIds?.contains(state.selectedAlbumId) != true) return false
                    }
                    return true
                }
                for (hit in state.smartSearchHits) {
                    val found = itemsById[hit.mediaId] ?: state.smartSearchExtraItems[hit.mediaId] ?: continue
                    if (matchesActiveFilters(found) && seen.add(found.id)) {
                        merged.add(found)
                    }
                }
                for (item in standardMatches) {
                    if (seen.add(item.id)) merged.add(item)
                }
                merged
            }
        }
    }

    val avatarUrl = remember(user.id, user.hasAvatar, user.avatarUpdatedAt, state.serverUrl) {
        if (user.hasAvatar && state.serverUrl.isNotBlank()) {
            viewModel.container.api.userAvatarUrl(user.id, user.avatarUpdatedAt)
        } else {
            null
        }
    }

    val libraryTags = remember(state.items, metaVersion) {
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        for (item in state.items) {
            val tags = if (item.isEncrypted) {
                viewModel.container.vaultManager.getCachedMetadata(item.id)?.tags.orEmpty()
            } else {
                item.tags
            }
            for (t in tags) {
                val clean = t.trim()
                if (clean.isEmpty()) continue
                val key = clean.lowercase()
                val cur = counts[key]
                counts[key] = if (cur == null) clean to 1 else cur.first to (cur.second + 1)
            }
        }
        counts.values.sortedByDescending { it.second }.map { it.first }
    }

    var sharingAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    val uploadableAlbums = remember(state.albums, state.sharedAlbums) {
        state.albums + state.sharedAlbums.filter { it.canUpload }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.showInitialSetupWizard) {
            InitialSetupWizardScreen(
                displayName = user.displayName.ifBlank { user.username },
                vaultStatus = vaultStatus,
                requireEncryption = user.requireEncryption,
                canUseBiometrics = remember { viewModel.canUseBiometrics() },
                hasExistingPin = remember { viewModel.hasAppLockPin() },
                deviceFolders = state.deviceFolders,
                loadingFolders = state.loadingFolders,
                initialMaxCacheSizeMb = maxCacheSizeMb,
                initialMaxThumbCacheSizeMb = maxThumbCacheSizeMb,
                initialSmartSearchEnabled = smartSearchEnabled,
                initialSmartSearchWifiOnly = smartSearchWifiOnly,
                onLoadDeviceFolders = viewModel::loadDeviceFolders,
                onOpenVaultSetup = viewModel::openVaultSetup,
                onOpenVaultUnlock = viewModel::openVaultUnlock,
                onFinish = viewModel::completeInitialSetup,
                onSkip = viewModel::skipInitialSetup,
            )
        } else {
        val activeDownloads = state.downloadQueue.filter { it.status.isActive }
        val activeDownloadCount = activeDownloads.size
        val overallDownloadProgressPct = if (activeDownloads.isEmpty()) {
            0
        } else {
            (activeDownloads.sumOf { it.progress } / activeDownloads.size).coerceIn(0, 100)
        }
        PiksAppShell(
            user = user,
            avatarUrl = avatarUrl,
            imageLoader = viewModel.container.imageLoader,
            section = state.section,
            albumCount = state.albums.size,
            trashCount = user.trashCount,
            vaultStatus = vaultStatus,
            vaultAutoLockDeadlineMs = vaultAutoLockDeadlineMs,
            pendingUploadCount = pendingUploadCount,
            activeDownloadCount = activeDownloadCount,
            overallDownloadProgressPct = overallDownloadProgressPct,
            activeEmptyTrash = state.emptyTrashJob,
            activeBulkTransfer = state.bulkTransferProgress,
            offlineBannerState = when {
                !state.isOnline -> "offline"
                state.serverUnreachable -> "unreachable"
                else -> "online"
            },
            onRetryConnection = viewModel::retryConnection,
            searchQuery = state.searchQuery,
            recentSearches = recentSearches,
            topTags = libraryTags,
            onSelectRecentSearch = viewModel::recordRecentSearch,
            onRemoveRecentSearch = viewModel::removeRecentSearch,
            onClearRecentSearches = viewModel::clearRecentSearches,
            onQuickSearchFilter = viewModel::applyQuickSearchFilter,
            showBottomBar = state.lightboxIndex == null && state.editingMedia == null,
            onSearchChange = viewModel::setSearchQuery,
            onNavigate = viewModel::navigate,
            onVaultAction = viewModel::onVaultToolbarClick,
            onOpenUpload = viewModel::openUploadSheet,
            onOpenDownloads = viewModel::openDownloadsSheet,
            onToggleTheme = viewModel::toggleTheme,
            onLogout = viewModel::logout,
            snackbarHostState = snackbarHostState,
            mainOverlayActive = state.chatTargetAlbum != null,
            liquidGlassEnabled = liquidGlassEnabled,
            showUploadFab = state.selectedIds.isEmpty() &&
                (state.section == NavSection.PHOTOS || state.section == NavSection.FAVORITES || state.section == NavSection.ALBUMS),
            mainOverlay = {
            // Shared album conversation: a solid page pushed in from the right over the main pane (tablets keep
            // the rail/sidebar visible), with the same spring as iOS and no cross-fade
            val lastChatAlbum = remember { arrayOfNulls<AlbumSummary>(1) }
            SideEffect { state.chatTargetAlbum?.let { lastChatAlbum[0] = it } }
            val chatSlideSpec = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 280f)
            AnimatedVisibility(
                visible = state.chatTargetAlbum != null,
                enter = slideInHorizontally(chatSlideSpec) { it },
                exit = slideOutHorizontally(chatSlideSpec) { it },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(20f),
            ) {
                val chatAlbum = state.chatTargetAlbum ?: lastChatAlbum[0]
                if (chatAlbum != null) key(chatAlbum.id) {
                    AlbumChatSheet(
                        album = chatAlbum,
                        currentUserId = user.id,
                        initialMedia = state.chatAttachedMedia,
                        vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED,
                        shareKeyVersion = shareKeyVersion,
                        imageLoader = viewModel.container.imageLoader,
                        avatarUrlFor = { userId, updatedAt ->
                            if (state.serverUrl.isNotBlank()) {
                                viewModel.container.api.userAvatarUrl(userId, updatedAt)
                            } else {
                                null
                            }
                        },
                        onLoadComments = viewModel::loadAlbumComments,
                        cachedConversation = remember(chatAlbum.id) { viewModel.cachedAlbumComments(chatAlbum.id) },
                        pageSettled = transition.currentState == EnterExitState.Visible,
                        onPostComment = viewModel::postAlbumComment,
                        onDeleteComment = viewModel::deleteAlbumComment,
                        onToggleReaction = viewModel::toggleCommentReaction,
                        realtimeEvents = viewModel.realtimeEvents,
                        sseConnected = state.sseConnected,
                        onMarkRead = viewModel::markAlbumCommentsRead,
                        onOpenMedia = viewModel::openMediaFromChat,
                        onShowToast = viewModel::showToast,
                        onTyping = viewModel::sendTyping,
                        onDismiss = viewModel::closeAlbumChat,
                    )
                }
            }
            },
        ) {
            val albumSubKey = state.selectedAlbumId
                ?: state.activeSmartAlbum?.let { "smart_${it.name}" }
                ?: state.selectedOnDeviceFolder?.let { "device_${it.bucketId}" }
            val navTarget = Pair(state.section, albumSubKey)
            AnimatedContent(
                targetState = navTarget,
                transitionSpec = {
                    val fromSec = initialState.first
                    val toSec = targetState.first
                    val tabOrder = listOf(
                        NavSection.PHOTOS,
                        NavSection.ALBUMS,
                        NavSection.LIBRARY,
                        NavSection.SEARCH,
                        NavSection.RECENT,
                        NavSection.FAVORITES,
                        NavSection.PLACES,
                        NavSection.TRASH,
                        NavSection.SETTINGS,
                        NavSection.BACKUP,
                        NavSection.ADMIN,
                    )
                    val isSubPush = (fromSec == NavSection.SETTINGS && toSec == NavSection.BACKUP) ||
                        (initialState.second == null && targetState.second != null)
                    val isSubPop = (fromSec == NavSection.BACKUP && toSec == NavSection.SETTINGS) ||
                        (initialState.second != null && targetState.second == null)

                    when {
                        isSubPush -> {
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 8 } + fadeOut(tween(150)))
                        }
                        isSubPop -> {
                            (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(150)))
                        }
                        else -> {
                            val dir = if (tabOrder.indexOf(toSec) >= tabOrder.indexOf(fromSec)) 1 else -1
                            (slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { dir * (it / 12) } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { -dir * (it / 14) } + fadeOut(tween(130)))
                        }
                    }
                },
                label = "mainTabTransition",
            ) { (targetSection, targetSubKey) ->
                val isDeviceFolderSub = (targetSection == NavSection.LIBRARY || targetSection == NavSection.ALBUMS) &&
                    targetSubKey?.startsWith("device_") == true
                val isSmartAlbumSub = targetSection == NavSection.ALBUMS && targetSubKey?.startsWith("smart_") == true
                val targetAlbumId = if (targetSection == NavSection.ALBUMS && !isDeviceFolderSub && !isSmartAlbumSub) targetSubKey else null
                val targetAlbum = remember(state.albums, state.sharedAlbums, targetAlbumId) {
                    state.albums.firstOrNull { it.id == targetAlbumId }
                        ?: state.sharedAlbums.firstOrNull { it.id == targetAlbumId }
                }
                val smartAlbumTitle = if (isSmartAlbumSub) {
                    when (state.activeSmartAlbum) {
                        SmartAlbumKind.RECENTLY_UPLOADED -> "Recently Uploaded"
                        SmartAlbumKind.FAVORITES -> "Favorites"
                        null -> null
                    }
                } else {
                    null
                }
                when {
                    isDeviceFolderSub && state.selectedOnDeviceFolder != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = LocalTopBarClearance.current,
                                    bottom = LocalBottomBarClearance.current,
                                ),
                        ) {
                        OnDeviceFolderDetailView(
                            folder = state.selectedOnDeviceFolder!!,
                            entries = state.onDeviceFolderItems,
                            loading = state.loadingOnDeviceFolderItems,
                            savedBackupFolders = savedBackupFolders,
                            backedUpIds = backedUpMediaStoreIds,
                            activeUploadIds = activeUploadMediaStoreIds,
                            localFavoriteIds = localFavoriteIds,
                            gridDensity = gridDensity,
                            gridSpacing = gridSpacing,
                            gridAspect = gridAspect,
                            roundedGridCorners = roundedGridCorners,
                            imageLoader = viewModel.container.imageLoader,
                            onBack = viewModel::closeOnDeviceFolder,
                            onToggleAutoSync = viewModel::setOnDeviceFolderAutoSync,
                            onSyncFolderToPiks = viewModel::syncOnDeviceFolderToPiks,
                            onSyncEntriesToPiks = { entries -> viewModel.syncOnDeviceEntriesToPiks(entries) },
                            onToggleLocalFavorite = viewModel::toggleLocalFavorite,
                            onGridDensityChange = viewModel::setGridDensity,
                        )
                        }
                    }

                    targetSection == NavSection.LIBRARY -> {
                        val knownMediaForLibrary = remember(state.items, state.placesItems) {
                            (state.items + state.placesItems).distinctBy { it.id }
                        }
                        LibraryScreen(
                            allKnownItems = knownMediaForLibrary,
                            placesItems = state.placesItems,
                            trashCount = user.trashCount,
                            albumGridColumns = albumGridColumns,
                            gridDensity = gridDensity,
                            roundedGridCorners = roundedGridCorners,
                            vaultStatus = vaultStatus,
                            metaVersion = metaVersion,
                            vaultManager = viewModel.container.vaultManager,
                            faceClustering = viewModel.container.faceClustering,
                            imageLoader = viewModel.container.imageLoader,
                            deviceFolders = state.deviceFolders,
                            deviceFolderItemIds = state.onDeviceFolderItemIds,
                            savedBackupFolders = savedBackupFolders,
                            backedUpIds = backedUpMediaStoreIds,
                            localCleanupScan = state.localCleanupScan,
                            scanningLocalCleanup = state.scanningLocalCleanup,
                            localCleanupProgress = state.localCleanupProgress,
                            localCleanupSummary = state.localCleanupSummary,
                            onAlbumGridColumnsChange = viewModel::setAlbumGridColumns,
                            onGridDensityChange = viewModel::setGridDensity,
                            onOpenSettings = { viewModel.navigate(NavSection.SETTINGS) },
                            onRefreshDeviceFolders = viewModel::loadDeviceFolders,
                            onOpenDeviceFolder = viewModel::openOnDeviceFolder,
                            onToggleDeviceFolderAutoSync = viewModel::setOnDeviceFolderAutoSync,
                            onSyncDeviceFolderNow = viewModel::syncOnDeviceFolderToPiks,
                            onScanLocalCleanup = viewModel::scanLocalCleanup,
                            onClearLocalCleanupSummary = viewModel::clearLocalCleanupSummary,
                            onStartSystemLocalCleanup = viewModel::startSystemLocalCleanup,
                            onSystemLocalCleanupResult = viewModel::onSystemLocalCleanupResult,
                            onDeleteLegacyLocalCleanup = viewModel::deleteLegacyBackedUpMedia,
                            onSuppressNextAppLock = { viewModel.container.appLockManager.suppressNextLockOnce() },
                            onShowToast = viewModel::showToast,
                            onOpenRecent = { viewModel.navigate(NavSection.RECENT) },
                            onOpenFavorites = { viewModel.navigate(NavSection.FAVORITES) },
                            onOpenTrash = { viewModel.navigate(NavSection.TRASH) },
                            onOpenPlaces = { viewModel.navigate(NavSection.PLACES) },
                            onLoadLargestFiles = viewModel::loadLargestFiles,
                            onTrashMediaIds = viewModel::trashMediaIdsFromLibrary,
                            onOpenLightbox = { list, idx -> viewModel.openCustomLightbox(list, idx) },
                        )
                    }

                    targetSection == NavSection.PHOTOS ||
                        targetSection == NavSection.RECENT ||
                        targetSection == NavSection.FAVORITES ||
                        targetSection == NavSection.TRASH ||
                        (targetSection == NavSection.ALBUMS && (targetAlbumId != null || isSmartAlbumSub)) -> {
                        GalleryScreen(
                            section = targetSection,
                            album = targetAlbum,
                            items = visibleItems,
                            totalCount = state.totalCount,
                            nextCursor = state.nextCursor,
                            loading = state.loadingMedia,
                            refreshing = state.refreshing,
                            typeFilter = state.typeFilter,
                            encFilter = state.encFilter,
                            dateFrom = state.dateFrom,
                            dateTo = state.dateTo,
                            gridDensity = gridDensity,
                            roundedGridCorners = roundedGridCorners,
                            gridAspect = gridAspect,
                            gridSpacing = gridSpacing,
                            vaultStatus = vaultStatus,
                            shareKeyVersion = shareKeyVersion,
                            selectedIds = state.selectedIds,
                            deletingIds = state.deletingIds,
                            memories = state.memories,
                            matchingAlbums = matchingAlbums,
                            smartSearchHitCount = if (state.searchQuery.isNotBlank()) state.smartSearchHits.size else 0,
                            imageLoader = viewModel.container.imageLoader,
                            avatarUrlFor = { userId, updatedAt ->
                                if (state.serverUrl.isNotBlank()) {
                                    viewModel.container.api.userAvatarUrl(userId, updatedAt)
                                } else {
                                    null
                                }
                            },
                            onBackFromAlbum = viewModel::closeAlbum,
                            onSetAlbumCover = viewModel::setAlbumCover,
                            onShareAlbum = { sharingAlbum = it },
                            onOpenAlbumChat = { viewModel.openAlbumChat(it) },
                            unreadAlbumChatCount = targetAlbum?.let { state.unreadAlbumCommentCounts[it.id] ?: 0 } ?: 0,
                            onDeleteAlbum = viewModel::deleteAlbum,
                            onLeaveSharedAlbum = viewModel::leaveSharedAlbum,
                            onOpenAlbumFromSearch = { albumId ->
                                viewModel.setSearchQuery("")
                                viewModel.openAlbum(albumId)
                            },
                            onTypeFilterChange = viewModel::setTypeFilter,
                            onEncFilterChange = viewModel::setEncFilter,
                            onDateRangeChange = viewModel::setDateRange,
                            onResetFilters = viewModel::resetFilters,
                            onDensityChange = viewModel::setGridDensity,
                            onRefresh = viewModel::refreshLibrary,
                            onLoadMore = viewModel::loadMoreMedia,
                            onOpenLightbox = viewModel::openLightbox,
                            onOpenMemory = { group -> viewModel.openCustomLightbox(group.items, 0) },
                            onToggleSelect = viewModel::toggleSelect,
                            onSetSelectedIds = viewModel::setSelectedIds,
                            onClearSelection = viewModel::clearSelection,
                            onBulkAction = viewModel::runBulkAction,
                            onBulkAddTag = viewModel::bulkAddTag,
                            onBulkDownload = viewModel::bulkDownloadItems,
                            onBulkShare = { ids ->
                                viewModel.bulkShareItems(ids) { prepared ->
                                    if (prepared.size == 1) {
                                        val p = prepared.first()
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = p.mimeType
                                            putExtra(Intent.EXTRA_STREAM, p.uri)
                                            putExtra(Intent.EXTRA_TITLE, p.filename)
                                            clipData = ClipData.newUri(context.contentResolver, p.filename, p.uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share ${p.filename}"))
                                    } else if (prepared.size > 1) {
                                        val allImages = prepared.all { it.mimeType.startsWith("image/") }
                                        val allVideos = prepared.all { it.mimeType.startsWith("video/") }
                                        val uris = ArrayList(prepared.map { it.uri })
                                        val clip = ClipData.newUri(context.contentResolver, "Piks", uris.first())
                                        for (idx in 1 until uris.size) {
                                            clip.addItem(ClipData.Item(uris[idx]))
                                        }
                                        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                            type = when {
                                                allImages -> "image/*"
                                                allVideos -> "video/*"
                                                else -> "*/*"
                                            }
                                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                            clipData = clip
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share ${prepared.size} items"))
                                    }
                                }
                            },
                            recentTags = recentTags,
                            libraryTags = libraryTags,
                            onOpenAlbumPicker = viewModel::openAlbumPicker,
                            onRemoveFromAlbum = viewModel::removeFromCurrentAlbum,
                            onEmptyTrash = viewModel::emptyTrash,
                            emptyTrashJob = state.emptyTrashJob,
                            trashTotalCount = user.trashCount,
                            trashSizeBytes = user.trashSizeBytes,
                            trashRetentionDays = user.trashRetentionDays,
                            smartAlbumTitle = smartAlbumTitle,
                            onOpenVaultUnlock = viewModel::openVaultUnlock,
                            onOpenUpload = viewModel::openUploadSheet,
                        )
                    }

                    targetSection == NavSection.ALBUMS -> {
                        AlbumsScreen(
                            albums = state.albums,
                            sharedAlbums = state.sharedAlbums,
                            refreshing = state.refreshing,
                            onRefresh = {
                                viewModel.refreshAlbums()
                                viewModel.loadDeviceFolders()
                            },
                            sortMode = albumSortMode,
                            onSortModeChange = viewModel::setAlbumSortMode,
                            albumGridColumns = albumGridColumns,
                            roundedGridCorners = roundedGridCorners,
                            onAlbumGridColumnsChange = viewModel::setAlbumGridColumns,
                            vaultStatus = vaultStatus,
                            shareKeyVersion = shareKeyVersion,
                            imageLoader = viewModel.container.imageLoader,
                            avatarUrlFor = { userId, updatedAt ->
                                if (state.serverUrl.isNotBlank()) {
                                    viewModel.container.api.userAvatarUrl(userId, updatedAt)
                                } else {
                                    null
                                }
                            },
                            onLoadLibraryMedia = viewModel::loadAlbumPickerMedia,
                            onOpenAlbum = viewModel::openAlbum,
                            onCreateAlbum = { name, desc, mediaIds -> viewModel.createAlbum(name, desc, mediaIds) },
                            onRenameAlbum = viewModel::renameAlbum,
                            onDeleteAlbum = viewModel::deleteAlbum,
                            onShareAlbum = { sharingAlbum = it },
                            onLeaveSharedAlbum = viewModel::leaveSharedAlbum,
                            recentlyUploadedCover = state.recentlyUploadedCover,
                            recentlyUploadedCount = state.recentlyUploadedCount,
                            favoritesCover = state.favoritesCover,
                            favoritesCount = state.favoritesCount,
                            onOpenSmartAlbum = viewModel::openSmartAlbum,
                            deviceFolders = state.deviceFolders,
                            deviceFolderItemIds = state.onDeviceFolderItemIds,
                            savedBackupFolders = savedBackupFolders,
                            backedUpIds = backedUpMediaStoreIds,
                            onRefreshDeviceFolders = viewModel::loadDeviceFolders,
                            onOpenDeviceFolder = viewModel::openOnDeviceFolder,
                            onToggleDeviceFolderAutoSync = viewModel::setOnDeviceFolderAutoSync,
                            onSyncDeviceFolderNow = viewModel::syncOnDeviceFolderToPiks,
                        )
                    }

                    targetSection == NavSection.BACKUP -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = LocalTopBarClearance.current,
                                    bottom = LocalBottomBarClearance.current,
                                ),
                        ) {
                        BackupSettingsScreen(
                            settings = backupSettings,
                            albums = uploadableAlbums,
                            savedFolders = savedBackupFolders,
                            deviceFolders = state.deviceFolders,
                            loadingFolders = state.loadingFolders,
                            backedUpCount = backedUpCount,
                            pendingUploadCount = pendingUploadCount,
                            diagnosticBanner = backupDiagnosticBanner,
                            vaultStatus = vaultStatus,
                            requireEncryption = user.requireEncryption,
                            backgroundKeyPersisted = bgKeyPersisted,
                            imageLoader = viewModel.container.imageLoader,
                            onRefreshFolders = viewModel::loadDeviceFolders,
                            onToggleFolder = viewModel::toggleBackupFolder,
                            onUpdateSettings = viewModel::updateBackupSettings,
                            onToggleBgKeyPersistence = viewModel::setBackgroundKeyPersistence,
                            onTriggerBackupNow = viewModel::triggerBackupNow,
                            onOpenUploadQueue = viewModel::openUploadSheet,
                            onBack = { viewModel.navigate(NavSection.SETTINGS) },
                        )
                        }
                    }

                    targetSection == NavSection.SETTINGS -> {
                        SettingsScreen(
                            user = user,
                            avatarUrl = avatarUrl,
                            uploadingAvatar = state.uploadingAvatar,
                            imageLoader = viewModel.container.imageLoader,
                            serverUrl = state.serverUrl,
                            defaultFreeQuotaBytes = state.setupStatus?.effectiveFreeQuotaBytes() ?: 1_073_741_824L,
                            themeMode = themeMode,
                            mapTheme = mapTheme,
                            liquidGlassEnabled = liquidGlassEnabled,
                            accentColorHex = accentColorHex,
                            gridDensity = gridDensity,
                            albumGridColumns = albumGridColumns,
                            roundedGridCorners = roundedGridCorners,
                            gridAspect = gridAspect,
                            gridSpacing = gridSpacing,
                            diagnostics = viewModel.container.diagnostics,
                            vaultStatus = vaultStatus,
                            backgroundKeyPersisted = bgKeyPersisted,
                            backupSettings = backupSettings,
                            backedUpCount = backedUpCount,
                            maxCacheSizeMb = maxCacheSizeMb,
                            maxThumbCacheSizeMb = maxThumbCacheSizeMb,
                            cacheStats = cacheStats,
                            localCleanupScan = state.localCleanupScan,
                            scanningLocalCleanup = state.scanningLocalCleanup,
                            localCleanupProgress = state.localCleanupProgress,
                            localCleanupSummary = state.localCleanupSummary,
                            appLockSettings = appLockSettings,
                            canUseBiometrics = remember { viewModel.canUseBiometrics() },
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetMapTheme = viewModel::setMapTheme,
                            onSetLiquidGlassEnabled = viewModel::setLiquidGlassEnabled,
                            onSetAccentColorHex = viewModel::setAccentColorHex,
                            onResetAccentColor = viewModel::resetAccentColor,
                            onSetGridDensity = viewModel::setGridDensity,
                            onSetAlbumGridColumns = viewModel::setAlbumGridColumns,
                            onSetRoundedGridCorners = viewModel::setRoundedGridCorners,
                            onSetGridAspect = viewModel::setGridAspect,
                            onSetGridSpacing = viewModel::setGridSpacing,
                            onSetMaxCacheSizeMb = viewModel::setMaxCacheSizeMb,
                            onSetMaxThumbCacheSizeMb = viewModel::setMaxThumbCacheSizeMb,
                            onClearCache = viewModel::clearMediaCache,
                            onClearThumbCache = viewModel::clearThumbCache,
                            onRefreshCacheStats = viewModel::refreshCacheStats,
                            onScanLocalCleanup = viewModel::scanLocalCleanup,
                            onClearLocalCleanupSummary = viewModel::clearLocalCleanupSummary,
                            onStartSystemLocalCleanup = viewModel::startSystemLocalCleanup,
                            onSystemLocalCleanupResult = viewModel::onSystemLocalCleanupResult,
                            onDeleteLegacyLocalCleanup = viewModel::deleteLegacyBackedUpMedia,
                            onSuppressNextAppLock = { viewModel.container.appLockManager.suppressNextLockOnce() },
                            onPickAvatar = {
                                viewModel.container.appLockManager.suppressNextLockOnce()
                                avatarPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onDeleteAvatar = viewModel::deleteProfileAvatar,
                            onVerifyAppLockPin = viewModel::verifyAppLockPin,
                            onEnableAppLockWithPin = viewModel::enableAppLockWithPin,
                            onChangeAppLockPin = viewModel::changeAppLockPin,
                            onDisableAppLock = viewModel::disableAppLock,
                            onSetBiometricUnlock = viewModel::setBiometricUnlock,
                            onSetLinkVaultUnlock = viewModel::setLinkVaultUnlock,
                            biometricVaultEnabled = biometricVaultEnabled,
                            onSetBiometricVaultUnlock = viewModel::setBiometricVaultUnlock,
                            onSetAppLockTimeout = viewModel::setAppLockTimeout,
                            onLockAppNow = viewModel::lockAppNow,
                            onUpdateProfile = viewModel::updateProfile,
                            onChangePassword = viewModel::changePassword,
                            onOpenVaultSetup = viewModel::openVaultSetup,
                            onOpenVaultUnlock = viewModel::openVaultUnlock,
                            onLockVault = {
                                viewModel.container.vaultManager.lockVault()
                                viewModel.refreshCacheStats()
                                viewModel.showToast("Vault locked")
                            },
                            onOpenRotatePassphrase = viewModel::openRotatePassphrase,
                            onToggleBgKeyPersistence = viewModel::setBackgroundKeyPersistence,
                            onOpenBackupSettings = { viewModel.navigate(NavSection.BACKUP) },
                            onOpenAdmin = { viewModel.navigate(NavSection.ADMIN) },
                            onRunSetupWizardAgain = viewModel::reopenSetupWizard,
                            smartSearchEnabled = smartSearchEnabled,
                            smartSearchWifiOnly = smartSearchWifiOnly,
                            maxSearchIndexSizeMb = maxSearchIndexSizeMb,
                            smartSearchUiState = smartSearchUiState,
                            faceGroupingStrictness = faceGroupingStrictness,
                            faceMatchAccessories = faceMatchAccessories,
                            onSetSmartSearchEnabled = viewModel::setSmartSearchEnabled,
                            onSetSmartSearchWifiOnly = viewModel::setSmartSearchWifiOnly,
                            onSetMaxSearchIndexSizeMb = viewModel::setMaxSearchIndexSizeMb,
                            onSetFaceGroupingStrictness = viewModel::setFaceGroupingStrictness,
                            onSetFaceMatchAccessories = viewModel::setFaceMatchAccessories,
                            onRegroupPeopleNow = viewModel::regroupPeopleNow,
                            onDownloadSmartSearchModel = viewModel::downloadSmartSearchModel,
                            onIndexSmartSearchNow = viewModel::indexSmartSearchNow,
                            onRebuildSmartSearchIndex = viewModel::rebuildSmartSearchIndex,
                            onDeleteSmartSearchModelAndIndex = viewModel::deleteSmartSearchModelAndIndex,
                            instantMessagesEnabled = instantMessagesEnabled,
                            realtimeConnected = state.sseConnected,
                            onSetInstantMessages = viewModel::setInstantMessagesEnabled,
                            onSendTestNotification = viewModel::sendTestNotification,
                            onLogout = viewModel::logout,
                        )
                    }

                    targetSection == NavSection.PLACES -> {
                        PlacesScreen(
                            items = state.placesItems,
                            loading = state.placesLoading,
                            vaultStatus = vaultStatus,
                            metaVersion = metaVersion,
                            mapTheme = mapTheme,
                            vaultManager = viewModel.container.vaultManager,
                            placeNameResolver = viewModel.container.placeNameResolver,
                            imageLoader = viewModel.container.imageLoader,
                            onRefresh = viewModel::loadPlaces,
                            onSetMapTheme = viewModel::setMapTheme,
                            onOpenVaultUnlock = viewModel::openVaultUnlock,
                            onOpenPlaceLightbox = { list, idx -> viewModel.openCustomLightbox(list, idx) },
                        )
                    }

                    targetSection == NavSection.SEARCH -> {
                        val searchQueryLower = state.searchQuery.trim().lowercase()
                        val namedPeople = remember(peopleUiState.people) {
                            peopleUiState.people.filter { it.name.isNotBlank() }
                        }
                        val matchingPeople = remember(namedPeople, searchQueryLower) {
                            if (searchQueryLower.isEmpty()) emptyList()
                            else namedPeople.filter { it.name.lowercase().contains(searchQueryLower) }
                        }
                        val matchingAlbums = remember(state.albums, state.sharedAlbums, searchQueryLower) {
                            if (searchQueryLower.isEmpty()) {
                                emptyList()
                            } else {
                                (state.albums + state.sharedAlbums).filter {
                                    it.name.lowercase().contains(searchQueryLower) ||
                                        it.description.lowercase().contains(searchQueryLower)
                                }
                            }
                        }
                        val searchItems = remember(visibleItems, matchingPeople, state.items, state.placesItems) {
                            if (matchingPeople.isEmpty()) {
                                visibleItems
                            } else {
                                val personMediaIds = matchingPeople.flatMap { it.mediaIds }.toSet()
                                val pool = (state.items + state.placesItems).associateBy { it.id }
                                val personMedia = personMediaIds.mapNotNull { pool[it] }
                                val seen = HashSet<String>()
                                buildList {
                                    for (m in personMedia) if (seen.add(m.id)) add(m)
                                    for (m in visibleItems) if (seen.add(m.id)) add(m)
                                }
                            }
                        }
                        SearchScreen(
                            searchQuery = state.searchQuery,
                            items = searchItems,
                            loading = state.loadingMedia,
                            typeFilter = state.typeFilter,
                            encFilter = state.encFilter,
                            roundedGridCorners = roundedGridCorners,
                            vaultStatus = vaultStatus,
                            smartSearchEnabled = smartSearchEnabled,
                            smartSearchUiState = smartSearchUiState,
                            smartSearchHitCount = if (state.searchQuery.isNotBlank()) state.smartSearchHits.size else 0,
                            recentSearches = recentSearches,
                            topTags = libraryTags,
                            matchingAlbums = matchingAlbums,
                            namedPeople = namedPeople,
                            matchingPeople = matchingPeople,
                            imageLoader = viewModel.container.imageLoader,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onSubmitSearch = viewModel::triggerImmediateSmartSearch,
                            onRemoveRecentSearch = viewModel::removeRecentSearch,
                            onClearRecentSearches = viewModel::clearRecentSearches,
                            onTypeFilterChange = viewModel::setTypeFilter,
                            onEncFilterChange = viewModel::setEncFilter,
                            onOpenFavorites = { viewModel.navigate(NavSection.FAVORITES) },
                            onOpenSettings = { viewModel.navigate(NavSection.SETTINGS) },
                            onOpenAlbum = viewModel::openAlbum,
                            onSelectPerson = { person ->
                                viewModel.setSearchQuery(person.name)
                            },
                            onOpenItem = { list, idx -> viewModel.openCustomLightbox(list, idx) },
                        )
                    }

                    targetSection == NavSection.ADMIN && user.isAdmin -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = LocalTopBarClearance.current,
                                    bottom = LocalBottomBarClearance.current,
                                ),
                        ) {
                        AdminScreen(
                            currentUserId = user.id,
                            overview = state.adminOverview,
                            users = state.adminUsers,
                            storage = state.adminStorage,
                            settings = state.adminSettings,
                            loading = state.adminLoading,
                            imageLoader = viewModel.container.imageLoader,
                            avatarUrlFor = { userId, updatedAt ->
                                if (state.serverUrl.isNotBlank()) {
                                    viewModel.container.api.userAvatarUrl(userId, updatedAt)
                                } else {
                                    null
                                }
                            },
                            onRefresh = viewModel::loadAdminData,
                            onRetrySync = viewModel::adminRetrySync,
                            onUpdateSettings = viewModel::adminUpdateSettings,
                            onCreateUser = viewModel::adminCreateUser,
                            onUpdateUser = viewModel::adminUpdateUser,
                            onRevokeUserSessions = viewModel::adminRevokeUserSessions,
                            onDeleteUser = viewModel::adminDeleteUser,
                        )
                        }
                    }
                }
            }
        }

        // Full-screen Lightbox overlay with 60fps scale/fade transition
        var lastLightboxIndex by remember { mutableStateOf(0) }
        val activeLightboxItems = state.customLightboxItems ?: visibleItems
        val lbIndex = state.lightboxIndex
        if (lbIndex != null) {
            lastLightboxIndex = lbIndex
        }
        AnimatedVisibility(
            visible = lbIndex != null && activeLightboxItems.isNotEmpty(),
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.95f, animationSpec = tween(150, easing = FastOutSlowInEasing)),
        ) {
            if (activeLightboxItems.isNotEmpty()) {
                val activeAlbum = if (state.section == NavSection.ALBUMS && state.selectedAlbumId != null) {
                    state.albums.firstOrNull { it.id == state.selectedAlbumId }
                        ?: state.sharedAlbums.firstOrNull { it.id == state.selectedAlbumId }
                } else {
                    null
                }
                val activeSharedAlbum = activeAlbum?.takeIf { it.isSharedWithMe }
                val activeCommentableAlbum = activeAlbum?.takeIf { it.isShared || it.isSharedWithMe }
                val isViewingSharedAlbum = activeSharedAlbum != null
                LightboxScreen(
                    items = activeLightboxItems,
                    initialIndex = lastLightboxIndex.coerceIn(0, activeLightboxItems.lastIndex),
                    albums = state.albums,
                    isTrashView = state.section == NavSection.TRASH && state.customLightboxItems == null,
                    allowDelete = !isViewingSharedAlbum,
                    allowDownload = activeSharedAlbum?.allowDownload ?: true,
                    currentUserId = user.id,
                    shareKeyVersion = shareKeyVersion,
                    vaultStatus = vaultStatus,
                    activeDownload = state.activeDownload,
                    container = viewModel.container,
                    onClose = viewModel::closeLightbox,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToAlbum = { viewModel.openAlbumPicker(listOf(it.id)) },
                    onDownload = viewModel::downloadItem,
                    onDelete = viewModel::deleteItem,
                    onRestore = viewModel::restoreItem,
                    onUpdateTags = viewModel::updateMediaTags,
                    recentTags = recentTags,
                    libraryTags = libraryTags,
                    onEncryptedThumbGenerated = viewModel::markMediaHasThumb,
                    onOpenVaultUnlock = viewModel::openVaultUnlock,
                    onEditPhoto = viewModel::openPhotoEditor,
                    onOpenDownloads = viewModel::openDownloadsSheet,
                    onCommentOnPhoto = activeCommentableAlbum?.let { album ->
                        { media -> viewModel.openAlbumChat(album, media) }
                    },
                )
            }
        }

        // Full-screen non-destructive In-App Photo Editor overlay
        state.editingMedia?.let { editItem ->
            PhotoEditorScreen(
                item = editItem,
                container = viewModel.container,
                onSaveToPiks = viewModel::uploadEditedPhotoCopy,
                onSaveToDevice = viewModel::saveEditedPhotoToDevice,
                onClose = viewModel::closePhotoEditor,
            )
        }
        }

        // Global floating toast banner with live 5s Undo countdown (works over both gallery & Lightbox)
        val toastBottomPad = when {
            state.showInitialSetupWizard || state.lightboxIndex != null || state.editingMedia != null -> 20.dp
            state.selectedIds.isNotEmpty() -> 182.dp
            else -> 76.dp
        }
        // Tablets: toasts sit at the top right of the main pane, just below the header
        val toastAtTop = currentPiksShellLayout() != PiksShellLayout.BOTTOM_BAR &&
            !state.showInitialSetupWizard && state.lightboxIndex == null && state.editingMedia == null
        PiksToastBanner(
            toast = state.activeToast,
            onDismiss = viewModel::dismissToast,
            fromTop = toastAtTop,
            modifier = if (toastAtTop) {
                Modifier
                    .align(Alignment.TopEnd)
                    .piksTopBarPadding()
                    .padding(top = PiksHeaderHeight + 10.dp, end = 4.dp)
                    .widthIn(max = 440.dp)
                    .zIndex(30f)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = toastBottomPad)
                    .zIndex(30f)
            },
        )
    }

    // Transfers (Uploads & Downloads) Bottom Sheet
    if (state.showUploadSheet) {
        UploadQueueSheet(
            tasks = uploadQueue,
            downloadTasks = state.downloadQueue,
            activeTab = state.activeTransfersTab,
            onSelectTab = viewModel::setActiveTransfersTab,
            shareKeyVersion = shareKeyVersion,
            albums = uploadableAlbums,
            imageLoader = viewModel.container.imageLoader,
            defaultEncrypt = if (user.requireEncryption) true else user.encryptByDefault,
            encryptionRequired = user.requireEncryption,
            defaultQuality = backupSettings.uploadQuality,
            defaultSaverTarget = backupSettings.storageSaverTarget,
            defaultAlbumId = state.selectedAlbumId,
            vaultStatus = vaultStatus,
            diagnosticBanner = backupDiagnosticBanner,
            isStagingUploads = state.isStagingUploads,
            stagingUploadsLabel = state.stagingUploadsLabel,
            pendingSharedUris = pendingSharedUris,
            onConfirmSharedUpload = { uris, encrypt, quality, saverTarget, albumId ->
                viewModel.enqueueManualUploads(
                    uris = uris,
                    encrypt = encrypt,
                    uploadQuality = quality,
                    storageSaverTarget = saverTarget,
                    albumId = albumId,
                    origin = UploadOrigin.SHARE,
                    onAccepted = onConsumeSharedUris,
                )
            },
            onCancelSharedUpload = onConsumeSharedUris,
            onPickMedia = { encrypt, quality, saverTarget, albumId ->
                pendingPickEncrypt = user.requireEncryption || encrypt
                pendingPickQuality = quality
                pendingPickSaverTarget = saverTarget
                pendingPickAlbumId = albumId
                viewModel.container.appLockManager.suppressNextLockOnce()
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                )
            },
            onOpenVaultSetup = viewModel::openVaultSetup,
            onOpenVaultUnlock = viewModel::openVaultUnlock,
            onRetryAll = viewModel::retryFailedUploads,
            onRetryTask = viewModel::retrySingleUpload,
            onCancelTask = viewModel::cancelSingleUpload,
            onClearCompleted = viewModel::clearCompletedUploads,
            onRetryDownload = viewModel::retryDownloadTask,
            onCancelDownload = viewModel::cancelDownloadTask,
            onRetryFailedDownloads = viewModel::retryFailedDownloads,
            onClearCompletedDownloads = viewModel::clearCompletedDownloads,
            onDismiss = viewModel::closeUploadSheet,
        )
    }

    // Vault Dialogs (mandatory Recovery Key on account creation / migration, or mandatory Vault passphrase when admin enforces encryption)
    val mandatoryVaultSetup = user.requireEncryption && vaultStatus == VaultStatus.NOT_SETUP && !state.showInitialSetupWizard
    val hasPendingRecoveryKey = !state.pendingRecoveryKey.isNullOrBlank()
    if (state.showVaultSetup || hasPendingRecoveryKey || mandatoryVaultSetup) {
        VaultSetupDialog(
            initialRecoveryKey = state.pendingRecoveryKey,
            mandatory = mandatoryVaultSetup || hasPendingRecoveryKey,
            onSetupVault = { passphrase -> viewModel.setupVault(passphrase) },
            onDone = {
                viewModel.dismissPendingRecoveryKey()
                viewModel.closeVaultSetup()
                viewModel.showToast("Encryption Vault enabled & unlocked")
            },
            onDismiss = {
                if (!mandatoryVaultSetup && !hasPendingRecoveryKey) {
                    viewModel.closeVaultSetup()
                }
            },
        )
    }

    if (state.showVaultUnlock) {
        val deviceHasBiometrics = viewModel.canUseBiometrics()
        val canQuickBio = deviceHasBiometrics && (
            biometricVaultEnabled ||
                (appLockSettings.enabled && appLockSettings.linkVaultUnlock && appLockSettings.biometricEnabled && viewModel.hasAppLockVaultLink())
            ) && viewModel.hasBiometricVaultUnlock()
        VaultUnlockDialog(
            canQuickBiometricUnlock = canQuickBio,
            canEnrollBiometricUnlock = deviceHasBiometrics && !biometricVaultEnabled,
            onUnlockWithBiometrics = viewModel::unlockVaultWithBiometrics,
            onUnlockWithPassphrase = { pw, enableBio -> viewModel.unlockVaultWithPassphrase(pw, enableBio) },
            onUnlockWithRecovery = { rk -> viewModel.unlockVaultWithRecovery(rk) },
            onDismiss = viewModel::closeVaultUnlock,
        )
    }

    if (state.showRotatePassphrase) {
        VaultRotatePassphraseDialog(
            onRotate = { newPass -> viewModel.rotateVaultPassphrase(newPass) },
            onDismiss = viewModel::closeRotatePassphrase,
        )
    }

    // Album Picker Dialog
    state.albumPickerTargetIds?.let { targetIds ->
        AlbumPickerDialog(
            albums = uploadableAlbums,
            itemCount = targetIds.size,
            onSelectAlbum = { albumId -> viewModel.addItemsToAlbum(albumId, targetIds) },
            onCreateAndAdd = { name ->
                viewModel.createAlbum(name = name, mediaIds = targetIds)
                viewModel.closeAlbumPicker()
            },
            onDismiss = viewModel::closeAlbumPicker,
        )
    }

    // Album Sharing Bottom Sheet
    sharingAlbum?.let { target ->
        ShareAlbumSheet(
            album = target,
            vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED,
            requireEncryption = user.requireEncryption,
            imageLoader = viewModel.container.imageLoader,
            avatarUrlFor = { userId, updatedAt ->
                if (state.serverUrl.isNotBlank()) {
                    viewModel.container.api.userAvatarUrl(userId, updatedAt)
                } else {
                    null
                }
            },
            onSearchUsers = viewModel::searchShareableUsers,
            onLoadShares = viewModel::getAlbumShares,
            onSyncOrRotateKey = viewModel::ensureAskAndWrapAlbumItems,
            onUpsertUserShare = viewModel::upsertAlbumUserShare,
            onUpdateUserShare = viewModel::updateAlbumUserShare,
            onRemoveUserShare = viewModel::removeAlbumUserShare,
            onCreatePublicLink = viewModel::createAlbumPublicLink,
            onBuildPublicLinkUrl = viewModel::buildPublicLinkUrl,
            onDeletePublicLink = viewModel::deleteAlbumPublicLink,
            onShowToast = viewModel::showToast,
            onDismiss = { sharingAlbum = null },
        )
    }

    // Password verification dialog for deleting encrypted items
    state.passwordPrompt?.let { prompt ->
        PiksPasswordConfirmDialog(
            title = prompt.title,
            description = prompt.description,
            confirmLabel = prompt.confirmLabel,
            error = state.passwordPromptError,
            submitting = state.passwordPromptSubmitting,
            onConfirm = viewModel::submitPasswordPrompt,
            onDismiss = viewModel::dismissPasswordPrompt,
        )
    }
}
