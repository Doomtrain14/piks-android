package com.piks.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.piks.android.media.PiksAlbumCoverRequest
import com.piks.android.media.PiksImageRequest
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

private val QUICK_CHAT_EMOJIS = listOf("❤️", "😂", "👍", "🔥", "😮", "🎉")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    onMarkRead: (albumId: String) -> Unit,
    onOpenMedia: (album: AlbumSummary, mediaId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var comments by remember(album.id) { mutableStateOf<List<AlbumComment>>(emptyList()) }
    var loading by remember(album.id) { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var serverUnsupported by remember(album.id) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var draftText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<AlbumComment?>(null) }
    var attachedMedia by remember(album.id, initialMedia?.id) { mutableStateOf(initialMedia) }
    var reactionPickerTargetId by remember { mutableStateOf<String?>(null) }

    val commentsById = remember(comments) { comments.associateBy { it.id } }

    suspend fun refresh(initial: Boolean) {
        if (initial) loading = true
        try {
            comments = onLoadComments(album.id)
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

    LaunchedEffect(album.id) {
        refresh(initial = true)
        onMarkRead(album.id)
        while (isActive && !serverUnsupported) {
            delay(8_000L)
            refresh(initial = false)
        }
    }

    LaunchedEffect(comments.size) {
        if (comments.isNotEmpty()) {
            listState.animateScrollToItem(comments.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 640.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${album.name} · Chat",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${comments.size} ${if (comments.size == 1) "message" else "messages"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = c.accent)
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

            // Messages list
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(c.canvas),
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
                            items(comments, key = { it.id }) { comment ->
                                val isMine = comment.userId == currentUserId
                                val canDelete = isMine || !album.isSharedWithMe
                                val parent = comment.parentId?.let { commentsById[it] }
                                val replyAuthor = comment.replyToDisplayName ?: parent?.displayName
                                val replySnippet = comment.replyToBody ?: parent?.body
                                val displayName = comment.displayName.ifBlank { comment.username.ifBlank { "Member" } }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.surface)
                                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        // Author Avatar
                                        val avatarUrl = if (comment.hasAvatar) avatarUrlFor(comment.userId, comment.avatarUpdatedAt) else null
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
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

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (isMine) c.accent else c.ink,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = formatChatRelativeTime(comment.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.subtle,
                                                )
                                                Spacer(Modifier.weight(1f))
                                                IconButton(
                                                    onClick = {
                                                        reactionPickerTargetId = if (reactionPickerTargetId == comment.id) null else comment.id
                                                    },
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.SentimentSatisfiedAlt,
                                                        contentDescription = "React",
                                                        tint = c.muted,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { replyingTo = comment },
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                                                        contentDescription = "Reply",
                                                        tint = c.muted,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                                if (canDelete) {
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch {
                                                                runCatching { onDeleteComment(album.id, comment.id) }
                                                                    .onSuccess { comments = comments.filterNot { it.id == comment.id } }
                                                                    .onFailure { errorMessage = it.message ?: "Delete failed" }
                                                            }
                                                        },
                                                        modifier = Modifier.size(26.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.DeleteOutline,
                                                            contentDescription = "Delete message",
                                                            tint = c.danger.copy(alpha = 0.85f),
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            // Quoted reply block
                                            if (!replyAuthor.isNullOrBlank() && !replySnippet.isNullOrBlank()) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(c.surfaceSubtle)
                                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(3.dp)
                                                            .height(28.dp)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(c.accent),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = replyAuthor,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = c.accentInk,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                        )
                                                        Text(
                                                            text = replySnippet,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = c.muted,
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
                                                        .background(c.surfaceSubtle)
                                                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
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
                                                            .size(46.dp)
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
                                                            color = c.ink,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                        Text(
                                                            text = "Tap to view in Lightbox",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = c.accent,
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Outlined.ChevronRight,
                                                        contentDescription = null,
                                                        tint = c.subtle,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }

                                            Text(
                                                text = comment.body,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = c.ink,
                                            )

                                            // Quick emoji picker bar
                                            if (reactionPickerTargetId == comment.id) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(c.surfaceSubtle)
                                                        .border(1.dp, c.border, CircleShape)
                                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    QUICK_CHAT_EMOJIS.forEach { emoji ->
                                                        Text(
                                                            text = emoji,
                                                            fontSize = 18.sp,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    reactionPickerTargetId = null
                                                                    scope.launch {
                                                                        runCatching { onToggleReaction(album.id, comment.id, emoji) }
                                                                            .onSuccess { updated ->
                                                                                comments = comments.map { if (it.id == updated.id) updated else it }
                                                                            }
                                                                            .onFailure { errorMessage = it.message ?: "Reaction failed" }
                                                                    }
                                                                }
                                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            // Reaction pills
                                            val activeReactions = comment.reactions.filter { it.count > 0 }
                                            if (activeReactions.isNotEmpty()) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    activeReactions.forEach { rx ->
                                                        Row(
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(if (rx.reactedByMe) c.accentSoft else c.surfaceSubtle)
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
                        modifier = Modifier.weight(1f),
                    )
                    val canSend = draftText.trim().isNotEmpty() && !sending && !serverUnsupported
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (canSend) c.accent else c.subtle.opacity(0.35f))
                            .clickable(enabled = canSend) {
                                val text = draftText.trim()
                                scope.launch {
                                    sending = true
                                    errorMessage = null
                                    try {
                                        val created = onPostComment(album.id, text, replyingTo?.id, attachedMedia?.id)
                                        comments = comments + created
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
}

private fun Color.opacity(alpha: Float): Color = this.copy(alpha = alpha)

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
