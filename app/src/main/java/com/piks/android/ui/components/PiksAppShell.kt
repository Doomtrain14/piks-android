package com.piks.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableIntStateOf
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.BuildConfig
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.EmptyTrashJobStatus
import com.piks.android.data.api.UserProfile
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.viewmodel.BulkTransferProgress
import com.piks.android.viewmodel.ToastBannerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class NavSection {
    PHOTOS,
    ALBUMS,
    LIBRARY,
    RECENT,
    FAVORITES,
    PLACES,
    SEARCH,
    TRASH,
    SETTINGS,
    BACKUP,
    ADMIN,
}

private fun isLibraryTabActive(section: NavSection): Boolean =
    section == NavSection.LIBRARY ||
        section == NavSection.RECENT ||
        section == NavSection.FAVORITES ||
        section == NavSection.PLACES ||
        section == NavSection.TRASH

@Composable
fun PiksAppShell(
    user: UserProfile,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    section: NavSection,
    albumCount: Int,
    trashCount: Int = 0,
    vaultStatus: VaultStatus,
    vaultAutoLockDeadlineMs: Long? = null,
    pendingUploadCount: Int,
    activeDownloadCount: Int = 0,
    overallDownloadProgressPct: Int = 0,
    activeEmptyTrash: EmptyTrashJobStatus? = null,
    activeBulkTransfer: BulkTransferProgress? = null,
    offlineBannerState: String = "online", // "online" | "offline" | "unreachable"
    onRetryConnection: () -> Unit = {},
    searchQuery: String,
    recentSearches: List<String> = emptyList(),
    topTags: List<String> = emptyList(),
    onSelectRecentSearch: (String) -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onQuickSearchFilter: (String) -> Unit = {},
    showBottomBar: Boolean = true,
    onSearchChange: (String) -> Unit,
    onNavigate: (NavSection) -> Unit,
    onVaultAction: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onLogout: () -> Unit,
    snackbarHostState: SnackbarHostState,
    /** Full-height page over the main pane only (tablets keep the rail/sidebar visible), e.g. album chat. */
    mainOverlayActive: Boolean = false,
    mainOverlay: @Composable BoxScope.() -> Unit = {},
    /** Tablets show Upload as a lower-right FAB on library pages (hidden while selecting). */
    showUploadFab: Boolean = true,
    /** iOS-style translucent Liquid Glass chrome & blur; default false uses Material 3. */
    liquidGlassEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = PiksThemeColors.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val shellFocusManager = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(section) {
        if (searchFocused) {
            shellFocusManager.clearFocus()
            searchFocused = false
        }
    }

    fun selectSection(target: NavSection) {
        shellFocusManager.clearFocus()
        searchFocused = false
        onNavigate(target)
        scope.launch { drawerState.close() }
    }

    val shellLayout = currentPiksShellLayout()
    // Phones never have a sidebar/drawer; tablets & desktop keep rail/permanent drawer
    LaunchedEffect(shellLayout) {
        if (shellLayout != PiksShellLayout.RAIL) drawerState.snapTo(DrawerValue.Closed)
    }
    val hasActiveBackgroundTask = pendingUploadCount > 0 ||
        activeDownloadCount > 0 ||
        activeEmptyTrash?.isRunning == true ||
        activeBulkTransfer != null
    val drawerContent: @Composable () -> Unit = {
        PiksDrawerContent(
            user = user,
            avatarUrl = avatarUrl,
            imageLoader = imageLoader,
            section = section,
            albumCount = albumCount,
            trashCount = trashCount,
            vaultStatus = vaultStatus,
            vaultAutoLockDeadlineMs = vaultAutoLockDeadlineMs,
            hasActiveBackgroundTask = hasActiveBackgroundTask,
            onSelect = ::selectSection,
            onVaultAction = onVaultAction,
            onToggleTheme = onToggleTheme,
            onLogout = {
                scope.launch { drawerState.close() }
                showSignOutConfirm = true
            },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Only tablets with NavigationRail use the slide-over drawer; phones have NO sidebar at all
        gesturesEnabled = shellLayout == PiksShellLayout.RAIL &&
            !mainOverlayActive &&
            (section != NavSection.PLACES || drawerState.isOpen),
        drawerContent = {
            if (shellLayout == PiksShellLayout.RAIL) {
                ModalDrawerSheet(
                    drawerContainerColor = c.surface,
                    drawerContentColor = c.ink,
                    modifier = Modifier.width(292.dp),
                ) {
                    drawerContent()
                }
            }
        },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
        when (shellLayout) {
            PiksShellLayout.PERMANENT_DRAWER -> {
                PermanentDrawerSheet(
                    drawerContainerColor = c.surface,
                    drawerContentColor = c.ink,
                    drawerShape = RectangleShape,
                    modifier = Modifier.width(280.dp),
                ) {
                    drawerContent()
                }
                VerticalDivider(color = c.border)
            }
            PiksShellLayout.RAIL -> {
                PiksNavigationRail(
                    section = section,
                    onOpenMenu = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        scope.launch { drawerState.open() }
                    },
                    onSelect = ::selectSection,
                )
                VerticalDivider(color = c.border)
            }
            PiksShellLayout.BOTTOM_BAR -> Unit
        }
        val density = LocalDensity.current
        var mainWidth by remember { mutableStateOf(Dp.Unspecified) }
        val shellHaze = remember { HazeState() }
        val floatingNavState = remember { PiksFloatingNavState() }
        val navScroll = rememberPiksFloatingNavScrollConnection(floatingNavState)
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        var topBarHeightPx by remember { mutableIntStateOf(0) }
        var glassBarHeightPx by remember { mutableIntStateOf(0) }
        var m3BarHeightPx by remember { mutableIntStateOf(0) }
        val topBarHeightDp = if (topBarHeightPx > 0) with(density) { topBarHeightPx.toDp() } else PiksHeaderHeight
        val glassBarHeightDp = if (glassBarHeightPx > 0) with(density) { glassBarHeightPx.toDp() } else 82.dp + navInset
        val m3BarHeightDp = if (m3BarHeightPx > 0) with(density) { m3BarHeightPx.toDp() } else 80.dp + navInset
        val showingPhoneBottomBar = shellLayout == PiksShellLayout.BOTTOM_BAR && showBottomBar

        // Reset collapsed Liquid Glass pill whenever user switches tabs or switches back to Material 3
        LaunchedEffect(section, liquidGlassEnabled) {
            floatingNavState.minimized = false
        }

        // Material 3 docks a conventional bottom NavigationBar; Liquid Glass floats above full-bleed content.
        // The translucent frosted header blur is active in BOTH modes so scrolling photos always frost beneath it.
        val dockedBottomPad by animateDpAsState(
            targetValue = when {
                liquidGlassEnabled -> 0.dp
                showingPhoneBottomBar -> m3BarHeightDp
                else -> navInset
            },
            animationSpec = tween(260, easing = FastOutSlowInEasing),
            label = "dockedBottomPad",
        )
        val bottomClearance by animateDpAsState(
            targetValue = when {
                !liquidGlassEnabled -> 0.dp
                showingPhoneBottomBar -> glassBarHeightDp
                else -> navInset
            },
            animationSpec = tween(260, easing = FastOutSlowInEasing),
            label = "glassBottomClearance",
        )
        val activeBarHeightDp = if (liquidGlassEnabled) glassBarHeightDp else m3BarHeightDp

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(c.canvas)
                .then(
                    if (liquidGlassEnabled && showingPhoneBottomBar && section != NavSection.PLACES) {
                        Modifier.nestedScroll(navScroll)
                    } else {
                        Modifier
                    },
                )
                .onSizeChanged { mainWidth = with(density) { it.width.toDp() } },
        ) {
        CompositionLocalProvider(
            LocalPiksContentWidth provides mainWidth,
            LocalLiquidGlassEnabled provides liquidGlassEnabled,
            LocalShellHaze provides shellHaze,
            LocalPiksFloatingNav provides floatingNavState,
            LocalTopBarClearance provides topBarHeightDp.coerceAtLeast(0.dp),
            LocalBottomBarClearance provides bottomClearance.coerceAtLeast(0.dp),
        ) {
            // Content always draws beneath the translucent frosted top header with Haze permanently attached
            // so header blur works reliably in BOTH Material 3 and Liquid Glass and across live toggles.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = dockedBottomPad.coerceAtLeast(0.dp))
                    .haze(shellHaze),
            ) {
                content()
            }

            // Translucent frosted glass header (active on BOTH Material 3 and Liquid Glass, just like iOS)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height },
            ) {
                PiksTopBar(
                    user = user,
                    avatarUrl = avatarUrl,
                    imageLoader = imageLoader,
                    section = section,
                    hazeState = shellHaze,
                    searchQuery = searchQuery,
                    onSearchChange = {
                        onSearchChange(it)
                        if (section == NavSection.SETTINGS || section == NavSection.ADMIN || section == NavSection.BACKUP) {
                            onNavigate(NavSection.PHOTOS)
                        }
                    },
                    recentSearches = recentSearches,
                    topTags = topTags,
                    onSelectRecentSearch = { q ->
                        onSearchChange(q)
                        onSelectRecentSearch(q)
                        if (section == NavSection.SETTINGS || section == NavSection.ADMIN || section == NavSection.BACKUP) {
                            onNavigate(NavSection.PHOTOS)
                        }
                    },
                    onRemoveRecentSearch = onRemoveRecentSearch,
                    onClearRecentSearches = onClearRecentSearches,
                    onQuickSearchFilter = onQuickSearchFilter,
                    pendingUploadCount = pendingUploadCount,
                    activeDownloadCount = activeDownloadCount,
                    overallDownloadProgressPct = overallDownloadProgressPct,
                    activeEmptyTrash = activeEmptyTrash,
                    activeBulkTransfer = activeBulkTransfer,
                    offlineBannerState = offlineBannerState,
                    onRetryConnection = onRetryConnection,
                    onOpenDrawer = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        scope.launch { drawerState.open() }
                    },
                    showMenuButton = false,
                    tabletChrome = shellLayout != PiksShellLayout.BOTTOM_BAR,
                    onLogoClick = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onNavigate(NavSection.PHOTOS)
                    },
                    onBackToLibrary = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onNavigate(NavSection.LIBRARY)
                    },
                    onBackToSettings = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onNavigate(NavSection.SETTINGS)
                    },
                    onOpenProfile = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        showProfileSheet = true
                    },
                    onOpenUpload = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onOpenUpload()
                    },
                    onOpenDownloads = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onOpenDownloads()
                    },
                    searchFocused = searchFocused,
                    onSearchFocusedChange = { searchFocused = it },
                )
            }

            // Animated transition between Sanka-style floating Liquid Glass bottom bar and docked Material 3 NavigationBar
            androidx.compose.animation.AnimatedVisibility(
                visible = showingPhoneBottomBar && liquidGlassEnabled,
                enter = slideInVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) { it } +
                    scaleIn(initialScale = 0.88f, animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(240)),
                exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } +
                    scaleOut(targetScale = 0.90f, animationSpec = tween(180)) +
                    fadeOut(tween(170)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) glassBarHeightPx = it.height },
            ) {
                PiksLiquidGlassBottomBar(
                    section = section,
                    minimized = floatingNavState.minimized,
                    hazeState = shellHaze,
                    onSelect = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        if (it == section) {
                            floatingNavState.minimized = false
                        } else {
                            onNavigate(it)
                        }
                    },
                    onExpand = { floatingNavState.minimized = false },
                )
            }

            // Conventional docked full-width Android Material 3 NavigationBar (default)
            androidx.compose.animation.AnimatedVisibility(
                visible = showingPhoneBottomBar && !liquidGlassEnabled,
                enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { it } +
                    fadeIn(tween(240)),
                exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } +
                    fadeOut(tween(170)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) m3BarHeightPx = it.height },
            ) {
                PiksMaterial3BottomBar(
                    section = section,
                    onSelect = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onNavigate(it)
                    },
                )
            }

            // Tablets: Upload is the main pane's lower-right floating action (Material FAB placement)
            if (shellLayout != PiksShellLayout.BOTTOM_BAR && showUploadFab && !mainOverlayActive) {
                ExtendedFloatingActionButton(
                    onClick = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onOpenUpload()
                    },
                    containerColor = c.accent,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Outlined.Upload, contentDescription = null) },
                    text = { Text(if (pendingUploadCount > 0) "Upload · $pendingUploadCount" else "Upload") },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(16.dp),
                )
            }

            mainOverlay()

            if (shellLayout == PiksShellLayout.BOTTOM_BAR) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (showingPhoneBottomBar) activeBarHeightDp + 4.dp else navInset + 8.dp),
                )
            } else {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .piksTopBarPadding()
                        .padding(top = PiksHeaderHeight + 8.dp, end = 8.dp)
                        .widthIn(max = 440.dp),
                )
            }
        }
        }
        }
    }

    if (showProfileSheet) {
        PiksProfileMenuSheet(
            user = user,
            avatarUrl = avatarUrl,
            imageLoader = imageLoader,
            pendingUploadCount = pendingUploadCount,
            onDismiss = { showProfileSheet = false },
            onOpenUpload = {
                showProfileSheet = false
                onOpenUpload()
            },
            onOpenSettings = {
                showProfileSheet = false
                onNavigate(NavSection.SETTINGS)
            },
            onOpenAdmin = {
                showProfileSheet = false
                onNavigate(NavSection.ADMIN)
            },
            onRequestSignOut = {
                showProfileSheet = false
                showSignOutConfirm = true
            },
        )
    }

    if (showSignOutConfirm) {
        PiksConfirmDialog(
            title = "Sign out of Piks?",
            description = "You will need to sign in again to access your encrypted library on this device.",
            confirmLabel = "Sign out",
            danger = true,
            onConfirm = {
                showSignOutConfirm = false
                onLogout()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PiksProfileMenuSheet(
    user: UserProfile,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    pendingUploadCount: Int,
    onDismiss: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdmin: () -> Unit,
    onRequestSignOut: () -> Unit,
) {
    val c = PiksThemeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val emailOrHandle = user.email?.takeIf { it.isNotBlank() } ?: "@${user.username}"
    val photoBytes = user.photoBytes.coerceAtLeast(0L)
    val videoBytes = user.videoBytes.coerceAtLeast(0L)
    val denom = if (user.quotaBytes > 0L) {
        user.quotaBytes.toFloat()
    } else {
        maxOf(1L, photoBytes + videoBytes, user.usedBytes).toFloat()
    }
    val photoFrac = (photoBytes / denom).coerceIn(0f, 1f)
    val videoFrac = (videoBytes / denom).coerceIn(0f, (1f - photoFrac).coerceAtLeast(0f))
    val serverVer = user.serverVersion?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // User Card with Sanka-style top accent gradient wash
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceRaised)
                    .border(1.dp, c.border, RoundedCornerShape(16.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(c.accent.copy(alpha = if (c.isDark) 0.18f else 0.11f), Color.Transparent),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PiksUserAvatarCircle(
                            displayName = user.displayName.ifBlank { user.username },
                            avatarUrl = avatarUrl,
                            imageLoader = imageLoader,
                            size = 50.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = user.displayName.ifBlank { user.username },
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = emailOrHandle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Segmented Storage Usage Bar (Photos vs Videos portions)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceSubtle.copy(alpha = 0.85f))
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                                Text("Storage", style = MaterialTheme.typography.labelLarge, color = c.ink)
                            }
                            Text(
                                text = if (user.quotaBytes > 0L) {
                                    "${FormatUtils.formatBytes(user.usedBytes)} / ${FormatUtils.formatBytes(user.quotaBytes)}"
                                } else {
                                    "${FormatUtils.formatBytes(user.usedBytes)} · Unlimited"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = c.ink,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        // Multi-segment Photos (blue accent) + Videos (violet) stacked progress bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(c.border),
                        ) {
                            if (photoFrac > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(photoFrac.coerceAtLeast(0.02f))
                                        .background(c.accent),
                                )
                            }
                            if (videoFrac > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .weight(videoFrac.coerceAtLeast(0.02f))
                                        .background(Color(0xFF8B5CF6)),
                                )
                            }
                            val rem = (1f - photoFrac - videoFrac).coerceAtLeast(0f)
                            if (rem > 0.005f) {
                                Spacer(modifier = Modifier.weight(rem))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
                                Text(
                                    text = "Photos ${FormatUtils.formatBytes(photoBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF8B5CF6)))
                                Text(
                                    text = "Videos ${FormatUtils.formatBytes(videoBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                )
                            }
                        }
                    }
                }
            }

            // Action Rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceRaised)
                    .border(1.dp, c.border, RoundedCornerShape(14.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenUpload)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                    Text("Upload Photos & Videos", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (pendingUploadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("$pendingUploadCount active", style = MaterialTheme.typography.labelSmall, color = c.accentInk, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
                    Text("Settings", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                }
                if (user.isAdmin) {
                    HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAdmin)
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
                        Text("Administration", style = MaterialTheme.typography.bodyMedium, color = c.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                }
                HorizontalDivider(color = c.border, modifier = Modifier.padding(horizontal = 14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRequestSignOut)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = c.danger, modifier = Modifier.size(20.dp))
                    Text("Sign out", style = MaterialTheme.typography.bodyMedium, color = c.danger, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
            }

            Text(
                text = "App v${BuildConfig.VERSION_NAME} · Server v$serverVer",
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun PiksUserAvatarCircle(
    displayName: String,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val c = PiksThemeColors.current
    val initials = remember(displayName) {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.isEmpty() -> "P"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(c.accent)
            .border(1.5.dp, c.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                imageLoader = imageLoader,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PiksTopBar(
    user: UserProfile,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    section: NavSection,
    hazeState: HazeState?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    recentSearches: List<String>,
    topTags: List<String>,
    onSelectRecentSearch: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onQuickSearchFilter: (String) -> Unit,
    pendingUploadCount: Int,
    activeDownloadCount: Int,
    overallDownloadProgressPct: Int,
    activeEmptyTrash: EmptyTrashJobStatus?,
    activeBulkTransfer: BulkTransferProgress?,
    offlineBannerState: String,
    onRetryConnection: () -> Unit,
    onOpenDrawer: () -> Unit,
    showMenuButton: Boolean,
    tabletChrome: Boolean,
    onLogoClick: () -> Unit,
    onBackToLibrary: () -> Unit = {},
    onBackToSettings: () -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenDownloads: () -> Unit,
    searchFocused: Boolean,
    onSearchFocusedChange: (Boolean) -> Unit,
) {
    val c = PiksThemeColors.current
    val focusManager = LocalFocusManager.current
    var showActivityPopup by remember { mutableStateOf(false) }
    val runningTrashJob = activeEmptyTrash?.takeIf { it.isRunning }
    val isTrashEmptying = runningTrashJob != null
    val hasPopupActivity = pendingUploadCount > 0 || activeDownloadCount > 0 || isTrashEmptying || activeBulkTransfer != null
    val hasActiveTask = hasPopupActivity
    if (!hasPopupActivity && showActivityPopup) {
        showActivityPopup = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .piksLiquidGlassHeader(hazeState, c.isDark)
            .piksTopBarPadding(),
    ) {
        val activityAnchor: @Composable () -> Unit = {
            // App icon beside search bar: loops splash-style animation during background activity
            Box {
                if (hasActiveTask) {
                    UploadingPiksLogo(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable {
                                if (hasPopupActivity) {
                                    showActivityPopup = !showActivityPopup
                                } else {
                                    onLogoClick()
                                }
                            },
                    )
                } else {
                    PiksLogo(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(onClick = onLogoClick),
                    )
                }

                DropdownMenu(
                    expanded = showActivityPopup && hasPopupActivity,
                    onDismissRequest = { showActivityPopup = false },
                    containerColor = c.surfaceRaised,
                ) {
                    Column(
                        modifier = Modifier
                            .width(276.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (pendingUploadCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showActivityPopup = false
                                        onOpenUpload()
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(c.accentSoft),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Upload,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = "$pendingUploadCount ${if (pendingUploadCount == 1) "upload" else "uploads"} in progress",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.ink,
                                    )
                                }
                                Text(
                                    text = "View",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.accent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (activeDownloadCount > 0 || isTrashEmptying || activeBulkTransfer != null) {
                                HorizontalDivider(color = c.border)
                            }
                        }

                        if (activeDownloadCount > 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showActivityPopup = false
                                        onOpenDownloads()
                                    }
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.successSoft),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Download,
                                                contentDescription = null,
                                                tint = c.success,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Text(
                                            text = "$activeDownloadCount ${if (activeDownloadCount == 1) "download" else "downloads"} ($overallDownloadProgressPct%)",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = c.ink,
                                        )
                                    }
                                    Text(
                                        text = "View",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (overallDownloadProgressPct / 100f).coerceIn(0.04f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = c.success,
                                    trackColor = c.border,
                                )
                            }
                            if (isTrashEmptying || activeBulkTransfer != null) {
                                HorizontalDivider(color = c.border)
                            }
                        }

                        if (runningTrashJob != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.dangerSoft),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = c.danger,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Emptying Trash",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = c.ink,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = runningTrashJob.currentItemName ?: "Deleting from storage…",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${runningTrashJob.progressPct}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.danger,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (runningTrashJob.progressPct / 100f).coerceIn(0.04f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = c.danger,
                                    trackColor = c.border,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${runningTrashJob.doneCount} / ${runningTrashJob.total} ${if (runningTrashJob.total == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.subtle,
                                    )
                                    if (runningTrashJob.totalBytes > 0L) {
                                        Text(
                                            text = "${FormatUtils.formatBytes(runningTrashJob.freedBytes)} / ${FormatUtils.formatBytes(runningTrashJob.totalBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.subtle,
                                        )
                                    }
                                }
                            }
                        }

                        activeBulkTransfer?.let { bt ->
                            if (isTrashEmptying) HorizontalDivider(color = c.border)
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(c.accentSoft),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (bt.isShare) Icons.Outlined.Share else Icons.Outlined.Download,
                                                contentDescription = null,
                                                tint = c.accent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bt.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = c.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!bt.currentFileName.isNullOrBlank()) {
                                                Text(
                                                    text = bt.currentFileName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = c.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${bt.progressPct}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (bt.progressPct / 100f).coerceIn(0.04f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = c.accent,
                                    trackColor = c.border,
                                )
                                Text(
                                    text = "${bt.processed} / ${bt.total} ${if (bt.total == 1) "item" else "items"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                )
                            }
                        }
                    }
                }
            }

        }
        val downloadsPill: @Composable () -> Unit = {
            // Live Downloads shortcut pill whenever downloads are in progress
            if (activeDownloadCount > 0) {
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.successSoft)
                        .border(1.dp, c.success.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenDownloads)
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Downloads",
                            tint = c.success,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = activeDownloadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.success,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

        }

        val sectionTitle = when (section) {
            NavSection.PHOTOS -> "Photos"
            NavSection.ALBUMS -> "Albums"
            NavSection.LIBRARY -> "Library"
            NavSection.RECENT -> "Recently Uploaded"
            NavSection.FAVORITES -> "Favorites"
            NavSection.PLACES -> "Places"
            NavSection.SEARCH -> "Search"
            NavSection.TRASH -> "Trash"
            NavSection.SETTINGS -> "Settings"
            NavSection.BACKUP -> "Auto Backup"
            NavSection.ADMIN -> "Administration"
        }

        val profilePhotoButton: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clickable(onClick = onOpenProfile),
                contentAlignment = Alignment.Center,
            ) {
                PiksUserAvatarCircle(
                    displayName = user.displayName.ifBlank { user.username },
                    avatarUrl = avatarUrl,
                    imageLoader = imageLoader,
                    size = 34.dp,
                )
                if (pendingUploadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(c.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(c.accent),
                    )
                }
            }
        }

        val isLibrarySubPage = section == NavSection.RECENT ||
            section == NavSection.FAVORITES ||
            section == NavSection.TRASH ||
            section == NavSection.PLACES
        val isSettingsSubPage = section == NavSection.BACKUP || section == NavSection.ADMIN

        if (tabletChrome) {
            // Tablets: centered title + back button on sub-pages + live activity + Profile Photo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PiksHeaderHeight)
                    .padding(horizontal = 16.dp),
            ) {
                if (isLibrarySubPage) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBackToLibrary)
                            .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Back to Library", tint = c.accent, modifier = Modifier.size(22.dp))
                        Text("Library", style = MaterialTheme.typography.bodyMedium, color = c.accent, fontWeight = FontWeight.Medium)
                    }
                } else if (isSettingsSubPage) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBackToSettings)
                            .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Back to Settings", tint = c.accent, modifier = Modifier.size(22.dp))
                        Text("Settings", style = MaterialTheme.typography.bodyMedium, color = c.accent, fontWeight = FontWeight.Medium)
                    }
                }
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center),
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasActiveTask) activityAnchor()
                    downloadsPill()
                    profilePhotoButton()
                }
            }
        } else {
        // Centered iOS-style phone top bar with < Library / < Settings back buttons on sub-pages
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PiksHeaderHeight)
                .padding(horizontal = 10.dp),
        ) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                when {
                    isLibrarySubPage -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onBackToLibrary)
                                .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "Back to Library",
                                tint = c.accent,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.accent,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    isSettingsSubPage -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onBackToSettings)
                                .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "Back to Settings",
                                tint = c.accent,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.accent,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    else -> activityAnchor()
                }
            }

            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 88.dp),
            )

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                downloadsPill()
                profilePhotoButton()
            }
        }
        }

        // Interactive search suggestions panel when focused & empty
        if (searchFocused && searchQuery.isBlank()) {
            HorizontalDivider(color = c.border, thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceRaised)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "QUICK FILTERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { focusManager.clearFocus() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val quickChips = listOf(
                        Triple("photo", "Photos", Icons.Outlined.Image),
                        Triple("video", "Videos", Icons.Outlined.Videocam),
                        Triple("favorites", "Favorites", Icons.Outlined.FavoriteBorder),
                        Triple("encrypted", "Encrypted", Icons.Outlined.Shield),
                    )
                    quickChips.forEach { (id, label, icon) ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    focusManager.clearFocus()
                                    onQuickSearchFilter(id)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                            Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink)
                        }
                    }
                }

                if (recentSearches.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "RECENT SEARCHES",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.subtle,
                            letterSpacing = 0.8.sp,
                        )
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.subtle,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onClearRecentSearches)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        recentSearches.forEach { term ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(c.surfaceSubtle)
                                    .border(1.dp, c.border, RoundedCornerShape(16.dp))
                                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.clickable {
                                        focusManager.clearFocus()
                                        onSelectRecentSearch(term)
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Outlined.History, contentDescription = null, tint = c.subtle, modifier = Modifier.size(13.dp))
                                    Text(term, style = MaterialTheme.typography.labelMedium, color = c.ink)
                                }
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove $term",
                                    tint = c.subtle,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveRecentSearch(term) },
                                )
                            }
                        }
                    }
                }

                if (topTags.isNotEmpty()) {
                    Text(
                        text = "TOP TAGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                        letterSpacing = 0.8.sp,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        topTags.take(8).forEach { tag ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                    .clickable {
                                        focusManager.clearFocus()
                                        onSelectRecentSearch(tag)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Outlined.LocalOffer, contentDescription = null, tint = c.accent, modifier = Modifier.size(12.dp))
                                Text("#$tag", style = MaterialTheme.typography.labelMedium, color = c.accentInk)
                            }
                        }
                    }
                }
            }
        }

        // Slim calm offline / server-unreachable banner
        if (offlineBannerState != "online") {
            HorizontalDivider(color = c.warning.copy(alpha = 0.28f), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.warningSoft)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WifiOff,
                        contentDescription = null,
                        tint = c.warning,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (offlineBannerState == "offline") {
                            "Offline — viewing cached items"
                        } else {
                            "Unable to reach Piks server"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.surface.copy(alpha = 0.85f))
                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                        .clickable(onClick = onRetryConnection)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = c.ink, modifier = Modifier.size(12.dp))
                    Text("Retry", style = MaterialTheme.typography.labelSmall, color = c.ink, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        HorizontalDivider(
            color = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.08f),
            thickness = 0.75.dp,
        )
    }
}

