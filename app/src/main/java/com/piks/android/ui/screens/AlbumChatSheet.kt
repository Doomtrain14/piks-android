package com.piks.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.piks.android.data.api.AlbumChatReceipt
import com.piks.android.data.api.AlbumCommentsResponse
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.piks.android.ui.components.PiksHeaderHeight
import com.piks.android.ui.components.piksTopBarPadding
import com.piks.android.ui.components.rememberSystemAnimationsDisabled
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
    onLoadComments: suspend (albumId: String) -> AlbumCommentsResponse,
    cachedConversation: AlbumCommentsResponse? = null,
    /** True once the page has finished sliding in; messages pop in only after that. */
    pageSettled: Boolean = true,
    onPostComment: suspend (albumId: String, body: String, parentId: String?, mediaId: String?) -> AlbumComment,
    onDeleteComment: suspend (albumId: String, commentId: String) -> Unit,
    onToggleReaction: suspend (albumId: String, commentId: String, emoji: String) -> AlbumComment,
    realtimeEvents: SharedFlow<RealtimeServerEvent>? = null,
    sseConnected: Boolean = false,
    onMarkRead: (albumId: String) -> Unit,
    onOpenMedia: (album: AlbumSummary, mediaId: String) -> Unit,
    onShowToast: (String) -> Unit = {},
    onTyping: (albumId: String, typing: Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    // Start at the newest message without scrolling: an out-of-range index is clamped to the last item
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = Int.MAX_VALUE / 2)
    val composerFocus = remember { FocusRequester() }
    val rootCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Messages only count as seen while this page is actually on screen
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val latestResumed by rememberUpdatedState(isResumed)
    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    var comments by remember(album.id) { mutableStateOf(cachedConversation?.comments.orEmpty()) }
    var initialLoadDone by remember(album.id) { mutableStateOf(false) }
    var animatedCommentIds by remember(album.id) { mutableStateOf<Set<String>>(emptySet()) }
    var sendPulse by remember { mutableStateOf(false) }
    var loading by remember(album.id) { mutableStateOf(comments.isEmpty()) }
    var sending by remember { mutableStateOf(false) }
    var serverUnsupported by remember(album.id) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var draftText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<AlbumComment?>(null) }
    var attachedMedia by remember(album.id, initialMedia?.id) { mutableStateOf(initialMedia) }
    var actionTarget by remember { mutableStateOf<ChatActionTarget?>(null) }
    var lastActionId by remember { mutableStateOf<String?>(null) }
    var receipts by remember(album.id) {
        mutableStateOf(
            cachedConversation?.receipts.orEmpty().filter { it.userId != currentUserId }.associateBy { it.userId },
        )
    }
    var typingPeers by remember(album.id) { mutableStateOf<Map<String, TypingPeer>>(emptyMap()) }
    val dimProgress by animateFloatAsState(
        targetValue = if (actionTarget != null) 1f else 0f,
        animationSpec = tween(180),
        label = "chatDim",
    )
    val dimOverlay = Modifier.drawWithContent {
        drawContent()
        if (dimProgress > 0f) drawRect(Color.Black.copy(alpha = CHAT_DIM_ALPHA * dimProgress))
    }
    BackHandler {
        if (actionTarget != null) actionTarget = null else onDismiss()
    }

    // Close the press-and-hold menu if its message disappears (deleted elsewhere)
    LaunchedEffect(comments) {
        val target = actionTarget ?: return@LaunchedEffect
        if (comments.none { it.id == target.comment.id }) actionTarget = null
    }

    val commentsById = remember(comments) { comments.associateBy { it.id } }
    val displayComments = remember(comments) { comments.distinctBy { it.id } }
    val lastMineId = remember(displayComments, currentUserId) {
        displayComments.lastOrNull { it.userId == currentUserId }?.id
    }

    // Delivery state of my messages from the other members' receipts (hidden on servers without receipts)
    fun deliveryStatus(comment: AlbumComment): ChatDeliveryStatus? {
        if (comment.userId != currentUserId || receipts.isEmpty()) return null
        return when {
            receipts.values.any { (it.readAt ?: "") >= comment.createdAt } -> ChatDeliveryStatus.SEEN
            receipts.values.any { (it.deliveredAt ?: "") >= comment.createdAt } -> ChatDeliveryStatus.DELIVERED
            else -> ChatDeliveryStatus.SENT
        }
    }

    fun seenCaption(comment: AlbumComment): String? {
        return when (deliveryStatus(comment) ?: return null) {
            ChatDeliveryStatus.SEEN -> {
                val seenBy = receipts.values.filter { (it.readAt ?: "") >= comment.createdAt }
                when {
                    seenBy.size == receipts.size && receipts.size == 1 -> "Seen"
                    seenBy.size == receipts.size -> "Seen by everyone"
                    else -> "Seen by " + seenBy.joinToString(", ") { it.displayName.substringBefore(' ') }
                }
            }
            ChatDeliveryStatus.DELIVERED -> "Delivered"
            ChatDeliveryStatus.SENT -> "Sent"
        }
    }
    val myBubbleShape = rememberChatBubbleShape(isMine = true)
    val otherBubbleShape = rememberChatBubbleShape(isMine = false)

    suspend fun refresh(initial: Boolean) {
        if (initial) loading = true
        try {
            val response = onLoadComments(album.id)
            val fetched = response.comments
            receipts = response.receipts.filter { it.userId != currentUserId }.associateBy { it.userId }
            if (initialLoadDone) {
                val existingIds = comments.map { it.id }.toSet()
                val newlyArrived = fetched.filter { it.id !in existingIds }
                if (newlyArrived.isNotEmpty()) {
                    animatedCommentIds = animatedCommentIds + newlyArrived.map { it.id }
                    if (latestResumed) onMarkRead(album.id)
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

    // One reaction per member: picking a different emoji first removes the previous one
    suspend fun reactExclusively(commentId: String, emoji: String): AlbumComment {
        val current = comments.firstOrNull { it.id == commentId }
        val previous = current?.reactions?.firstOrNull { it.reactedByMe && it.emoji != emoji }?.emoji
        if (previous != null) onToggleReaction(album.id, commentId, previous)
        return onToggleReaction(album.id, commentId, emoji)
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
                    typingPeers = typingPeers - created.userId
                    if (comments.none { it.id == created.id }) {
                        animatedCommentIds = animatedCommentIds + created.id
                        comments = comments.upsertComment(created)
                        if (latestResumed && created.userId != currentUserId) onMarkRead(album.id)
                    }
                }
                "typing" -> {
                    val uid = evt.userId ?: return@collect
                    if (uid == currentUserId) return@collect
                    typingPeers = if (evt.typing != false) {
                        typingPeers + (uid to TypingPeer(evt.displayName ?: "Someone", System.currentTimeMillis() + 6_000L))
                    } else {
                        typingPeers - uid
                    }
                }
                "chat_receipt" -> {
                    val receipt = evt.receipt ?: return@collect
                    if (receipt.userId != currentUserId) receipts = receipts + (receipt.userId to receipt)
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

    // Drop typing indicators that stopped refreshing (sender closed the app, lost connection…)
    LaunchedEffect(typingPeers.isNotEmpty()) {
        while (typingPeers.isNotEmpty()) {
            delay(1_000L)
            val now = System.currentTimeMillis()
            typingPeers = typingPeers.filterValues { it.expiresAtMs > now }
        }
    }

    // Tell others we're typing: refresh every few seconds while typing, stop after 5 s idle or when cleared
    var typingAnnounced by remember { mutableStateOf(false) }
    var lastTypingSentAt by remember { mutableStateOf(0L) }
    LaunchedEffect(draftText, serverUnsupported) {
        if (serverUnsupported) return@LaunchedEffect
        if (draftText.isNotBlank()) {
            val now = System.currentTimeMillis()
            if (!typingAnnounced || now - lastTypingSentAt > 3_500L) {
                onTyping(album.id, true)
                lastTypingSentAt = now
                typingAnnounced = true
            }
            delay(5_000L)
            onTyping(album.id, false)
            typingAnnounced = false
        } else if (typingAnnounced) {
            onTyping(album.id, false)
            typingAnnounced = false
        }
    }
    val latestTypingAnnounced by rememberUpdatedState(typingAnnounced)
    DisposableEffect(album.id) {
        onDispose { if (latestTypingAnnounced) onTyping(album.id, false) }
    }

    val latestSseConnected by rememberUpdatedState(sseConnected)
    LaunchedEffect(album.id) {
        refresh(initial = true)
        if (latestResumed) onMarkRead(album.id)
        while (isActive && !serverUnsupported) {
            delay(if (latestSseConnected) 20_000L else 3_000L)
            if (latestResumed) refresh(initial = false)
        }
    }

    // Returning to the app with the conversation open: catch up and mark it seen
    LaunchedEffect(isResumed) {
        if (isResumed && initialLoadDone) {
            refresh(initial = false)
            onMarkRead(album.id)
        }
    }

    // First message of each day gets a date break above it
    val dayBreaks = remember(displayComments) {
        val out = HashMap<String, String>()
        var previous: LocalDate? = null
        for (cm in displayComments) {
            val day = chatDay(cm.createdAt)
            if (day != null && day != previous) {
                out[cm.id] = chatDayLabel(day)
                previous = day
            }
        }
        out
    }
    val listItemCount = displayComments.size + dayBreaks.size + if (typingPeers.isNotEmpty()) 1 else 0
    // Follow new messages; the first load already starts at the bottom (no visible scroll while the page slides in)
    var followedTailId by remember(album.id) { mutableStateOf(displayComments.lastOrNull()?.id) }
    LaunchedEffect(displayComments.lastOrNull()?.id) {
        val tail = displayComments.lastOrNull()?.id
        if (tail != null && followedTailId != null && tail != followedTailId && listItemCount > 0) {
            listState.animateScrollToItem(listItemCount - 1)
        }
        followedTailId = tail
    }
    LaunchedEffect(typingPeers.isNotEmpty()) {
        if (typingPeers.isNotEmpty() && listItemCount > 0) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisible >= listItemCount - 3) listState.animateScrollToItem(listItemCount - 1)
        }
    }
    val typingLabel = typingLabel(typingPeers.values.map { it.name })

    // Entrance: the empty page slides in first, then the bubbles grow in newest-first like the photo grid
    var entranceStarted by remember(album.id) { mutableStateOf(false) }
    var entranceSettled by remember(album.id) { mutableStateOf(false) }
    // The slide spring reports "settled" only once within 1px; don't wait past the point it looks done
    var slideLooksDone by remember(album.id) { mutableStateOf(false) }
    LaunchedEffect(album.id) {
        delay(CHAT_ENTRANCE_MAX_WAIT_MS)
        slideLooksDone = true
    }
    LaunchedEffect(pageSettled, slideLooksDone, loading, comments.isNotEmpty()) {
        // Cached messages pop in right away; otherwise wait for the first load
        if ((pageSettled || slideLooksDone) && (!loading || comments.isNotEmpty())) entranceStarted = true
    }
    LaunchedEffect(entranceStarted) {
        if (entranceStarted) {
            delay(CHAT_ENTRANCE_SETTLE_MS)
            entranceSettled = true
        }
    }
    val entranceOrder = remember(displayComments) {
        displayComments.withIndex().associate { (index, cm) -> cm.id to displayComments.lastIndex - index }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords[0] = it },
    ) {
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
                .then(dimOverlay)
                .background(c.surface)
                .piksTopBarPadding()
                // Same height as the app's top bar and sidebar header so the divider lines meet on tablets
                .height(PiksHeaderHeight)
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
                    if (typingLabel != null) {
                        Text(
                            text = typingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissKeyboard() },
                ),
        ) {
            // Dims the chat background under the bubbles while a message is pressed
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = dimProgress }
                    .background(Color.Black.copy(alpha = CHAT_DIM_ALPHA)),
            )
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
                        // Short conversations sit just above the composer, like other messaging apps
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        displayComments.forEach { comment ->
                            dayBreaks[comment.id]?.let { label ->
                                item(key = "day-${comment.id}", contentType = "day") {
                                    ChatDateBreak(
                                        label = label,
                                        modifier = Modifier
                                            .animateItem()
                                            .chatEntrance(
                                                key = "day-${comment.id}",
                                                order = entranceOrder[comment.id] ?: 0,
                                                started = entranceStarted,
                                                settled = entranceSettled,
                                                origin = TransformOrigin.Center,
                                            )
                                            .graphicsLayer { alpha = 1f - CHAT_ITEM_FADE * dimProgress },
                                    )
                                }
                            }
                            item(key = comment.id, contentType = "message") {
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
                                    modifier = Modifier
                                        .animateItem(fadeInSpec = null)
                                        .chatEntrance(
                                            key = comment.id,
                                            order = entranceOrder[comment.id] ?: 0,
                                            started = entranceStarted,
                                            settled = entranceSettled,
                                            // Grows out of the bubble's tail corner
                                            origin = TransformOrigin(if (isMine) 1f else 0f, 1f),
                                        )
                                        .graphicsLayer {
                                            alpha = if (comment.id == lastActionId) 1f else 1f - CHAT_ITEM_FADE * dimProgress
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        if (!isMine) {
                                            val avatarUrl = if (comment.hasAvatar) avatarUrlFor(comment.userId, comment.avatarUpdatedAt) else null
                                            ChatAvatar(name = displayName, avatarUrl = avatarUrl, imageLoader = imageLoader)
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
                                                            val area = rootCoords[0]
                                                            val bubble = bubbleCoords[0]
                                                            if (area != null && bubble != null && area.isAttached && bubble.isAttached) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                dismissKeyboard()
                                                                lastActionId = comment.id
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
                                                    deliveryStatus(comment)?.let { status ->
                                                        Spacer(Modifier.width(4.dp))
                                                        Icon(
                                                            imageVector = if (status == ChatDeliveryStatus.SENT) Icons.Outlined.Done else Icons.Outlined.DoneAll,
                                                            contentDescription = status.label,
                                                            tint = if (status == ChatDeliveryStatus.SEEN) Color.White else Color.White.copy(alpha = 0.6f),
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                    }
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
                                                                        runCatching { reactExclusively(comment.id, rx.emoji) }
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

                                            if (comment.id == lastMineId) {
                                                seenCaption(comment)?.let { caption ->
                                                    Text(
                                                        text = caption,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = c.subtle,
                                                        modifier = Modifier.padding(end = 8.dp),
                                                    )
                                                }
                                            }
                                        }

                                        if (isMine) {
                                            Spacer(Modifier.width(6.dp))
                                            ChatAvatar(
                                                name = displayName,
                                                avatarUrl = if (comment.hasAvatar) avatarUrlFor(comment.userId, comment.avatarUpdatedAt) else null,
                                                imageLoader = imageLoader,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (typingPeers.isNotEmpty()) {
                            item(key = "typing", contentType = "typing") {
                                TypingIndicatorRow(
                                    label = typingLabel.orEmpty(),
                                    modifier = Modifier
                                        .animateItem(fadeInSpec = null)
                                        .chatEntrance(
                                            key = "typing",
                                            order = 0,
                                            started = entranceStarted,
                                            settled = entranceSettled,
                                            origin = TransformOrigin(0f, 1f),
                                        )
                                        .graphicsLayer { alpha = 1f - CHAT_ITEM_FADE * dimProgress },
                                )
                            }
                        }
                    }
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
                .then(dimOverlay)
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

        // Press & hold: emoji reactions with Reply / Copy / Delete menu below
        var shownTarget by remember { mutableStateOf<ChatActionTarget?>(null) }
        actionTarget?.let { shownTarget = it }
        AnimatedVisibility(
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
                            runCatching { reactExclusively(target.comment.id, emoji) }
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
 * Shows a quick-reaction bar for the pressed bubble (the chat dims everything else) with a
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
    val myReactions = remember(target.comment) {
        target.comment.reactions.filter { it.reactedByMe }.map { it.emoji }.toSet()
    }
    val appear = remember(target.comment.id) { Animatable(0f) }
    LaunchedEffect(target.comment.id) {
        appear.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
    }

    // The dimming itself is drawn by the chat (background + other messages); this layer only catches taps
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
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

private const val CHAT_DIM_ALPHA = 0.6f
private const val CHAT_ITEM_FADE = 0.78f

/** Member photo beside a message (initials until the photo loads or when there is none). */
@Composable
private fun ChatAvatar(name: String, avatarUrl: String?, imageLoader: ImageLoader) {
    val c = PiksThemeColors.current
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
            text = FormatUtils.initials(name),
            style = MaterialTheme.typography.labelSmall,
            color = c.accentInk,
            fontWeight = FontWeight.Bold,
        )
        if (avatarUrl != null) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Entrance pop matches the photo grid: 0.62 → 1 spring with a short wave stagger (newest first). */
private const val CHAT_ENTRANCE_SCALE = 0.62f
private const val CHAT_ENTRANCE_STAGGER_MS = 30L
private const val CHAT_ENTRANCE_STAGGER_LIMIT = 14
/** After this, rows composed later (scrolling back, new messages) are shown without the entrance. */
private const val CHAT_ENTRANCE_SETTLE_MS = 1_000L
/** Upper bound on waiting for the page slide before the bubbles start popping in. */
private const val CHAT_ENTRANCE_MAX_WAIT_MS = 340L

/**
 * Hides a chat row until the entrance starts, then grows it in after its stagger slot.
 * Rows beyond the stagger window (off screen) appear without animation.
 */
@Composable
private fun Modifier.chatEntrance(
    key: Any,
    order: Int,
    started: Boolean,
    settled: Boolean,
    origin: TransformOrigin,
): Modifier {
    if (rememberSystemAnimationsDisabled()) return this
    val scale = remember(key) { Animatable(if (settled) 1f else CHAT_ENTRANCE_SCALE) }
    val alpha = remember(key) { Animatable(if (settled) 1f else 0f) }
    LaunchedEffect(key, started) {
        if (!started || alpha.value >= 1f) return@LaunchedEffect
        if (order >= CHAT_ENTRANCE_STAGGER_LIMIT) {
            scale.snapTo(1f)
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (order > 0) delay(order * CHAT_ENTRANCE_STAGGER_MS)
        launch { alpha.animateTo(1f, tween(durationMillis = 220)) }
        scale.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 340f))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
        transformOrigin = origin
    }
}

private enum class ChatDeliveryStatus(val label: String) {
    SENT("Sent"),
    DELIVERED("Delivered"),
    SEEN("Seen"),
}

private data class TypingPeer(val name: String, val expiresAtMs: Long)

private fun chatDay(iso: String): LocalDate? = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
}.getOrNull()

private fun chatDayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when {
        day == today -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.isAfter(today.minusDays(7)) -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        day.year == today.year -> day.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        else -> day.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
    }
}

private fun typingLabel(names: List<String>): String? {
    val first = names.map { it.substringBefore(' ').ifBlank { it } }
    return when (first.size) {
        0 -> null
        1 -> "${first[0]} is typing…"
        2 -> "${first[0]} and ${first[1]} are typing…"
        else -> "${first.size} people are typing…"
    }
}

@Composable
private fun ChatDateBreak(label: String, modifier: Modifier = Modifier) {
    val c = PiksThemeColors.current
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.muted,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(c.surface)
                .border(1.dp, c.border, CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/** "Alice is typing…" with three bouncing dots in an incoming-style bubble. */
@Composable
private fun TypingIndicatorRow(label: String, modifier: Modifier = Modifier) {
    val c = PiksThemeColors.current
    val transition = rememberInfiniteTransition(label = "typingDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing)),
        label = "typingPhase",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { i ->
                // Each dot rises in turn
                val local = ((phase - i * 0.18f) % 1f + 1f) % 1f
                val lift = if (local < 0.4f) sin(local / 0.4f * PI).toFloat() else 0f
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .graphicsLayer {
                            translationY = -lift * 5.dp.toPx()
                            alpha = 0.45f + 0.55f * lift
                        }
                        .clip(CircleShape)
                        .background(c.muted),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
