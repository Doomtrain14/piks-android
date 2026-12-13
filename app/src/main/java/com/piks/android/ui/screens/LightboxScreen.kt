package com.piks.android.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import com.piks.android.AppContainer
import com.piks.android.crypto.Piks1Format
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultStatus
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.MediaItem
import com.piks.android.data.db.MediaUploadMetaEntity
import com.piks.android.media.PiksCachedHttpDataSource
import com.piks.android.media.PiksEncryptedDataSource
import com.piks.android.media.PiksImageRequest
import com.piks.android.media.PiksMediaCache
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksTagEditorSection
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import com.piks.android.viewmodel.DownloadProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LightboxScreen(
    items: List<MediaItem>,
    initialIndex: Int,
    albums: List<AlbumSummary> = emptyList(),
    isTrashView: Boolean,
    allowDelete: Boolean = true,
    allowDownload: Boolean = true,
    currentUserId: String? = null,
    shareKeyVersion: Long = 0L,
    vaultStatus: VaultStatus,
    activeDownload: DownloadProgressState?,
    container: AppContainer,
    onClose: () -> Unit,
    onToggleFavorite: (MediaItem) -> Unit,
    onAddToAlbum: (MediaItem) -> Unit,
    onDownload: (MediaItem) -> Unit,
    onDelete: (MediaItem, Boolean) -> Unit,
    onRestore: (MediaItem) -> Unit,
    onUpdateTags: (MediaItem, List<String>) -> Unit,
    recentTags: List<String> = emptyList(),
    libraryTags: List<String> = emptyList(),
    onEncryptedThumbGenerated: (String) -> Unit,
    onOpenVaultUnlock: () -> Unit,
    onEditPhoto: (MediaItem) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onCommentOnPhoto: ((MediaItem) -> Unit)? = null,
) {
    BackHandler(onBack = onClose)

    val accentColor = PiksThemeColors.current.accent
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, maxOf(0, items.lastIndex))
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
    val currentItem = items.getOrNull(pagerState.currentPage)
    val isOwnItem = currentUserId == null || currentItem == null || currentItem.userId == currentUserId
    val vaultUnlocked = vaultStatus == VaultStatus.UNLOCKED

    var showChrome by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showVideoMenu by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var decryptedMeta by remember(currentItem?.id, vaultUnlocked) { mutableStateOf<EncryptedMediaMetadata?>(null) }
    var localUploadMeta by remember(currentItem?.id) { mutableStateOf<MediaUploadMetaEntity?>(null) }
    var shareProgress by remember { mutableStateOf<DownloadProgressState?>(null) }

    // Swipe-down to dismiss state
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var isDismissDragging by remember { mutableStateOf(false) }
    val dismissThresholdPx = with(density) { 140.dp.toPx() }
    val animatedDragY by animateFloatAsState(
        targetValue = if (isDismissDragging) dismissDragY else 0f,
        animationSpec = if (isDismissDragging) tween(durationMillis = 0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "lightboxDismissY",
    )
    val dismissFraction = (animatedDragY / (dismissThresholdPx * 3.2f)).coerceIn(0f, 1f)
    val backdropAlpha = (1f - dismissFraction * 0.78f).coerceIn(0.22f, 1f)
    val contentScale = (1f - dismissFraction * 0.14f).coerceIn(0.86f, 1f)

    fun shareCurrentItem(item: MediaItem) {
        if (shareProgress != null) return
        scope.launch {
            shareProgress = DownloadProgressState(item.id, "Preparing share…", 0)
            try {
                val prepared = container.mediaDownloader.prepareShareFile(item) { stage, pct ->
                    shareProgress = DownloadProgressState(item.id, stage, pct)
                }
                shareProgress = null
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = prepared.mimeType
                    putExtra(Intent.EXTRA_STREAM, prepared.uri)
                    putExtra(Intent.EXTRA_TITLE, prepared.filename)
                    clipData = ClipData.newUri(context.contentResolver, prepared.filename, prepared.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share ${prepared.filename}"))
            } catch (e: Exception) {
                shareProgress = null
                Toast.makeText(
                    context,
                    e.message ?: "Unable to share media",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, vaultUnlocked) {
        showChrome = true
        showVideoMenu = false
        dismissDragY = 0f
        isDismissDragging = false

        // Balanced neighbor prefetching: warm ±1 adjacent photos (network + decrypt + decode)
        // and warm header + chunk 0 of the next video so swiping left/right feels instant.
        val nextItem = items.getOrNull(pagerState.currentPage + 1)
        val prevItem = items.getOrNull(pagerState.currentPage - 1)
        if (nextItem != null && (!nextItem.isEncrypted || vaultUnlocked)) {
            if (nextItem.isVideo) {
                container.mediaPrefetcher.prefetchVideoStart(nextItem)
            } else {
                container.mediaPrefetcher.prefetchPhoto(nextItem)
            }
        }
        if (prevItem != null && !prevItem.isVideo && (!prevItem.isEncrypted || vaultUnlocked)) {
            container.mediaPrefetcher.prefetchPhoto(prevItem)
        }
    }

    LaunchedEffect(currentItem?.id, vaultUnlocked) {
        localUploadMeta = if (currentItem != null) {
            withContext(Dispatchers.IO) {
                container.database.mediaUploadMetaDao().getByServerMediaId(currentItem.id)
            }
        } else {
            null
        }
        decryptedMeta = if (currentItem != null && currentItem.isEncrypted && vaultUnlocked) {
            container.vaultManager.getDecryptedMetadata(currentItem)
        } else {
            null
        }
    }

    if (currentItem == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val displayFilename = if (currentItem.isEncrypted) {
        decryptedMeta?.filename ?: "Encrypted ${currentItem.mediaType}"
    } else {
        currentItem.filename ?: "Untitled"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(Color.Black.copy(alpha = backdropAlpha)),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animatedDragY
                    scaleX = contentScale
                    scaleY = contentScale
                },
            key = { items[it].id },
        ) { page ->
            val item = items[page]
            val isCurrentPage = page == pagerState.currentPage
            val itemLocked = remember(item.id, item.isEncrypted, vaultUnlocked, shareKeyVersion) {
                if (!item.isEncrypted || vaultUnlocked) {
                    false
                } else {
                    val key = container.vaultManager.unwrapItemFileKey(item)
                    if (key != null) {
                        key.fill(0)
                        false
                    } else {
                        true
                    }
                }
            }
            if (itemLocked) {
                LockedLightboxPage(onOpenVaultUnlock = onOpenVaultUnlock)
            } else if (item.isVideo) {
                VideoLightboxPage(
                    item = item,
                    active = isCurrentPage,
                    vaultUnlocked = vaultUnlocked,
                    shareKeyVersion = shareKeyVersion,
                    reserveFilmstripSpace = items.size > 1,
                    container = container,
                    onControllerVisibilityChanged = { visible ->
                        if (isCurrentPage) showChrome = visible
                    },
                )
            } else {
                ZoomablePhotoPage(
                    item = item,
                    active = isCurrentPage,
                    vaultUnlocked = vaultUnlocked,
                    bottomBarVisible = showChrome && !isDismissDragging,
                    container = container,
                    onEncryptedThumbGenerated = onEncryptedThumbGenerated,
                    onVerticalDismissDrag = { dragY ->
                        isDismissDragging = true
                        dismissDragY = dragY
                    },
                    onVerticalDismissEnd = { dragY ->
                        if (dragY >= dismissThresholdPx) {
                            onClose()
                        } else {
                            isDismissDragging = false
                            dismissDragY = 0f
                        }
                    },
                    onTap = { showChrome = !showChrome },
                )
            }
        }

        // Single clean Top Bar (cinema-minimal)
        AnimatedVisibility(
            visible = showChrome && !isDismissDragging,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (currentItem.isEncrypted) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = "Encrypted",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = FormatUtils.formatDateTime(currentItem.takenAt),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (items.size > 1) {
                            Text(
                                text = "${pagerState.currentPage + 1} of ${items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }

                    if (!isTrashView && onCommentOnPhoto != null) {
                        IconButton(onClick = { onCommentOnPhoto(currentItem) }) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = "Comment on photo",
                                tint = Color.White,
                            )
                        }
                    }

                    // Videos keep actions in top-right menu so ExoPlayer bottom seekbar stays 100% clear
                    if (currentItem.isVideo) {
                        if (!isTrashView && isOwnItem) {
                            IconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onToggleFavorite(currentItem)
                                },
                            ) {
                                Icon(
                                    imageVector = if (currentItem.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (currentItem.isFavorite) Color(0xFFFF4D6D) else Color.White,
                                )
                            }
                        }
                        if (!isTrashView && isOwnItem && (!currentItem.isEncrypted || vaultUnlocked)) {
                            val hasTags = (if (currentItem.isEncrypted) decryptedMeta?.tags else currentItem.tags).orEmpty().isNotEmpty()
                            IconButton(onClick = { showTagSheet = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.LocalOffer,
                                    contentDescription = "Tags",
                                    tint = if (hasTags) accentColor else Color.White,
                                )
                            }
                        }
                        IconButton(onClick = { showInfoSheet = true }) {
                            Icon(Icons.Outlined.Info, contentDescription = "Info & Tags", tint = Color.White)
                        }
                        Box {
                            IconButton(onClick = { showVideoMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "More actions", tint = Color.White)
                            }
                            DropdownMenu(
                                expanded = showVideoMenu,
                                onDismissRequest = { showVideoMenu = false },
                            ) {
                                if (isTrashView) {
                                    DropdownMenuItem(
                                        text = { Text("Restore") },
                                        leadingIcon = { Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null) },
                                        onClick = {
                                            showVideoMenu = false
                                            onRestore(currentItem)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete forever", color = Color(0xFFE11D48)) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = Color(0xFFE11D48)) },
                                        onClick = {
                                            showVideoMenu = false
                                            if (currentItem.isEncrypted && !vaultUnlocked) onDelete(currentItem, true) else showPermanentDeleteConfirm = true
                                        },
                                    )
                                } else {
                                    if (allowDownload) {
                                        DropdownMenuItem(
                                            text = { Text("Share") },
                                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                            onClick = {
                                                showVideoMenu = false
                                                shareCurrentItem(currentItem)
                                            },
                                        )
                                    }
                                    if (isOwnItem) {
                                        DropdownMenuItem(
                                            text = { Text("Add to album") },
                                            leadingIcon = { Icon(Icons.Outlined.AddToPhotos, contentDescription = null) },
                                            onClick = {
                                                showVideoMenu = false
                                                onAddToAlbum(currentItem)
                                            },
                                        )
                                    }
                                    if (allowDownload) {
                                        DropdownMenuItem(
                                            text = { Text("Download original") },
                                            leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                                            onClick = {
                                                showVideoMenu = false
                                                onDownload(currentItem)
                                            },
                                        )
                                    }
                                    if (allowDelete && isOwnItem) {
                                        DropdownMenuItem(
                                            text = { Text("Move to Trash", color = Color(0xFFE11D48)) },
                                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFE11D48)) },
                                            onClick = {
                                                showVideoMenu = false
                                                onDelete(currentItem, false)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (!isTrashView && isOwnItem && (!currentItem.isEncrypted || vaultUnlocked)) {
                            val hasTags = (if (currentItem.isEncrypted) decryptedMeta?.tags else currentItem.tags).orEmpty().isNotEmpty()
                            IconButton(onClick = { showTagSheet = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.LocalOffer,
                                    contentDescription = "Tags",
                                    tint = if (hasTags) accentColor else Color.White,
                                )
                            }
                        }
                        IconButton(onClick = { showInfoSheet = true }) {
                            Icon(Icons.Outlined.Info, contentDescription = "Info & Tags", tint = Color.White)
                        }
                    }
                }

                // Live device download or share preparation progress banner (tap to open Downloads queue)
                val activeTransfer = activeDownload ?: shareProgress
                if (activeTransfer != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .then(
                                if (activeDownload != null) {
                                    Modifier.clickable(onClick = onOpenDownloads)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = activeTransfer.stage,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                            activeTransfer.percent?.let { pct ->
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                        if (activeTransfer.percent != null) {
                            LinearProgressIndicator(
                                progress = { (activeTransfer.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = accentColor,
                                trackColor = Color.White.copy(alpha = 0.16f),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = accentColor,
                                trackColor = Color.White.copy(alpha = 0.16f),
                            )
                        }
                    }
                }
            }
        }

        // Bottom mini thumbnail filmstrip (visible for both photos and videos) + clean action row for photos
        val showBottomArea = !isDismissDragging && (
            (currentItem.isVideo && items.size > 1) ||
                (!currentItem.isVideo && showChrome)
            )
        AnimatedVisibility(
            visible = showBottomArea,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))),
                    )
                    .navigationBarsPadding()
                    .padding(bottom = if (currentItem.isVideo) 8.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (items.size > 1) {
                    LightboxFilmstripRow(
                        items = items,
                        currentIndex = pagerState.currentPage,
                        vaultUnlocked = vaultUnlocked,
                        accentColor = accentColor,
                        imageLoader = container.imageLoader,
                        onSelectIndex = { targetIdx ->
                            if (targetIdx != pagerState.currentPage) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                scope.launch {
                                    if (abs(targetIdx - pagerState.currentPage) <= 6) {
                                        pagerState.animateScrollToPage(targetIdx)
                                    } else {
                                        pagerState.scrollToPage(targetIdx)
                                    }
                                }
                            }
                        },
                    )
                }

                if (!currentItem.isVideo) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isTrashView) {
                            IconButton(onClick = { onRestore(currentItem) }) {
                                Icon(Icons.Outlined.RestoreFromTrash, contentDescription = "Restore", tint = Color(0xFF10B981))
                            }
                            IconButton(
                                onClick = {
                                    if (currentItem.isEncrypted && !vaultUnlocked) onDelete(currentItem, true) else showPermanentDeleteConfirm = true
                                },
                            ) {
                                Icon(Icons.Outlined.DeleteForever, contentDescription = "Delete forever", tint = Color(0xFFFB7185))
                            }
                        } else {
                            if (isOwnItem) {
                                IconButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onToggleFavorite(currentItem)
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (currentItem.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (currentItem.isFavorite) Color(0xFFFF4D6D) else Color.White,
                                    )
                                }
                            }
                            if (allowDownload) {
                                IconButton(onClick = { shareCurrentItem(currentItem) }) {
                                    Icon(Icons.Outlined.Share, contentDescription = "Share", tint = Color.White)
                                }
                            }
                            if (isOwnItem && (!currentItem.isEncrypted || vaultUnlocked)) {
                                IconButton(onClick = { onEditPhoto(currentItem) }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit photo", tint = Color.White)
                                }
                            }
                            if (isOwnItem) {
                                IconButton(onClick = { onAddToAlbum(currentItem) }) {
                                    Icon(Icons.Outlined.AddToPhotos, contentDescription = "Add to album", tint = Color.White)
                                }
                            }
                            if (allowDownload) {
                                IconButton(onClick = { onDownload(currentItem) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Download", tint = Color.White)
                                }
                            }
                            if (allowDelete && isOwnItem) {
                                IconButton(onClick = { onDelete(currentItem, false) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Move to Trash", tint = Color(0xFFFB7185))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dedicated 1-tap Quick Tag bottom sheet (accessible directly from Lightbox top bar)
    if (showTagSheet) {
        val c = PiksThemeColors.current
        val currentTags = if (currentItem.isEncrypted) {
            decryptedMeta?.tags ?: emptyList()
        } else {
            currentItem.tags
        }
        val contextSuggestions = remember(currentItem.id, decryptedMeta, currentItem.placeName) {
            buildList {
                val exifInfo = if (currentItem.isEncrypted) decryptedMeta?.exif else currentItem.exif
                val place = currentItem.placeName
                    ?: if (exifInfo?.latitude != null && exifInfo.longitude != null) {
                        container.placeNameResolver.getCached(exifInfo.latitude, exifInfo.longitude)
                    } else {
                        null
                    }
                if (!place.isNullOrBlank()) {
                    place.split(",").firstOrNull()?.trim()?.takeIf { it.length in 2..28 }?.let { add(it) }
                }
                val year = currentItem.takenAt.take(4)
                if (year.length == 4 && year.all { it.isDigit() }) add(year)
                if (currentItem.mediaType == "video") add("video")
                val cam = exifInfo?.cameraModel
                if (!cam.isNullOrBlank() && cam.length <= 24) add(cam.trim())
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showTagSheet = false },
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
                Text(
                    text = if (currentItem.isEncrypted) "Tags (Encrypted)" else "Tags",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                )
                PiksTagEditorSection(
                    currentTags = currentTags,
                    recentTags = recentTags,
                    libraryTags = libraryTags,
                    contextSuggestions = contextSuggestions,
                    onAddTag = { tag ->
                        val next = currentTags + tag
                        if (currentItem.isEncrypted && decryptedMeta != null) {
                            decryptedMeta = decryptedMeta?.copy(tags = next)
                        }
                        onUpdateTags(currentItem, next)
                    },
                    onRemoveTag = { tag ->
                        val next = currentTags.filterNot { it == tag }
                        if (currentItem.isEncrypted && decryptedMeta != null) {
                            decryptedMeta = decryptedMeta?.copy(tags = next)
                        }
                        onUpdateTags(currentItem, next)
                    },
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showInfoSheet) {
        val c = PiksThemeColors.current
        val currentTags = if (currentItem.isEncrypted) {
            decryptedMeta?.tags ?: emptyList()
        } else {
            currentItem.tags
        }
        val exif = if (currentItem.isEncrypted) decryptedMeta?.exif else currentItem.exif
        val contextSuggestions = remember(currentItem.id, decryptedMeta, currentItem.placeName) {
            buildList {
                val place = currentItem.placeName
                    ?: if (exif?.latitude != null && exif.longitude != null) {
                        container.placeNameResolver.getCached(exif.latitude, exif.longitude)
                    } else {
                        null
                    }
                if (!place.isNullOrBlank()) {
                    place.split(",").firstOrNull()?.trim()?.takeIf { it.length in 2..28 }?.let { add(it) }
                }
                val year = currentItem.takenAt.take(4)
                if (year.length == 4 && year.all { it.isDigit() }) add(year)
                if (currentItem.mediaType == "video") add("video")
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            containerColor = c.surface,
            contentColor = c.ink,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Details & EXIF", style = MaterialTheme.typography.titleLarge, color = c.ink)

                InfoRow("Filename", displayFilename)
                InfoRow("Taken", FormatUtils.formatDateTime(currentItem.takenAt))
                InfoRow(
                    "Protection",
                    if (currentItem.isEncrypted) "AES-256-GCM Zero-Knowledge (PIKS1)" else "Standard",
                )
                val qualityText = remember(currentItem.uploadQuality, localUploadMeta, decryptedMeta) {
                    val local = localUploadMeta
                    val encQ = decryptedMeta?.uploadQuality
                    when {
                        local != null && local.uploadQuality == "storage_saver" -> {
                            val pct = if (local.originalSizeBytes > local.uploadedSizeBytes && local.originalSizeBytes > 0L) {
                                (((local.originalSizeBytes - local.uploadedSizeBytes) * 100L) / local.originalSizeBytes).toInt()
                            } else {
                                0
                            }
                            if (pct > 0) "Storage Saver (saved $pct%)" else "Storage Saver"
                        }
                        encQ == "storage_saver" -> {
                            val saved = decryptedMeta?.savedBytes ?: 0L
                            val totalOrig = (decryptedMeta?.originalSize ?: 0L) + saved
                            val pct = if (saved > 0L && totalOrig > 0L) ((saved * 100L) / totalOrig).toInt() else 0
                            if (pct > 0) "Storage Saver (saved $pct%)" else "Storage Saver"
                        }
                        currentItem.uploadQuality == "storage_saver" -> "Storage Saver"
                        else -> "Original"
                    }
                }
                InfoRow("Saved quality", qualityText)
                if (currentItem.width != null && currentItem.height != null) {
                    InfoRow("Dimensions", "${currentItem.width} × ${currentItem.height}")
                }
                InfoRow("Size", FormatUtils.formatBytes(currentItem.sizeBytes))
                if (currentItem.isVideo && currentItem.durationSec != null) {
                    InfoRow("Duration", FormatUtils.formatDuration(currentItem.durationSec))
                }
                InfoRow("Cloud Sync", currentItem.storageStatus)

                val memberAlbums = remember(currentItem.albumIds, albums) {
                    val ids = currentItem.albumIds.orEmpty().toSet()
                    if (ids.isEmpty()) emptyList() else albums.filter { it.id in ids }
                }
                if (memberAlbums.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    Text("Albums", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        memberAlbums.forEach { album ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = album.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.accentInk,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                if (exif != null) {
                    HorizontalDivider(color = c.border)
                    Text("Camera & EXIF", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    val camera = listOfNotNull(exif.cameraMake, exif.cameraModel).joinToString(" ").trim()
                    if (camera.isNotEmpty()) InfoRow("Camera", camera)
                    exif.lensModel?.let { InfoRow("Lens", it) }
                    val exposure = listOfNotNull(
                        exif.focalLength,
                        exif.aperture,
                        exif.exposureTime?.let { "${it}s" },
                        exif.iso?.let { "ISO $it" },
                    ).joinToString(" · ")
                    if (exposure.isNotEmpty()) InfoRow("Exposure", exposure)
                    if (exif.latitude != null && exif.longitude != null) {
                        var resolvedPlace by remember(currentItem.id, exif.latitude, exif.longitude) {
                            mutableStateOf(
                                currentItem.placeName
                                    ?: container.placeNameResolver.getCached(exif.latitude, exif.longitude),
                            )
                        }
                        LaunchedEffect(currentItem.id, exif.latitude, exif.longitude) {
                            if (resolvedPlace.isNullOrBlank()) {
                                resolvedPlace = container.placeNameResolver.resolve(exif.latitude, exif.longitude)
                            }
                        }
                        val locText = if (!resolvedPlace.isNullOrBlank()) {
                            "$resolvedPlace (${"%.4f".format(exif.latitude)}, ${"%.4f".format(exif.longitude)})"
                        } else {
                            "${"%.5f".format(exif.latitude)}, ${"%.5f".format(exif.longitude)}"
                        }
                        InfoRow("Location", locText)
                    }
                }

                val canEditTags = !isTrashView && isOwnItem && (!currentItem.isEncrypted || vaultUnlocked)
                if (canEditTags) {
                    HorizontalDivider(color = c.border)
                    Text(
                        text = if (currentItem.isEncrypted) "Tags (Encrypted)" else "Tags",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.ink,
                    )
                    PiksTagEditorSection(
                        currentTags = currentTags,
                        recentTags = recentTags,
                        libraryTags = libraryTags,
                        contextSuggestions = contextSuggestions,
                        onAddTag = { tag ->
                            val next = currentTags + tag
                            if (currentItem.isEncrypted && decryptedMeta != null) {
                                decryptedMeta = decryptedMeta?.copy(tags = next)
                            }
                            onUpdateTags(currentItem, next)
                        },
                        onRemoveTag = { tag ->
                            val next = currentTags.filterNot { it == tag }
                            if (currentItem.isEncrypted && decryptedMeta != null) {
                                decryptedMeta = decryptedMeta?.copy(tags = next)
                            }
                            onUpdateTags(currentItem, next)
                        },
                    )
                } else if (currentTags.isNotEmpty()) {
                    HorizontalDivider(color = c.border)
                    Text("Tags", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        currentTags.forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.accentInk,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showPermanentDeleteConfirm) {
        PiksConfirmDialog(
            title = "Delete permanently?",
            description = "This permanently removes the file from storage and cannot be undone.",
            confirmLabel = "Delete forever",
            danger = true,
            onConfirm = {
                showPermanentDeleteConfirm = false
                onDelete(currentItem, true)
            },
            onDismiss = { showPermanentDeleteConfirm = false },
        )
    }
}

private sealed class FullResLoadState {
    data object Idle : FullResLoadState()
    data class Loading(val stage: String, val percent: Int?) : FullResLoadState()
    data class Ready(val bitmap: Bitmap, val fromInstantCache: Boolean = false) : FullResLoadState()
    data class Error(val message: String) : FullResLoadState()
}

@Composable
private fun ZoomablePhotoPage(
    item: MediaItem,
    active: Boolean,
    vaultUnlocked: Boolean,
    bottomBarVisible: Boolean,
    container: AppContainer,
    onEncryptedThumbGenerated: (String) -> Unit,
    onVerticalDismissDrag: (Float) -> Unit,
    onVerticalDismissEnd: (Float) -> Unit,
    onTap: () -> Unit,
) {
    val accentColor = PiksThemeColors.current.accent
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var containerSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
    var reloadTick by remember(item.id) { mutableIntStateOf(0) }
    // Latch activation so off-screen pages wait until visited, and once started never cancel/restart on swipe
    var activated by remember(item.id) { mutableStateOf(active) }
    if (active && !activated) {
        activated = true
    }
    var loadState by remember(item.id, vaultUnlocked) {
        val ramHit = if (!item.isEncrypted || vaultUnlocked) container.hdBitmapCache.get(item.id) else null
        mutableStateOf<FullResLoadState>(
            if (ramHit != null) FullResLoadState.Ready(ramHit, fromInstantCache = true) else FullResLoadState.Idle,
        )
    }

    LaunchedEffect(item.id, vaultUnlocked, activated, reloadTick) {
        if (!activated) return@LaunchedEffect
        if (loadState is FullResLoadState.Ready && reloadTick == 0) return@LaunchedEffect

        try {
            val result = container.mediaPrefetcher.loadOrJoinPhoto(
                item = item,
                skipRamCache = reloadTick > 0,
            ) { stage, pct ->
                loadState = FullResLoadState.Loading(stage, pct)
            }

            val decoded = result.bitmap
            loadState = FullResLoadState.Ready(decoded, fromInstantCache = result.fromInstantCache)

            // Backfill missing encrypted thumbnail on the server (synced from Web)
            if (item.isEncrypted && !item.hasThumb && vaultUnlocked) {
                withContext(Dispatchers.IO) {
                    try {
                        val thumbJpeg = encodeBitmapThumbnailJpeg(decoded, maxDimension = 480)
                        val fileKey = container.vaultManager.unwrapItemFileKey(item)
                        if (thumbJpeg != null && fileKey != null) {
                            try {
                                val encThumb = PiksCryptoEngine.encryptBufferPiks1(
                                    thumbJpeg,
                                    fileKey,
                                    Piks1Format.DEFAULT_CHUNK_SIZE,
                                )
                                if (encThumb.size <= 2 * 1024 * 1024) {
                                    container.api.updateEncryptedThumb(item.id, encThumb)
                                    container.vaultManager.putCachedDecryptedThumb(item.id, thumbJpeg)
                                    container.mediaCache.putAsync(PiksMediaCache.thumbKey(item.id), thumbJpeg, vault = true)
                                    withContext(Dispatchers.Main) {
                                        onEncryptedThumbGenerated(item.id)
                                    }
                                }
                            } finally {
                                fileKey.fill(0)
                            }
                        }
                    } catch (_: Exception) {
                        // Best-effort backfill
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            loadState = FullResLoadState.Error(e.message ?: "Failed to load full quality")
        }
    }

    val readyState = loadState as? FullResLoadState.Ready
    val fullResBitmap = readyState?.bitmap
    val fullResImageBitmap = remember(fullResBitmap) { fullResBitmap?.asImageBitmap() }
    val fullResAlpha by animateFloatAsState(
        targetValue = if (fullResBitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (readyState?.fromInstantCache == true) 0 else 180),
        label = "fullResReveal",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(item.id) {
                // Multi-touch pinch-to-zoom with clamped pan bounds + single-finger swipe-down to dismiss at 1x
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var verticalDismissActive = false
                    var horizontalLocked = false
                    var totalDx = 0f
                    var totalDy = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.02f) {
                            if (verticalDismissActive) {
                                verticalDismissActive = false
                                onVerticalDismissEnd(0f)
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale > 1.02f) {
                                val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY),
                                )
                            } else {
                                Offset.Zero
                            }
                            if (pointerCount >= 2 || abs(panChange.x) > 0f || abs(panChange.y) > 0f) {
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        } else if (pointerCount == 1) {
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!verticalDismissActive && !horizontalLocked) {
                                if (totalDy > 20f && totalDy > abs(totalDx) * 1.35f) {
                                    verticalDismissActive = true
                                } else if (abs(totalDx) > 20f && abs(totalDx) >= abs(totalDy)) {
                                    horizontalLocked = true
                                }
                            }
                            if (verticalDismissActive) {
                                if (change.positionChanged()) change.consume()
                                onVerticalDismissDrag(totalDy.coerceAtLeast(0f))
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalDismissActive) {
                        onVerticalDismissEnd(totalDy.coerceAtLeast(0f))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val transformMod = Modifier
            .fillMaxSize()
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offset.x,
                translationY = offset.y,
            )

        // 1. Instant low-resolution thumbnail preview (already cached from gallery grid)
        AsyncImage(
            model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
            contentDescription = item.filename ?: "Photo preview",
            imageLoader = container.imageLoader,
            contentScale = ContentScale.Fit,
            modifier = transformMod,
        )

        // 2. Smoothly crossfade full-resolution image once downloaded & decoded
        if (fullResImageBitmap != null) {
            Image(
                bitmap = fullResImageBitmap,
                contentDescription = item.filename ?: "Full-resolution photo",
                contentScale = ContentScale.Fit,
                modifier = transformMod.alpha(fullResAlpha),
            )
        }

        // 3. Compact loading / error status pill at bottom (only for active network fetch or error — never on cache hit)
        AnimatedVisibility(
            visible = loadState is FullResLoadState.Loading || loadState is FullResLoadState.Error,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (bottomBarVisible) 136.dp else 22.dp),
        ) {
            when (val st = loadState) {
                is FullResLoadState.Loading -> {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (st.percent != null && st.percent > 0) {
                            CircularProgressIndicator(
                                progress = { (st.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentColor,
                                trackColor = Color.White.copy(alpha = 0.2f),
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = accentColor,
                            )
                        }
                        Text(
                            text = if (st.percent != null && st.percent in 1..99) {
                                "${st.stage} · ${st.percent}%"
                            } else {
                                st.stage
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
                is FullResLoadState.Error -> {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFFE11D48).copy(alpha = 0.88f))
                            .clickable { reloadTick += 1 }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Retry",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Full quality failed · Tap to retry",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
                is FullResLoadState.Idle,
                is FullResLoadState.Ready,
                -> {}
            }
        }

        // Subtle zoom level pill when zoomed in
        if (scale > 1.05f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .clickable {
                        scale = 1f
                        offset = Offset.Zero
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${"%.1f".format(scale)}×",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun LightboxFilmstripRow(
    items: List<MediaItem>,
    currentIndex: Int,
    vaultUnlocked: Boolean,
    accentColor: Color,
    imageLoader: ImageLoader,
    onSelectIndex: (Int) -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 3).coerceAtLeast(0))
    val placeholder = remember { ColorPainter(Color(0xFF2C313A)) }

    LaunchedEffect(currentIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo
        val viewportWidth = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
        val itemWidthPx = visible.firstOrNull()?.size ?: 120
        val centerOffset = -((viewportWidth - itemWidthPx) / 2).coerceAtLeast(0)
        try {
            listState.animateScrollToItem(index = currentIndex, scrollOffset = centerOffset)
        } catch (_: Exception) {
        }
    }

    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.58f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { idx, item ->
                val isActive = idx == currentIndex
                val isLocked = item.isEncrypted && !vaultUnlocked
                Box(
                    modifier = Modifier
                        .size(width = if (isActive) 48.dp else 42.dp, height = if (isActive) 48.dp else 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF2C313A))
                        .then(
                            if (isActive) {
                                Modifier.border(2.dp, accentColor, RoundedCornerShape(6.dp))
                            } else {
                                Modifier.alpha(0.62f)
                            },
                        )
                        .clickable { onSelectIndex(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Locked",
                            tint = Color(0xFFE5C07B),
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        val req = remember(item.id, item.hasThumb, vaultUnlocked) {
                            ImageRequest.Builder(context)
                                .data(PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked))
                                .size(112, 112)
                                .precision(Precision.INEXACT)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = null,
                            imageLoader = imageLoader,
                            placeholder = placeholder,
                            error = placeholder,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (item.isVideo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(1.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun encodeBitmapThumbnailJpeg(bitmap: Bitmap, maxDimension: Int): ByteArray? {
    return try {
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > maxDimension) {
            val ratio = maxDimension.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                maxOf(1, (bitmap.width * ratio).toInt()),
                maxOf(1, (bitmap.height * ratio).toInt()),
                true,
            )
        } else {
            bitmap
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        if (scaled !== bitmap) scaled.recycle()
        baos.toByteArray()
    } catch (_: Exception) {
        null
    }
}

private class VideoPlayerHolder(
    val player: ExoPlayer,
    val fileKey: ByteArray?,
    val encryptedFactory: PiksEncryptedDataSource.Factory?,
    val standardFactory: PiksCachedHttpDataSource.Factory?,
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoLightboxPage(
    item: MediaItem,
    active: Boolean,
    vaultUnlocked: Boolean,
    shareKeyVersion: Long = 0L,
    reserveFilmstripSpace: Boolean,
    container: AppContainer,
    onControllerVisibilityChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val mediaUrl = remember(item.id) { container.api.mediaBlobUrl(item.id) }
    var isBuffering by remember(item.id, vaultUnlocked, shareKeyVersion) { mutableStateOf(true) }
    var firstFrameRendered by remember(item.id, vaultUnlocked, shareKeyVersion) { mutableStateOf(false) }
    var playbackError by remember(item.id, vaultUnlocked, shareKeyVersion) { mutableStateOf<String?>(null) }

    val playerHolder = remember(item.id, vaultUnlocked, shareKeyVersion) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 750,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500,
            )
            .build()
        val player = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
        val fileKey = if (item.isEncrypted && vaultUnlocked) container.vaultManager.unwrapItemFileKey(item) else null
        var encryptedFactory: PiksEncryptedDataSource.Factory? = null
        var standardFactory: PiksCachedHttpDataSource.Factory? = null
        if (item.isEncrypted && fileKey == null) {
            isBuffering = false
            playbackError = "Unable to unwrap decryption key for this shared video"
        } else {
            val factory = if (item.isEncrypted && fileKey != null) {
                PiksEncryptedDataSource.Factory(
                    api = container.api,
                    mediaId = item.id,
                    mediaUrl = mediaUrl,
                    fileKey = fileKey,
                    cache = container.mediaCache,
                    encryptedSizeBytes = item.encryptedSizeBytes,
                ).also { encryptedFactory = it }
            } else if (item.sizeBytes > 0L) {
                PiksCachedHttpDataSource.Factory(
                    api = container.api,
                    mediaId = item.id,
                    mediaUrl = mediaUrl,
                    totalSizeBytes = item.sizeBytes,
                    cache = container.mediaCache,
                ).also { standardFactory = it }
            } else {
                OkHttpDataSource.Factory(container.okHttpClient)
            }
            val source = ProgressiveMediaSource.Factory(factory)
                .createMediaSource(ExoMediaItem.fromUri(Uri.parse(mediaUrl)))
            player.setMediaSource(source)
            player.prepare()
        }
        VideoPlayerHolder(player, fileKey, encryptedFactory, standardFactory)
    }

    DisposableEffect(item.id, vaultUnlocked, shareKeyVersion) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                isBuffering = false
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = error.localizedMessage ?: "Unable to stream video"
            }
        }
        playerHolder.player.addListener(listener)
        onDispose {
            playerHolder.player.removeListener(listener)
            playerHolder.player.release()
            playerHolder.encryptedFactory?.releaseKeys()
            playerHolder.standardFactory?.release()
            playerHolder.fileKey?.fill(0)
        }
    }

    LaunchedEffect(active, playerHolder.player) {
        playerHolder.player.playWhenReady = active
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = if (reserveFilmstripSpace) 76.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = playerHolder.player
                    useController = true
                    controllerShowTimeoutMs = 3000
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            onControllerVisibilityChanged(visibility == View.VISIBLE)
                        },
                    )
                }
            },
            update = { view ->
                if (view.player !== playerHolder.player) {
                    view.player = playerHolder.player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Show cached video poster thumbnail underneath until first video frame renders
        if (!firstFrameRendered && playbackError == null) {
            AsyncImage(
                model = PiksImageRequest(item = item, fullSize = false, vaultUnlocked = vaultUnlocked),
                contentDescription = item.filename ?: "Video poster",
                imageLoader = container.imageLoader,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Centered buffering / decrypting indicator
        if (isBuffering && playbackError == null) {
            val accentColor = PiksThemeColors.current.accent
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = accentColor,
                )
                Text(
                    text = if (item.isEncrypted) "Decrypting video stream…" else "Buffering video…",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }

        // Playback error state with retry
        playbackError?.let { errMsg ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .border(1.dp, Color(0xFFFB7185).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(28.dp))
                Text(errMsg, style = MaterialTheme.typography.bodySmall, color = Color.White)
                PiksPrimaryButton(
                    text = "Retry",
                    onClick = {
                        playbackError = null
                        isBuffering = true
                        playerHolder.player.prepare()
                        playerHolder.player.playWhenReady = true
                    },
                )
            }
        }
    }
}

@Composable
private fun LockedLightboxPage(onOpenVaultUnlock: () -> Unit) {
    val c = PiksThemeColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.warningSoft)
                .border(1.dp, c.warning.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.warning, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Vault Locked", style = MaterialTheme.typography.titleLarge, color = Color.White)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Unlock your zero-knowledge Vault to view and decrypt this item on-device.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(18.dp))
        PiksPrimaryButton(text = "Unlock Vault", onClick = onOpenVaultUnlock)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.subtle)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = c.ink,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