/**
 * Sanka-style floating Liquid Glass bottom bar:
 * - Auto-collapses on scroll down into a compact frosted pill with active tab + up chevron;
 *   scroll up or tap to expand back.
 * - Keeps the detached circular Liquid Glass AI Search orb on the right (subtle active ring,
 *   no heavy opaque fill).
 * - High-contrast light & dark icons with explicit zIndex so the active frosted indicator never
 *   occludes icons in light theme.
 */
@Composable
private fun PiksLiquidGlassBottomBar(
    section: NavSection,
    minimized: Boolean,
    hazeState: HazeState?,
    onSelect: (NavSection) -> Unit,
    onExpand: () -> Unit,
) {
    val c = PiksThemeColors.current
    val tabs = listOf(
        NavSection.PHOTOS to "Photos",
        NavSection.ALBUMS to "Albums",
        NavSection.LIBRARY to "Library",
    )
    val searchActive = section == NavSection.SEARCH
    val activeTabIndex = tabs.indexOfFirst { (id, _) ->
        section == id || (id == NavSection.LIBRARY && isLibraryTabActive(section))
    }
    val activeTabEntry = if (activeTabIndex >= 0) tabs[activeTabIndex] else (NavSection.SEARCH to "Search")
    val searchScale by animateFloatAsState(
        targetValue = if (searchActive) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ai_search_scale",
    )

    // Real-time background-sensitive contrast: samples luminance of photos/content directly behind the bar
    var barWindowRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val darkBackdrop = rememberAdaptiveBackdropIsDark(
        sampleRectInWindow = barWindowRect,
        fallbackDark = c.isDark,
        enabled = true,
    )
    val activeTint by animateColorAsState(
        targetValue = piksGlassAccentColor(darkBackdrop),
        animationSpec = tween(220),
        label = "adaptiveActiveTint",
    )
    val inactiveTint by animateColorAsState(
        targetValue = piksGlassMutedColor(darkBackdrop),
        animationSpec = tween(220),
        label = "adaptiveInactiveTint",
    )
    val glassInk by animateColorAsState(
        targetValue = piksGlassContentColor(darkBackdrop),
        animationSpec = tween(220),
        label = "adaptiveGlassInk",
    )
    val adaptiveTextShadow = Shadow(
        color = if (darkBackdrop) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.78f),
        offset = androidx.compose.ui.geometry.Offset(0f, 1f),
        blurRadius = 5f,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .onGloballyPositioned { coords ->
                val b = coords.boundsInWindow()
                // Sample a slim horizontal strip right above the bar's vertical center to read underlying photos cleanly
                val rect = android.graphics.Rect(
                    b.left.toInt(),
                    (b.top + b.height * 0.15f).toInt(),
                    b.right.toInt(),
                    (b.bottom - b.height * 0.15f).toInt(),
                )
                if (rect.width() > 8 && rect.height() > 8 && rect != barWindowRect) {
                    barWindowRect = rect
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Auto-collapsing Liquid Glass navigation capsule (matches Sanka's FloatingNavBar animation)
        AnimatedContent(
            targetState = minimized,
            transitionSpec = {
                (fadeIn(tween(200, delayMillis = 60)) + scaleIn(initialScale = 0.90f, animationSpec = tween(250, delayMillis = 30))) togetherWith
                    fadeOut(tween(110)) using SizeTransform(clip = false) { _, _ ->
                    spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                }
            },
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f),
            label = "piksGlassNavMinimize",
        ) { isMinimized ->
            if (isMinimized) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Surface(
                        onClick = onExpand,
                        shape = CircleShape,
                        color = Color.Transparent,
                        contentColor = glassInk,
                        modifier = Modifier.piksLiquidGlassBar(hazeState, CircleShape, c.isDark),
                    ) {
                        Row(
                            modifier = Modifier
                                .height(50.dp)
                                .padding(start = 7.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Exact Sanka collapsed pill style: crisp white icon inside solid accent circle
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (activeTabEntry.first) {
                                        NavSection.PHOTOS -> Icons.Outlined.PhotoLibrary
                                        NavSection.ALBUMS -> Icons.Outlined.Collections
                                        NavSection.LIBRARY -> Icons.Outlined.FolderCopy
                                        else -> Icons.Outlined.Search
                                    },
                                    contentDescription = activeTabEntry.second,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                text = activeTabEntry.second,
                                style = MaterialTheme.typography.labelLarge.copy(shadow = adaptiveTextShadow),
                                color = glassInk,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Show tabs",
                                tint = inactiveTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                // Clean translucent neutral pill with NO hardware shadow elevation so it never overlaps icons in light mode
                val activePillFill = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f)
                val activePillRim = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFF0F172A).copy(alpha = 0.08f)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .piksLiquidGlassBar(hazeState, CircleShape, c.isDark),
                    shape = CircleShape,
                    color = Color.Transparent,
                    contentColor = glassInk,
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                    ) {
                        val itemWidth = maxWidth / tabs.size.coerceAtLeast(1)
                        if (activeTabIndex >= 0) {
                            val indicatorX by animateDpAsState(
                                targetValue = itemWidth * activeTabIndex,
                                animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
                                label = "piksGlassNavIndicator",
                            )
                            val indicatorShape = RoundedCornerShape(26.dp)
                            Box(
                                modifier = Modifier
                                    .zIndex(0f)
                                    .offset(x = indicatorX)
                                    .width(itemWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = 2.dp, vertical = 6.dp)
                                    .clip(indicatorShape)
                                    .background(activePillFill)
                                    .border(0.75.dp, activePillRim, indicatorShape),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabs.forEachIndexed { idx, (id, label) ->
                                val active = idx == activeTabIndex
                                val tint by animateColorAsState(
                                    targetValue = if (active) activeTint else inactiveTint,
                                    animationSpec = tween(180),
                                    label = "glass_tab_tint_$label",
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = if (active) 1.08f else 1f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                    label = "glass_icon_scale_$label",
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onSelect(id) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }) {
                                        when (id) {
                                            NavSection.PHOTOS -> PiksIconPhotos(active = active, inactiveTint = inactiveTint)
                                            NavSection.ALBUMS -> PiksIconAlbums(active = active, inactiveTint = inactiveTint)
                                            else -> Icon(
                                                imageVector = Icons.Outlined.FolderCopy,
                                                contentDescription = "Library",
                                                tint = tint,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 13.sp,
                                            shadow = adaptiveTextShadow,
                                        ),
                                        color = tint,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Detached circular Liquid Glass AI Search orb (subtle frosted active tint, no heavy solid fill)
        val orbSize by animateDpAsState(
            targetValue = if (minimized) 50.dp else 62.dp,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
            label = "glassSearchOrbSize",
        )
        Surface(
            modifier = Modifier
                .size(orbSize)
                .graphicsLayer {
                    scaleX = searchScale
                    scaleY = searchScale
                }
                .piksLiquidGlassBar(hazeState, CircleShape, c.isDark),
            shape = CircleShape,
            color = Color.Transparent,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (searchActive) {
                            activeTint.copy(alpha = if (c.isDark) 0.16f else 0.11f)
                        } else {
                            Color.Transparent
                        },
                    )
                    .then(
                        if (searchActive) {
                            Modifier.border(1.25.dp, activeTint.copy(alpha = 0.55f), CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(NavSection.SEARCH) },
                contentAlignment = Alignment.Center,
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "AI Search",
                        tint = if (searchActive) activeTint else glassInk,
                        modifier = Modifier.size(if (minimized) 21.dp else 24.dp),
                    )
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = activeTint,
                        modifier = Modifier
                            .size(if (minimized) 10.dp else 11.dp)
                            .graphicsLayer {
                                translationX = 4.dp.toPx()
                                translationY = (-3).dp.toPx()
                            },
                    )
                }
            }
        }
    }
}

/**
 * Conventional docked Android Material 3 NavigationBar (default when Liquid Glass is off).
 * Non-floating, full-width Material 3 bar with standard pill indicator and Search on the right-most tab.
 */
@Composable
private fun PiksMaterial3BottomBar(
    section: NavSection,
    onSelect: (NavSection) -> Unit,
) {
    val c = PiksThemeColors.current
    val items = listOf(
        NavSection.PHOTOS to "Photos",
        NavSection.ALBUMS to "Albums",
        NavSection.LIBRARY to "Library",
        NavSection.SEARCH to "Search",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = c.border, thickness = 1.dp)
        NavigationBar(
            containerColor = c.surface,
            tonalElevation = 0.dp,
            windowInsets = NavigationBarDefaults.windowInsets,
        ) {
            items.forEach { (id, label) ->
                val selected = section == id || (id == NavSection.LIBRARY && isLibraryTabActive(section))
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(id) },
                    icon = {
                        when (id) {
                            NavSection.PHOTOS -> PiksIconPhotos(active = selected, inactiveTint = c.muted)
                            NavSection.ALBUMS -> PiksIconAlbums(active = selected, inactiveTint = c.muted)
                            NavSection.LIBRARY -> Icon(
                                imageVector = Icons.Outlined.FolderCopy,
                                contentDescription = "Library",
                                tint = if (selected) c.accent else c.muted,
                                modifier = Modifier.size(21.dp),
                            )
                            else -> Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "AI Search",
                                    tint = if (selected) c.accent else c.muted,
                                    modifier = Modifier.size(21.dp),
                                )
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (selected) c.accent else c.accent.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .size(10.dp)
                                        .graphicsLayer {
                                            translationX = 4.dp.toPx()
                                            translationY = (-3).dp.toPx()
                                        },
                                )
                            }
                        }
                    },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = c.accent,
                        selectedTextColor = c.accent,
                        indicatorColor = c.accentSoft,
                        unselectedIconColor = c.muted,
                        unselectedTextColor = c.muted,
                    ),
                )
            }
        }
    }
}

