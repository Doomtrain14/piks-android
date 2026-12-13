package com.piks.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.piks.android.data.api.AlbumComment
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.ApiException
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.RealtimeServerEvent
import com.piks.android.media.PiksAlbumCoverRequest
import com.piks.android.media.PiksImageRequest
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

private val QUICK_CHAT_EMOJIS = listOf("❤️", "😂", "👍", "🔥", "😮", "🎉")

/**
 * Speech-bubble shape with a smooth curved tail on the bottom-right (`isMine`)
 * or bottom-left (`!isMine`).
 */
@Composable
private fun rememberChatBubbleShape(isMine: Boolean): Shape {
    val density = LocalDensity.current
    val rPx = with(density) { 16.dp.toPx() }
    val tailPx = with(density) { 7.dp.toPx() }
    val tailCurveY = with(density) { 12.dp.toPx() }
    val tailInsetX = with(density) { 9.dp.toPx() }
    val tailCtrlY = with(density) { 3.dp.toPx() }
    val tailCtrlX = with(density) { 2.dp.toPx() }

    return remember(isMine, rPx, tailPx) {
        GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val r = minOf(rPx, h / 2f, (w - tailPx) / 2f).coerceAtLeast(2f)

            if (isMine) {
                val right = w - tailPx
                moveTo(r, 0f)
                lineTo(right - r, 0f)
                arcTo(Rect(right - 2 * r, 0f, right, 2 * r), -90f, 90f, false)
                lineTo(right, (h - tailCurveY).coerceAtLeast(r))
                quadraticTo(right, h - tailCtrlY, w, h - 1f)
                quadraticTo(right - tailCtrlX, h + 1f, (right - tailInsetX).coerceAtLeast(r), h)
                lineTo(r, h)
                arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
                lineTo(0f, r)
                arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            } else {
                val left = tailPx
                moveTo(left + r, 0f)
                lineTo(w - r, 0f)
                arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
                lineTo(w, h - r)
                arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
                lineTo((left + tailInsetX).coerceAtMost(w - r), h)
                quadraticTo(left + tailCtrlX, h + 1f, 0f, h - 1f)
                quadraticTo(left, h - tailCtrlY, left, (h - tailCurveY).coerceAtLeast(r))
                lineTo(left, r)
                arcTo(Rect(left, 0f, left + 2 * r, 2 * r), 180f, 90f, false)
            }
            close()
        }
    }
}

@Composable
private fun ChatBubblePopBox(
    isMine: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val slideX = with(density) { (if (isMine) 32.dp else (-32).dp).toPx() }
    val slideY = with(density) { 14.dp.toPx() }
    val progress = remember { Animatable(if (animate) 0f else 1f) }

    LaunchedEffect(animate) {
        if (animate && progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    val p = progress.value
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = p.coerceIn(0f, 1f)
                val s = 0.84f + 0.16f * p
                scaleX = s
                scaleY = s
                translationX = slideX * (1f - p)
                translationY = slideY * (1f - p)
                transformOrigin = TransformOrigin(if (isMine) 1f else 0f, 1f)
            },
    ) {
        content()
    }
}

