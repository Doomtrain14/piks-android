package com.piks.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.draw.shadow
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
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
    FAVORITES,
    ALBUMS,
    PLACES,
    SEARCH,
    TRASH,
    SETTINGS,
    BACKUP,
    ADMIN,
}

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
    // A resize into the permanent-drawer layout must not leave the modal drawer's scrim behind
    LaunchedEffect(shellLayout) {
        if (shellLayout == PiksShellLayout.PERMANENT_DRAWER) drawerState.snapTo(DrawerValue.Closed)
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
                onLogout()
            },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // Disable edge-swipe opening while panning the interactive Places map (still allow closing when open)
        gesturesEnabled = shellLayout != PiksShellLayout.PERMANENT_DRAWER &&
            !mainOverlayActive &&
            (section != NavSection.PLACES || drawerState.isOpen),
        drawerContent = {
            if (shellLayout != PiksShellLayout.PERMANENT_DRAWER) {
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
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        var topBarHeightPx by remember { mutableIntStateOf(0) }
        var bottomBarHeightPx by remember { mutableIntStateOf(0) }
        val topBarHeightDp = if (topBarHeightPx > 0) with(density) { topBarHeightPx.toDp() } else PiksHeaderHeight
        val bottomBarHeightDp = if (bottomBarHeightPx > 0) with(density) { bottomBarHeightPx.toDp() } else 80.dp + navInset
        val showingPhoneBottomBar = shellLayout == PiksShellLayout.BOTTOM_BAR && showBottomBar

        val dockedTopPad by animateDpAsState(
            targetValue = if (liquidGlassEnabled) 0.dp else topBarHeightDp,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "dockedTopPad",
        )
        val dockedBottomPad by animateDpAsState(
            targetValue = when {
                liquidGlassEnabled -> 0.dp
                showingPhoneBottomBar -> bottomBarHeightDp
                else -> navInset
            },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "dockedBottomPad",
        )
        val topClearance by animateDpAsState(
            targetValue = if (liquidGlassEnabled) topBarHeightDp else 0.dp,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "glassTopClearance",
        )
        val bottomClearance by animateDpAsState(
            targetValue = when {
                !liquidGlassEnabled -> 0.dp
                showingPhoneBottomBar -> bottomBarHeightDp
                else -> navInset
            },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "glassBottomClearance",
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(c.canvas)
                .onSizeChanged { mainWidth = with(density) { it.width.toDp() } },
        ) {
        CompositionLocalProvider(
            LocalPiksContentWidth provides mainWidth,
            LocalLiquidGlassEnabled provides liquidGlassEnabled,
            LocalShellHaze provides if (liquidGlassEnabled) shellHaze else null,
            LocalTopBarClearance provides topClearance.coerceAtLeast(0.dp),
            LocalBottomBarClearance provides bottomClearance.coerceAtLeast(0.dp),
        ) {
            // Content surface: edge-to-edge under translucent glass chrome when Liquid Glass is active,
            // or docked cleanly between solid Material 3 bars when Material 3 is active.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = dockedTopPad.coerceAtLeast(0.dp),
                        bottom = dockedBottomPad.coerceAtLeast(0.dp),
                    )
                    .then(if (liquidGlassEnabled) Modifier.haze(shellHaze) else Modifier),
            ) {
                content()
            }

            // Top bar (translucent frosted Liquid Glass when enabled; crisp solid Material 3 by default)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height },
            ) {
                PiksTopBar(
                    section = section,
                    liquidGlassEnabled = liquidGlassEnabled,
                    hazeState = if (liquidGlassEnabled) shellHaze else null,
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
                    showMenuButton = shellLayout == PiksShellLayout.BOTTOM_BAR,
                    tabletChrome = shellLayout != PiksShellLayout.BOTTOM_BAR,
                    onLogoClick = {
                        shellFocusManager.clearFocus()
                        searchFocused = false
                        onNavigate(NavSection.PHOTOS)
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

            // Phone bottom bar: Liquid Glass capsule + detached Liquid Glass AI Search orb, OR Material 3 style
            if (showingPhoneBottomBar) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { if (it.height > 0) bottomBarHeightPx = it.height },
                ) {
                    PiksBottomBar(
                        section = section,
                        liquidGlassEnabled = liquidGlassEnabled,
                        hazeState = if (liquidGlassEnabled) shellHaze else null,
                        onSelect = {
                            shellFocusManager.clearFocus()
                            searchFocused = false
                            onNavigate(it)
                        },
                    )
                }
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
                        .padding(bottom = if (showingPhoneBottomBar) bottomBarHeightDp + 4.dp else navInset + 8.dp),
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PiksTopBar(
    section: NavSection,
    liquidGlassEnabled: Boolean,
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
            .then(
                if (liquidGlassEnabled) {
                    Modifier.piksLiquidGlassHeader(hazeState, c.isDark)
                } else {
                    Modifier.background(c.surface)
                },
            )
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
            NavSection.FAVORITES -> "Favorites"
            NavSection.ALBUMS -> "Albums"
            NavSection.PLACES -> "Places"
            NavSection.SEARCH -> "Search"
            NavSection.TRASH -> "Trash"
            NavSection.SETTINGS -> "Settings"
            NavSection.BACKUP -> "Auto Backup"
            NavSection.ADMIN -> "Administration"
        }

        if (tabletChrome) {
            // Tablets: clean minimal header with section title + live activity indicators
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PiksHeaderHeight)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasActiveTask) activityAnchor()
                    downloadsPill()
                }
            }
        } else {
        // Clean phone top bar: Search moved to its own dedicated Search page & bottom AI button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PiksHeaderHeight)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showMenuButton) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Menu,
                        contentDescription = "Open menu",
                        tint = c.muted,
                    )
                }
            }
            activityAnchor()
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            downloadsPill()

            // Upload button with live background count badge
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent)
                    .clickable(onClick = onOpenUpload)
                    .padding(horizontal = if (pendingUploadCount > 0) 10.dp else 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Upload,
                        contentDescription = "Upload",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    if (pendingUploadCount > 0) {
                        Text(
                            text = pendingUploadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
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
            color = if (liquidGlassEnabled) {
                if (c.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.08f)
            } else {
                c.border
            },
            thickness = if (liquidGlassEnabled) 0.75.dp else 1.dp,
        )
    }
}