/**
 * Material navigation rail for medium-width tablets: the main destinations plus Search & Settings.
 */
@Composable
private fun PiksNavigationRail(
    section: NavSection,
    onOpenMenu: () -> Unit,
    onSelect: (NavSection) -> Unit,
) {
    val c = PiksThemeColors.current
    NavigationRail(
        containerColor = c.surface,
        contentColor = c.ink,
        header = {
            IconButton(onClick = onOpenMenu) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "Open menu",
                    tint = c.muted,
                )
            }
        },
    ) {
        Spacer(Modifier.height(8.dp))
        listOf(
            NavSection.PHOTOS to "Photos",
            NavSection.ALBUMS to "Albums",
            NavSection.LIBRARY to "Library",
            NavSection.SEARCH to "Search",
        ).forEach { (id, label) ->
            val active = section == id || (id == NavSection.LIBRARY && isLibraryTabActive(section))
            PiksRailItem(id = id, label = label, active = active, onSelect = onSelect)
        }
        Spacer(Modifier.weight(1f))
        PiksRailItem(
            id = NavSection.SETTINGS,
            label = "Settings",
            active = section == NavSection.SETTINGS || section == NavSection.BACKUP,
            onSelect = onSelect,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PiksRailItem(
    id: NavSection,
    label: String,
    active: Boolean,
    onSelect: (NavSection) -> Unit,
) {
    val c = PiksThemeColors.current
    val activeColor = when (id) {
        NavSection.FAVORITES -> Color(0xFFF43F5E)
        NavSection.TRASH -> c.danger
        else -> c.accent
    }
    NavigationRailItem(
        selected = active,
        onClick = { onSelect(id) },
        icon = {
            when (id) {
                NavSection.PHOTOS -> PiksIconPhotos(active = active, inactiveTint = c.subtle)
                NavSection.FAVORITES -> PiksIconFavorites(active = active, inactiveTint = c.subtle)
                NavSection.ALBUMS -> PiksIconAlbums(active = active, inactiveTint = c.subtle)
                NavSection.LIBRARY -> Icon(Icons.Outlined.FolderCopy, contentDescription = "Library", tint = if (active) activeColor else c.subtle, modifier = Modifier.size(21.dp))
                NavSection.PLACES -> PiksIconPlaces(active = active, inactiveTint = c.subtle)
                NavSection.SEARCH -> Box(contentAlignment = Alignment.TopEnd) {
                    Icon(Icons.Outlined.Search, contentDescription = "AI Search", tint = if (active) activeColor else c.subtle, modifier = Modifier.size(22.dp))
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(10.dp))
                }
                NavSection.TRASH -> PiksIconTrash(active = active, inactiveTint = c.subtle)
                else -> PiksIconSettings(active = active, inactiveTint = c.subtle)
            }
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            )
        },
        colors = NavigationRailItemDefaults.colors(
            selectedIconColor = activeColor,
            selectedTextColor = activeColor,
            indicatorColor = activeColor.copy(alpha = 0.14f),
            unselectedIconColor = c.subtle,
            unselectedTextColor = c.subtle,
        ),
    )
}