/**
 * Full-screen shared album conversation. Press & hold a message for emoji reactions and
 * Reply / Copy / Delete; system Back closes the menu first, then the conversation.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumChatSheet(
    album: AlbumSummary,
    currentUserId: String,
    initialMedia: MediaItem?,
    vaultUnlocked: Boolean,
    shareKeyVersion: Long,
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, avatarUpdatedAt: String?) -> String?,
    onLoadComments: suspend (albumId: String) -> List<AlbumComment>,
    onPostComment: suspend (albumId: String, body: String, parentId: String?, mediaId: String?) -> AlbumComment,
    onDeleteComment: suspend (albumId: String, commentId: String) -> Unit,
    onToggleReaction: suspend (albumId: String, commentId: String, emoji: String) -> AlbumComment,
    realtimeEvents: SharedFlow<RealtimeServerEvent>? = null,
    sseConnected: Boolean = false,
    onMarkRead: (albumId: String) -> Unit,
    onOpenMedia: (album: AlbumSummary, mediaId: String) -> Unit,
    onShowToast: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val composerFocus = remember { FocusRequester() }
    val messagesAreaCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    var comments by remember(album.id) { mutableStateOf<List<AlbumComment>>(emptyList()) }
    var initialLoadDone by remember(album.id) { mutableStateOf(false) }
    var animatedCommentIds by remember(album.id) { mutableStateOf<Set<String>>(emptySet()) }
    var sendPulse by remember { mutableStateOf(false) }
    var loading by remember(album.id) { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var serverUnsupported by remember(album.id) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var draftText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<AlbumComment?>(null) }
    var attachedMedia by remember(album.id, initialMedia?.id) { mutableStateOf(initialMedia) }
    var actionTarget by remember { mutableStateOf<ChatActionTarget?>(null) }

    BackHandler {
        if (actionTarget != null) actionTarget = null else onDismiss()
    }

    // Close the press-and-hold menu if its message disappears (deleted elsewhere)
    LaunchedEffect(comments) {
        val target = actionTarget ?: return@LaunchedEffect
        if (comments.none { it.id == target.comment.id }) actionTarget = null
    }

    val commentsById = remember(comments) { comments.associateBy { it.id } }
    val myBubbleShape = rememberChatBubbleShape(isMine = true)
    val otherBubbleShape = rememberChatBubbleShape(isMine = false)

    suspend fun refresh(initial: Boolean) {
        if (initial) loading = true
        try {
            val fetched = onLoadComments(album.id)
            if (initialLoadDone) {
                val existingIds = comments.map { it.id }.toSet()
                val newlyArrived = fetched.filter { it.id !in existingIds }
                if (newlyArrived.isNotEmpty()) {
                    animatedCommentIds = animatedCommentIds + newlyArrived.map { it.id }
                    onMarkRead(album.id)
                }
            } else {
                initialLoadDone = true
            }
            comments = fetched.distinctBy { it.id }
            serverUnsupported = false
            errorMessage = null
        } catch (e: ApiException) {
            if (e.status == 404) {
                serverUnsupported = true
            } else if (initial) {
                errorMessage = e.message
            }
        } catch (e: Exception) {
            if (initial) errorMessage = e.message ?: "Unable to load conversation"
        } finally {
            if (initial) loading = false
        }
    }

    // Auto-hide keyboard and the message menu the instant the list scrolls
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            dismissKeyboard()
            actionTarget = null
        }
    }

    // Real-time SSE updates for this album (<100ms delivery for messages, reactions, deletions)
    LaunchedEffect(album.id, realtimeEvents) {
        val flow = realtimeEvents ?: return@LaunchedEffect
        flow.collect { evt ->
            if (evt.albumId != album.id) return@collect
            when (evt.type) {
                "comment_created" -> {
                    val created = evt.comment ?: return@collect
                    if (comments.none { it.id == created.id }) {
                        animatedCommentIds = animatedCommentIds + created.id
                        comments = comments.upsertComment(created)
                        onMarkRead(album.id)
                    }
                }
                "comment_updated" -> {
                    val updated = evt.comment ?: return@collect
                    comments = comments.map { if (it.id == updated.id) updated else it }
                }
                "comment_deleted" -> {
                    val cid = evt.commentId ?: return@collect
                    comments = comments.filterNot { it.id == cid }
                }
            }
        }
    }

    val latestSseConnected by rememberUpdatedState(sseConnected)
    LaunchedEffect(album.id) {
        refresh(initial = true)
        onMarkRead(album.id)
        while (isActive && !serverUnsupported) {
            delay(if (latestSseConnected) 20_000L else 3_000L)
            refresh(initial = false)
        }
    }

    LaunchedEffect(comments.lastOrNull()?.id) {
        if (comments.isNotEmpty()) {
            listState.animateScrollToItem(comments.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.surface)
            .imePadding(),
    ) {
        // Top app bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .statusBarsPadding()
                .height(60.dp)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (sseConnected) c.success else c.subtle),
                    )
                    Text(
                        text = "${if (sseConnected) "Live" else "Syncing…"} · ${comments.size} ${if (comments.size == 1) "message" else "messages"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (sseConnected) c.success else c.muted,
                    )
                }
            }
        }

        HorizontalDivider(color = c.border)

        if (serverUnsupported) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.warningSoft)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = c.warning, modifier = Modifier.size(18.dp))
                Text(
                    text = "Shared album comments require updating Piks Server with the Comments API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.ink,
                )
            }
        }

        // Messages list (tap anywhere outside the composer hides the keyboard)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(c.canvas)
                .onGloballyPositioned { messagesAreaCoords[0] = it }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissKeyboard() },
                ),
        ) {
            when {
                loading && comments.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = c.accent)
                    }
                }
                comments.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = c.subtle,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("No messages yet", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Start a conversation about \"${album.name}\" or comment on a specific photo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(comments.distinctBy { it.id }, key = { it.id }) { comment ->
                            val isMine = comment.userId == currentUserId
                            val canDelete = isMine || !album.isSharedWithMe
                            val parent = comment.parentId?.let { commentsById[it] }
                            val replyAuthor = comment.replyToDisplayName ?: parent?.displayName
                            val replySnippet = comment.replyToBody ?: parent?.body
                            val displayName = comment.displayName.ifBlank { comment.username.ifBlank { "Member" } }

                            val bubbleShape = if (isMine) myBubbleShape else otherBubbleShape
                            val primaryText = if (isMine) Color.White else c.ink
                            val secondaryText = if (isMine) Color.White.copy(alpha = 0.78f) else c.subtle
                            val innerCardBg = if (isMine) Color.White.copy(alpha = 0.16f) else c.surfaceSubtle
                            val innerCardBorder = if (isMine) Color.White.copy(alpha = 0.24f) else c.border

                            ChatBubblePopBox(
                                isMine = isMine,
                                animate = comment.id in animatedCommentIds,
                                // Smoothly fades out deleted messages and slides the rest into place
                                modifier = Modifier.animateItem(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    if (!isMine) {
                                        val avatarUrl = if (comment.hasAvatar) avatarUrlFor(comment.userId, comment.avatarUpdatedAt) else null
                                        Box(
                                            modifier = Modifier
                                                .padding(bottom = 2.dp)
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(c.accentSoft)
                                                .border(1.dp, c.borderStrong, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = FormatUtils.initials(displayName),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.accentInk,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            if (avatarUrl != null) {
                                                AsyncImage(
                                                    model = avatarUrl,
                                                    contentDescription = displayName,
                                                    imageLoader = imageLoader,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(6.dp))
                                    }

                                    Column(
                                        modifier = Modifier.widthIn(min = 120.dp, max = 300.dp),
                                        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        // Speech bubble with left/right curved tail (press & hold for reactions + menu)
                                        val bubbleCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
                                        val isActionTarget = actionTarget?.comment?.id == comment.id
                                        val pressScale by animateFloatAsState(
                                            targetValue = if (isActionTarget) 1.04f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                            label = "bubblePress",
                                        )
                                        Column(
                                            modifier = Modifier
                                                .onGloballyPositioned { bubbleCoords[0] = it }
                                                .graphicsLayer {
                                                    scaleX = pressScale
                                                    scaleY = pressScale
                                                    transformOrigin = TransformOrigin(if (isMine) 1f else 0f, 0.5f)
                                                }
                                                .clip(bubbleShape)
                                                .combinedClickable(
                                                    onClick = { dismissKeyboard() },
                                                    onLongClick = {
                                                        val area = messagesAreaCoords[0]
                                                        val bubble = bubbleCoords[0]
                                                        if (area != null && bubble != null && area.isAttached && bubble.isAttached) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            dismissKeyboard()
                                                            actionTarget = ChatActionTarget(
                                                                comment = comment,
                                                                isMine = isMine,
                                                                canDelete = canDelete,
                                                                bounds = area.localBoundingBoxOf(bubble, clipBounds = false),
                                                            )
                                                        }
                                                    },
                                                )
                                                .background(if (isMine) c.accent else c.surface)
                                                .then(
                                                    if (isMine) Modifier else Modifier.border(1.dp, c.border, bubbleShape),
                                                )
                                                .padding(
                                                    start = if (isMine) 12.dp else 19.dp,
                                                    end = if (isMine) 19.dp else 12.dp,
                                                    top = 8.dp,
                                                    bottom = 9.dp,
                                                ),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (!isMine) {
                                                    Text(
                                                        text = displayName,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = c.accent,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                }
                                                Text(
                                                    text = formatChatRelativeTime(comment.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = secondaryText,
                                                )
                                            }

                                            // Quoted reply block
                                            if (!replyAuthor.isNullOrBlank() && !replySnippet.isNullOrBlank()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(innerCardBg)
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(3.dp)
                                                            .height(28.dp)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(if (isMine) Color.White.copy(alpha = 0.85f) else c.accent),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = replyAuthor,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isMine) Color.White else c.accentInk,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                        )
                                                        Text(
                                                            text = replySnippet,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (isMine) Color.White.copy(alpha = 0.85f) else c.muted,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }

                                            // Inline photo thumbnail card for photo-linked comments
                                            if (!comment.mediaId.isNullOrBlank()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(innerCardBg)
                                                        .border(1.dp, innerCardBorder, RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            onDismiss()
                                                            onOpenMedia(album, comment.mediaId)
                                                        }
                                                        .padding(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(c.surfaceRaised),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (comment.mediaIsEncrypted && !vaultUnlocked) {
                                                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.warning, modifier = Modifier.size(18.dp))
                                                        } else {
                                                            AsyncImage(
                                                                model = PiksAlbumCoverRequest(comment.mediaId, comment.mediaIsEncrypted, vaultUnlocked, shareKeyVersion),
                                                                contentDescription = "Commented photo",
                                                                imageLoader = imageLoader,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        }
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Commented on a photo",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = primaryText,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                        Text(
                                                            text = "Tap to view",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isMine) Color.White.copy(alpha = 0.85f) else c.accent,
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Outlined.ChevronRight,
                                                        contentDescription = null,
                                                        tint = secondaryText,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }

                                            Text(
                                                text = comment.body,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = primaryText,
                                            )
                                        }

                                        // Reaction pills
                                        val activeReactions = comment.reactions.filter { it.count > 0 }
                                        if (activeReactions.isNotEmpty()) {
                                            FlowRow(
                                                modifier = Modifier.padding(
                                                    start = if (isMine) 0.dp else 8.dp,
                                                    end = if (isMine) 8.dp else 0.dp,
                                                ),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                activeReactions.forEach { rx ->
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (rx.reactedByMe) c.accentSoft else c.surface)
                                                            .border(
                                                                1.dp,
                                                                if (rx.reactedByMe) c.accent.copy(alpha = 0.45f) else c.border,
                                                                CircleShape,
                                                            )
                                                            .clickable {
                                                                scope.launch {
                                                                    runCatching { onToggleReaction(album.id, comment.id, rx.emoji) }
                                                                        .onSuccess { updated ->
                                                                            comments = comments.map { if (it.id == updated.id) updated else it }
                                                                        }
                                                                        .onFailure { errorMessage = it.message ?: "Reaction failed" }
                                                                }
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(rx.emoji, fontSize = 13.sp)
                                                        Text(
                                                            text = rx.count.toString(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (rx.reactedByMe) c.accentInk else c.muted,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Press & hold: emoji reactions with Reply / Copy / Delete menu below
            var shownTarget by remember { mutableStateOf<ChatActionTarget?>(null) }
            actionTarget?.let { shownTarget = it }
            // Top-level overload (not the enclosing ColumnScope one) so the overlay fills the messages area
            androidx.compose.animation.AnimatedVisibility(
                visible = actionTarget != null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(130)),
            ) {
                shownTarget?.let { target ->
                    ChatMessageActionsOverlay(
                        target = target,
                        onReact = { emoji ->
                            actionTarget = null
                            scope.launch {
                                runCatching { onToggleReaction(album.id, target.comment.id, emoji) }
                                    .onSuccess { updated -> comments = comments.upsertComment(updated) }
                                    .onFailure { errorMessage = it.message ?: "Reaction failed" }
                            }
                        },
                        onReply = {
                            actionTarget = null
                            replyingTo = target.comment
                            runCatching { composerFocus.requestFocus() }
                        },
                        onCopy = target.comment.body.takeIf { it.isNotBlank() }?.let { body ->
                            {
                                actionTarget = null
                                clipboard.setText(AnnotatedString(body))
                                // Android 13+ shows its own clipboard confirmation
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onShowToast("Message copied")
                            }
                        },
                        onDelete = if (target.canDelete) {
                            {
                                actionTarget = null
                                scope.launch {
                                    runCatching { onDeleteComment(album.id, target.comment.id) }
                                        .onSuccess { comments = comments.filterNot { it.id == target.comment.id } }
                                        .onFailure { errorMessage = it.message ?: "Delete failed" }
                                }
                            }
                        } else {
                            null
                        },
                        onDismiss = { actionTarget = null },
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank() && !serverUnsupported) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = c.danger,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }

        HorizontalDivider(color = c.border)

        // Composer Area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            replyingTo?.let { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = null, tint = c.accent, modifier = Modifier.size(15.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Replying to ${target.displayName.ifBlank { target.username }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accentInk,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = target.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cancel reply", tint = c.subtle, modifier = Modifier.size(15.dp))
                    }
                }
            }

            attachedMedia?.let { media ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceSubtle)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surfaceRaised),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (media.isEncrypted && !vaultUnlocked) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.warning, modifier = Modifier.size(16.dp))
                        } else {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(PiksImageRequest(item = media, fullSize = false, vaultUnlocked = vaultUnlocked, shareKeyVersion = shareKeyVersion))
                                    .size(120, 120)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = media.filename ?: "Attached photo",
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Commenting on this ${if (media.isVideo) "video" else "photo"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Will appear inline in the album conversation",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                    IconButton(onClick = { attachedMedia = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove photo", tint = c.subtle, modifier = Modifier.size(15.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            text = when {
                                replyingTo != null -> "Write a reply…"
                                attachedMedia != null -> "Comment on this photo…"
                                else -> "Message members…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.borderStrong,
                        focusedContainerColor = c.surfaceSubtle.copy(alpha = 0.65f),
                        unfocusedContainerColor = c.surfaceSubtle.copy(alpha = 0.65f),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(composerFocus),
                )
                val canSend = draftText.trim().isNotEmpty() && !sending && !serverUnsupported
                val sendScale by animateFloatAsState(
                    targetValue = if (sendPulse) 0.82f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "sendBtnScale",
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            scaleX = sendScale
                            scaleY = sendScale
                        }
                        .clip(CircleShape)
                        .background(if (canSend) c.accent else c.subtle.opacity(0.35f))
                        .clickable(enabled = canSend) {
                            val text = draftText.trim()
                            scope.launch {
                                sendPulse = true
                                launch {
                                    delay(140L)
                                    sendPulse = false
                                }
                                sending = true
                                errorMessage = null
                                try {
                                    val created = onPostComment(album.id, text, replyingTo?.id, attachedMedia?.id)
                                    animatedCommentIds = animatedCommentIds + created.id
                                    // The live stream may already have delivered this message before the POST returned
                                    comments = comments.upsertComment(created)
                                    draftText = ""
                                    replyingTo = null
                                    attachedMedia = null
                                } catch (e: ApiException) {
                                    if (e.status == 404) serverUnsupported = true else errorMessage = e.message
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: "Failed to send"
                                } finally {
                                    sending = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sending) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun Color.opacity(alpha: Float): Color = this.copy(alpha = alpha)

/** Replace an existing comment with the same id, or append it — never produces duplicate LazyColumn keys. */
private fun List<AlbumComment>.upsertComment(comment: AlbumComment): List<AlbumComment> {
    val idx = indexOfFirst { it.id == comment.id }
    return if (idx >= 0) toMutableList().also { it[idx] = comment } else this + comment
}