@Composable
private fun PiksBottomBar(
    section: NavSection,
    liquidGlassEnabled: Boolean,
    hazeState: HazeState?,
    onSelect: (NavSection) -> Unit,
) {
    val c = PiksThemeColors.current
    val tabs = listOf(
        NavSection.PHOTOS to "Photos",
        NavSection.ALBUMS to "Albums",
        NavSection.PLACES to "Places",
        NavSection.SETTINGS to "Settings",
    )
    val searchActive = section == NavSection.SEARCH
    val activeTabIndex = tabs.indexOfFirst { (id, _) ->
        section == id || (id == NavSection.SETTINGS && section == NavSection.BACKUP)
    }
    val searchScale by animateFloatAsState(
        targetValue = if (searchActive) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ai_search_scale",
    )

    val activeTint = if (liquidGlassEnabled) piksGlassAccentColor(c.isDark) else c.accent
    val inactiveTint = if (liquidGlassEnabled) piksGlassMutedColor(c.isDark) else c.subtle
    val glassInk = if (liquidGlassEnabled) piksGlassContentColor(c.isDark) else c.ink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Left navigation pill: Sanka iOS 26 Liquid Glass capsule OR pure Material 3 tonal pill
        if (liquidGlassEnabled) {
            val activePillFill = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.76f)
            val activePillRim = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color(0xFF0F172A).copy(alpha = 0.06f)
            Surface(
                modifier = Modifier
                    .weight(1f)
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
                                .offset(x = indicatorX)
                                .width(itemWidth)
                                .fillMaxHeight()
                                .padding(horizontal = 2.dp, vertical = 6.dp)
                                .then(
                                    if (!c.isDark) {
                                        Modifier.shadow(
                                            elevation = 2.5.dp,
                                            shape = indicatorShape,
                                            clip = false,
                                            ambientColor = Color(0xFF0F172A).copy(alpha = 0.14f),
                                            spotColor = Color(0xFF0F172A).copy(alpha = 0.16f),
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clip(indicatorShape)
                                .background(activePillFill)
                                .border(0.75.dp, activePillRim, indicatorShape),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxSize(),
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
                                        NavSection.PLACES -> PiksIconPlaces(active = active, inactiveTint = inactiveTint)
                                        else -> PiksIconSettings(active = active, inactiveTint = inactiveTint)
                                    }
                                }
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                                    color = tint,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Pure Android Material 3 Expressive floating tonal pill
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
                shape = CircleShape,
                color = c.surfaceRaised.copy(alpha = 0.98f),
                tonalElevation = 3.dp,
                shadowElevation = 5.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, c.borderStrong),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { (id, label) ->
                        val active = section == id || (id == NavSection.SETTINGS && section == NavSection.BACKUP)
                        val tint by animateColorAsState(
                            targetValue = if (active) c.accent else c.subtle,
                            animationSpec = tween(180),
                            label = "tab_tint_$label",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(if (active) c.accentSoft else Color.Transparent)
                                .clickable { onSelect(id) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            when (id) {
                                NavSection.PHOTOS -> PiksIconPhotos(active = active, inactiveTint = c.subtle)
                                NavSection.ALBUMS -> PiksIconAlbums(active = active, inactiveTint = c.subtle)
                                NavSection.PLACES -> PiksIconPlaces(active = active, inactiveTint = c.subtle)
                                else -> PiksIconSettings(active = active, inactiveTint = c.subtle)
                            }
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                                color = tint,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Detached circular AI Search button on the right-most side (Liquid Glass orb OR Material 3 orb)
        if (liquidGlassEnabled) {
            Surface(
                modifier = Modifier
                    .size(62.dp)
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
                                Brush.linearGradient(
                                    listOf(
                                        c.accent.copy(alpha = 0.86f),
                                        Color(0xFF6366F1).copy(alpha = 0.82f),
                                    ),
                                )
                            } else {
                                Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .clickable { onSelect(NavSection.SEARCH) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "AI Search",
                            tint = if (searchActive) Color.White else glassInk,
                            modifier = Modifier.size(25.dp),
                        )
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = if (searchActive) Color(0xFFFDE68A) else activeTint,
                            modifier = Modifier
                                .size(12.dp)
                                .graphicsLayer {
                                    translationX = 4.dp.toPx()
                                    translationY = (-3).dp.toPx()
                                },
                        )
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .size(60.dp)
                    .graphicsLayer {
                        scaleX = searchScale
                        scaleY = searchScale
                    },
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = if (searchActive) 10.dp else 5.dp,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (searchActive) 1.5.dp else 1.dp,
                    color = if (searchActive) c.accent else c.borderStrong,
                ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (searchActive) {
                                Brush.linearGradient(listOf(c.accent, Color(0xFF6366F1)))
                            } else {
                                Brush.linearGradient(listOf(c.surfaceRaised, c.surfaceRaised))
                            },
                        )
                        .clickable { onSelect(NavSection.SEARCH) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "AI Search",
                            tint = if (searchActive) Color.White else c.ink,
                            modifier = Modifier.size(25.dp),
                        )
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = if (searchActive) Color(0xFFFDE68A) else c.accent,
                            modifier = Modifier
                                .size(12.dp)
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
            NavSection.PLACES to "Places",
            NavSection.SEARCH to "Search",
            NavSection.TRASH to "Trash",
        ).forEach { (id, label) ->
            PiksRailItem(id = id, label = label, active = section == id, onSelect = onSelect)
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