@Composable
private fun PiksDrawerContent(
    user: UserProfile,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    section: NavSection,
    albumCount: Int,
    trashCount: Int,
    vaultStatus: VaultStatus,
    vaultAutoLockDeadlineMs: Long?,
    hasActiveBackgroundTask: Boolean,
    onSelect: (NavSection) -> Unit,
    onVaultAction: () -> Unit,
    onToggleTheme: () -> Unit,
    onLogout: () -> Unit,
) {
    val c = PiksThemeColors.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(vaultStatus, vaultAutoLockDeadlineMs) {
        if (vaultStatus != VaultStatus.UNLOCKED || vaultAutoLockDeadlineMs == null) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(10_000L)
        }
    }
    val remainingLockMs = remember(vaultStatus, vaultAutoLockDeadlineMs, nowMs) {
        if (vaultStatus == VaultStatus.UNLOCKED && vaultAutoLockDeadlineMs != null) {
            (vaultAutoLockDeadlineMs - nowMs).coerceAtLeast(0L)
        } else {
            null
        }
    }
    val vaultCountdownLabel = remember(remainingLockMs) {
        val rem = remainingLockMs ?: return@remember null
        if (rem <= 0L) return@remember null
        if (rem < 60_000L) return@remember "<1m"
        val mins = ((rem + 59_999L) / 60_000L).toInt()
        if (mins >= 60) {
            val hrs = mins / 60
            val r = mins % 60
            if (r > 0) "${hrs}h${r}m" else "${hrs}h"
        } else {
            "${mins}m"
        }
    }
    val vaultNearExpiry = remainingLockMs != null && remainingLockMs < 120_000L

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Brand header, the same height as the top bar so their dividers line up on tablets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PiksHeaderHeight)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hasActiveBackgroundTask) {
                UploadingPiksLogo(modifier = Modifier.size(34.dp))
            } else {
                PiksLogo(modifier = Modifier.size(34.dp))
            }
            Column {
                Text(
                    text = "Piks",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                )
                Text(
                    text = "PRIVATE VAULT · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                    letterSpacing = 1.0.sp,
                )
            }
        }
        HorizontalDivider(color = c.border)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "LIBRARY",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                DrawerNavItem(
                    label = "Photos",
                    active = section == NavSection.PHOTOS,
                    iconContent = { PiksIconPhotos(active = section == NavSection.PHOTOS) },
                    onClick = { onSelect(NavSection.PHOTOS) },
                )
                DrawerNavItem(
                    label = "Albums",
                    active = section == NavSection.ALBUMS || section == NavSection.FAVORITES,
                    badge = albumCount.takeIf { it > 0 }?.toString(),
                    iconContent = { PiksIconAlbums(active = section == NavSection.ALBUMS || section == NavSection.FAVORITES) },
                    onClick = { onSelect(NavSection.ALBUMS) },
                )
                DrawerNavItem(
                    label = "Places",
                    active = section == NavSection.PLACES,
                    iconContent = { PiksIconPlaces(active = section == NavSection.PLACES) },
                    onClick = { onSelect(NavSection.PLACES) },
                )
                DrawerNavItem(
                    label = "Trash",
                    active = section == NavSection.TRASH,
                    badge = trashCount.takeIf { it > 0 }?.toString(),
                    iconContent = { PiksIconTrash(active = section == NavSection.TRASH) },
                    onClick = { onSelect(NavSection.TRASH) },
                )
            }

            if (user.isAdmin) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "WORKSPACE",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    DrawerNavItem(
                        label = "Administration",
                        active = section == NavSection.ADMIN,
                        iconContent = { PiksIconAdmin(active = section == NavSection.ADMIN) },
                        onClick = { onSelect(NavSection.ADMIN) },
                    )
                }
            }
        }

        HorizontalDivider(color = c.border)

        // Bottom quick controls (Unlock only if Vault needs manual passphrase) + storage + user profile with animated Sun/Moon toggle
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vaultStatus == VaultStatus.LOCKED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.warningSoft)
                        .border(1.dp, c.warning.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onVaultAction)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PiksIconVaultLocked(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Unlock Vault",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.warning,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            val quotaPct = if (user.quotaBytes > 0L) {
                ((user.usedBytes.toDouble() / user.quotaBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            } else {
                null
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.surfaceSubtle.copy(alpha = 0.65f))
                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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
                        Text("Storage", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    }
                    Text(
                        text = FormatUtils.formatBytes(user.usedBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (quotaPct != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(c.border),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(maxOf(0.04f, quotaPct / 100f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (quotaPct > 90) {
                                        SolidColor(c.danger)
                                    } else {
                                        Brush.horizontalGradient(listOf(c.accent, Color(0xFF06B6D4)))
                                    },
                                ),
                        )
                    }
                    Text(
                        text = "$quotaPct% of ${FormatUtils.formatBytes(user.quotaBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                } else {
                    Text(
                        text = "Folder: ${user.username.lowercase()}/",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                }
            }

            val settingsActive = section == NavSection.SETTINGS || section == NavSection.BACKUP
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(NavSection.SETTINGS) }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatarUrl != null) {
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
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.subtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val themeRot by animateFloatAsState(
                    targetValue = if (c.isDark) 0f else 180f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "drawerFooterThemeSpin",
                )
                val themeTint by animateColorAsState(
                    targetValue = if (c.isDark) c.accentInk else c.warning,
                    animationSpec = tween(240),
                    label = "drawerFooterThemeTint",
                )
                val themeBg by animateColorAsState(
                    targetValue = c.surfaceSubtle.copy(alpha = 0.85f),
                    animationSpec = tween(240),
                    label = "drawerFooterThemeBg",
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(themeBg)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleTheme),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = c.isDark,
                        transitionSpec = {
                            (fadeIn(tween(200)) + scaleIn(
                                initialScale = 0.55f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 0.55f))
                        },
                        label = "drawerFooterThemeIcon",
                    ) { dark ->
                        Icon(
                            imageVector = if (dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme",
                            tint = themeTint,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer { rotationZ = themeRot },
                        )
                    }
                }
                IconButton(
                    onClick = onLogout,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = "Sign out",
                        tint = c.subtle,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerNavItem(
    label: String,
    active: Boolean,
    badge: String? = null,
    iconContent: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) c.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            iconContent()
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) c.accentInk else c.muted,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) c.accent.copy(alpha = 0.16f) else c.surfaceSubtle)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) c.accentInk else c.subtle,
                )
            }
        }
    }
}