/** Message selected with press & hold; [bounds] are the bubble's bounds inside the messages area. */
private data class ChatActionTarget(
    val comment: AlbumComment,
    val isMine: Boolean,
    val canDelete: Boolean,
    val bounds: Rect,
)

/**
 * Dims the conversation except the pressed bubble and shows a quick-reaction bar with a
 * Reply / Copy / Delete menu below it, placed under the bubble (or above it when there is no room).
 */
@Composable
private fun ChatMessageActionsOverlay(
    target: ChatActionTarget,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val density = LocalDensity.current
    val cutoutPad = with(density) { 6.dp.toPx() }
    val cutoutRadius = with(density) { 20.dp.toPx() }
    val myReactions = remember(target.comment) {
        target.comment.reactions.filter { it.reactedByMe }.map { it.emoji }.toSet()
    }
    val appear = remember(target.comment.id) { Animatable(0f) }
    LaunchedEffect(target.comment.id) {
        appear.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .drawBehind {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(target.bounds.inflate(cutoutPad), CornerRadius(cutoutRadius)))
                }
                drawPath(path, Color.Black.copy(alpha = 0.42f))
            },
    ) {
        ChatActionPanelLayout(anchor = target.bounds, alignEnd = target.isMine) {
            Column(
                modifier = Modifier.graphicsLayer {
                    val p = appear.value
                    alpha = p.coerceIn(0f, 1f)
                    val s = 0.7f + 0.3f * p
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(if (target.isMine) 1f else 0f, 0f)
                },
                horizontalAlignment = if (target.isMine) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                        .background(c.surfaceRaised)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QUICK_CHAT_EMOJIS.forEachIndexed { index, emoji ->
                        ReactionPopButton(
                            emoji = emoji,
                            index = index,
                            selected = emoji in myReactions,
                            onClick = { onReact(emoji) },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .width(220.dp)
                        .shadow(12.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceRaised),
                ) {
                    ChatActionMenuRow("Reply", Icons.AutoMirrored.Outlined.Reply, c.ink, onReply)
                    if (onCopy != null) {
                        HorizontalDivider(color = c.border)
                        ChatActionMenuRow("Copy", Icons.Outlined.ContentCopy, c.ink, onCopy)
                    }
                    if (onDelete != null) {
                        HorizontalDivider(color = c.border)
                        ChatActionMenuRow("Delete", Icons.Outlined.DeleteOutline, c.danger, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatActionPanelLayout(
    anchor: Rect,
    alignEnd: Boolean,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val panel = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val margin = 12.dp.roundToPx()
        val gap = 12.dp.roundToPx()
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val below = anchor.bottom.roundToInt() + gap
        val above = anchor.top.roundToInt() - gap - panel.height
        val y = when {
            below + panel.height <= h - margin -> below
            above >= margin -> above
            else -> (h - margin - panel.height).coerceAtLeast(margin)
        }
        val rawX = if (alignEnd) anchor.right.roundToInt() - panel.width else anchor.left.roundToInt()
        val x = rawX.coerceIn(margin, (w - margin - panel.width).coerceAtLeast(margin))
        layout(w, h) { panel.place(x, y) }
    }
}

@Composable
private fun ReactionPopButton(
    emoji: String,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = PiksThemeColors.current
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(40L + index * 35L)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        modifier = Modifier
            .size(42.dp)
            .graphicsLayer {
                val p = pop.value
                scaleX = p
                scaleY = p
                alpha = p.coerceIn(0f, 1f)
            }
            .clip(CircleShape)
            .background(if (selected) c.accentSoft else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = 24.sp)
    }
}

@Composable
private fun ChatActionMenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint, modifier = Modifier.weight(1f))
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

private fun formatChatRelativeTime(iso: String): String {
    if (iso.isBlank()) return ""
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val diff = Duration.between(instant, Instant.now())
    val secs = diff.seconds.coerceAtLeast(0L)
    return when {
        secs < 60L -> "now"
        secs < 3600L -> "${secs / 60L}m"
        secs < 86400L -> "${secs / 3600L}h"
        else -> "${secs / 86400L}d"
    }
}