/**
 * Floating toast banner with optional inline Undo button + live 5s countdown and progress bar.
 */
@Composable
fun PiksToastBanner(
    toast: ToastBannerState?,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Slides down from the top (tablet placement) instead of up from the bottom. */
    fromTop: Boolean = false,
) {
    val c = PiksThemeColors.current
    val progressAnim = remember(toast?.id) {
        val initFrac = if (toast != null && toast.durationMs > 0L) {
            ((toast.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L).toFloat() / toast.durationMs.toFloat())
                .coerceIn(0f, 1f)
        } else {
            1f
        }
        Animatable(initFrac)
    }
    var secondsLeft by remember(toast?.id) {
        val rem = if (toast != null) (toast.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L) else 0L
        mutableIntStateOf(((rem + 999L) / 1000L).toInt().coerceAtLeast(1))
    }

    LaunchedEffect(toast?.id) {
        val current = toast ?: return@LaunchedEffect
        if (current.undoLabel == null || current.onUndo == null) return@LaunchedEffect
        val remaining = (current.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
        if (remaining > 0L) {
            // Smooth 60-120fps linear countdown animation on GPU
            launch {
                progressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = remaining.toInt(),
                        easing = LinearEasing,
                    ),
                )
            }
            // Independently tick the integer second label without jittering the bar
            while (true) {
                val rem = (current.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val nextSec = ((rem + 999L) / 1000L).toInt().coerceAtLeast(1)
                if (secondsLeft != nextSec) secondsLeft = nextSec
                if (rem <= 0L) break
                delay(200L)
            }
        } else {
            progressAnim.snapTo(0f)
        }
    }

    AnimatedVisibility(
        visible = toast != null,
        enter = slideInVertically(initialOffsetY = { if (fromTop) -it / 2 else it / 2 }) + fadeIn(tween(150)),
        exit = slideOutVertically(targetOffsetY = { if (fromTop) -it / 2 else it / 2 }) + fadeOut(tween(130)),
        modifier = modifier,
    ) {
        val current = toast ?: return@AnimatedVisibility
        val hasUndo = current.undoLabel != null && current.onUndo != null

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(12.dp),
            color = c.surfaceRaised,
            border = androidx.compose.foundation.BorderStroke(1.dp, c.borderStrong),
            shadowElevation = 10.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasUndo) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accentSoft)
                                .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .clickable {
                                    onDismiss(current.id)
                                    current.onUndo?.invoke()
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${current.undoLabel} (${secondsLeft}s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = c.accentInk,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDismiss(current.id) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss",
                            tint = c.subtle,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (hasUndo) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(c.surfaceSubtle),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    scaleX = progressAnim.value
                                }
                                .background(c.accent),
                        )
                    }
                }
            }
        }
    }
}
