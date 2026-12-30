package com.piks.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.data.api.AlbumPublicLink
import com.piks.android.data.api.AlbumShareDetails
import com.piks.android.data.api.AlbumShareRecipient
import com.piks.android.data.api.AlbumSummary
import com.piks.android.data.api.ShareableUser
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareAlbumSheet(
    album: AlbumSummary,
    vaultUnlocked: Boolean = false,
    requireEncryption: Boolean = true,
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, avatarUpdatedAt: String?) -> String? = { _, _ -> null },
    onSearchUsers: suspend (String) -> List<ShareableUser>,
    onLoadShares: suspend (String) -> AlbumShareDetails,
    onSyncOrRotateKey: suspend (albumId: String, rotate: Boolean) -> Pair<ByteArray, AlbumShareDetails>?,
    onUpsertUserShare: suspend (
        albumId: String,
        user: ShareableUser,
        canUpload: Boolean,
        allowDownload: Boolean,
        includeEncrypted: Boolean,
    ) -> AlbumShareDetails?,
    onUpdateUserShare: suspend (
        albumId: String,
        targetUserId: String,
        displayName: String,
        sharePublicKeyB64: String?,
        canUpload: Boolean?,
        allowDownload: Boolean?,
        includeEncrypted: Boolean?,
        syncKeyOnly: Boolean,
    ) -> AlbumShareDetails?,
    onRemoveUserShare: suspend (albumId: String, targetUserId: String, displayName: String) -> AlbumShareDetails,
    onCreatePublicLink: suspend (
        albumId: String,
        label: String?,
        password: String?,
        expiresAt: String?,
        allowDownload: Boolean,
        includeEncrypted: Boolean,
    ) -> Pair<String, AlbumShareDetails>?,
    onBuildPublicLinkUrl: suspend (albumId: String, link: AlbumPublicLink) -> String?,
    onDeletePublicLink: suspend (albumId: String, linkId: String) -> AlbumShareDetails,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var tab by remember { mutableStateOf("people") }
    var details by remember(album.id) { mutableStateOf<AlbumShareDetails?>(null) }
    var loading by remember(album.id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var confirmRotate by remember { mutableStateOf(false) }
    var showEncHint by remember { mutableStateOf(false) }

    // People state
    var query by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<ShareableUser>>(emptyList()) }
    var newCanUpload by remember { mutableStateOf(false) }
    var newAllowDownload by remember { mutableStateOf(true) }
    var newIncludeEncrypted by remember(requireEncryption) { mutableStateOf(requireEncryption) }

    // Public link state
    var linkLabel by remember { mutableStateOf("") }
    var linkPassword by remember { mutableStateOf("") }
    var linkExpiry by remember { mutableStateOf("never") }
    var linkAllowDownload by remember { mutableStateOf(true) }
    var linkIncludeEncrypted by remember(requireEncryption) { mutableStateOf(requireEncryption) }
    var copiedLinkId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(album.id, vaultUnlocked) {
        loading = true
        runCatching { onLoadShares(album.id) }
            .onSuccess { loaded ->
                details = loaded
                if (vaultUnlocked) {
                    val hasPendingRecip = loaded.recipients.any {
                        it.includeEncrypted && !it.hasWrappedAsk && !it.sharePublicKeyB64.isNullOrBlank()
                    }
                    val hasEncShare = loaded.recipients.any { it.includeEncrypted } ||
                        loaded.publicLinks.any { it.includeEncrypted }
                    val hasPendingItems = hasEncShare && loaded.encryptedItemCount > loaded.wrappedItemCount
                    if (hasPendingRecip || hasPendingItems) {
                        runCatching { onSyncOrRotateKey(album.id, false) }
                            .onSuccess { synced ->
                                if (synced != null) {
                                    synced.first.fill(0)
                                    details = synced.second
                                }
                            }
                    }
                }
            }
            .onFailure { onShowToast(it.message ?: "Failed to load share settings") }
        loading = false
    }

    LaunchedEffect(album.id, tab, query) {
        if (tab != "people") return@LaunchedEffect
        delay(150L)
        runCatching { onSearchUsers(query) }
            .onSuccess { candidates = it }
            .onFailure { candidates = emptyList() }
    }

    fun copyToClipboard(url: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, url))
    }

    fun shareViaAndroidSheet(url: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
        }
        context.startActivity(Intent.createChooser(intent, "Share album link"))
    }

    val existingIds = remember(details) { details?.recipients?.map { it.userId }?.toSet().orEmpty() }
    val filteredCandidates = remember(candidates, existingIds) { candidates.filterNot { it.id in existingIds } }
    val encCount = details?.encryptedItemCount ?: 0
    val wrappedCount = details?.wrappedItemCount ?: 0
    val askVersion = details?.askVersion ?: 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share \"${album.name}\"",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Share with server users or create a public link",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = c.accent)
                }
            }

            // Compact encrypted key status bar with collapsible info hint
            if (encCount > 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceSubtle)
                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (askVersion > 0) {
                                    "Key v$askVersion · $wrappedCount/$encCount synced"
                                } else {
                                    "$encCount encrypted ${if (encCount == 1) "item" else "items"} (private)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { showEncHint = !showEncHint },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = "Encrypted sharing info",
                                    tint = if (showEncHint) c.accent else c.subtle,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (askVersion > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (encCount > wrappedCount) {
                                    PiksSecondaryButton(
                                        text = "Sync ${encCount - wrappedCount}",
                                        enabled = !busy,
                                        onClick = {
                                            scope.launch {
                                                busy = true
                                                runCatching { onSyncOrRotateKey(album.id, false) }
                                                    .onSuccess { pair ->
                                                        if (pair != null) {
                                                            pair.first.fill(0)
                                                            details = pair.second
                                                            onShowToast("Encrypted album keys synced")
                                                        }
                                                    }
                                                    .onFailure { onShowToast(it.message ?: "Failed to sync") }
                                                busy = false
                                            }
                                        },
                                    )
                                }
                                TextButton(
                                    enabled = !busy,
                                    onClick = { confirmRotate = true },
                                ) {
                                    Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Rotate key", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    if (showEncHint) {
                        HorizontalDivider(color = c.border)
                        Text(
                            text = "Encrypted items stay private by default. When enabled for a person or link, only this album's item keys are wrapped with a client-side Album Share Key — the server never sees your Vault key or plaintext.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
            }

            // Icon + label segmented tabs (matching Web ShareAlbumModal)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceSubtle)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    Triple("people", "Server users (${details?.recipients?.size ?: 0})", Icons.Outlined.People),
                    Triple("public", "Public links (${details?.publicLinks?.size ?: 0})", Icons.Outlined.Public),
                ).forEach { (key, label, icon) ->
                    val active = tab == key
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) c.surface else Color.Transparent)
                            .clickable { tab = key }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (active) c.ink else c.muted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) c.ink else c.muted,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (loading && details == null) {
                Text(
                    text = "Loading share settings…",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else if (tab == "people") {
                // Search bar
                PiksTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "Search server users",
                    placeholder = "Type a name or @username…",
                )

                // Default permission toggles for newly added users
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CompactCheckChip(
                        label = "Allow upload",
                        checked = newCanUpload,
                        onToggle = { newCanUpload = !newCanUpload },
                    )
                    CompactCheckChip(
                        label = "Downloads",
                        checked = newAllowDownload,
                        onToggle = { newAllowDownload = !newAllowDownload },
                    )
                    if (encCount > 0) {
                        if (requireEncryption) {
                            CompactCheckChip(
                                label = "Encrypted included",
                                checked = true,
                                onToggle = {},
                            )
                        } else {
                            CompactCheckChip(
                                label = "Include encrypted",
                                checked = newIncludeEncrypted,
                                onToggle = { newIncludeEncrypted = !newIncludeEncrypted },
                            )
                        }
                    }
                }

                // Candidate results
                if (filteredCandidates.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        filteredCandidates.forEachIndexed { idx, user ->
                            if (idx > 0) HorizontalDivider(color = c.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ShareUserAvatar(
                                    displayName = user.displayName.ifBlank { user.username },
                                    avatarUrl = if (user.hasAvatar) avatarUrlFor(user.id, user.avatarUpdatedAt) else null,
                                    imageLoader = imageLoader,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "@${user.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (encCount > 0) {
                                            val e2eeReady = !user.sharePublicKeyB64.isNullOrBlank()
                                            Text(
                                                text = if (e2eeReady) "· E2EE ready" else "· Standard only",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (e2eeReady) c.success else c.subtle,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                PiksSecondaryButton(
                                    text = "Add",
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            runCatching {
                                                onUpsertUserShare(
                                                    album.id,
                                                    user,
                                                    newCanUpload,
                                                    newAllowDownload,
                                                    requireEncryption || newIncludeEncrypted,
                                                )
                                            }.onSuccess { updated ->
                                                if (updated != null) details = updated
                                            }.onFailure {
                                                onShowToast(it.message ?: "Failed to share")
                                            }
                                            busy = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (query.isNotBlank()) "No matching shareable users found."
                        else "No additional shareable users available on this server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }

                // Current recipients list
                Text(
                    text = "SHARED WITH (${details?.recipients?.size ?: 0})",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                )

                val recipients = details?.recipients.orEmpty()
                if (recipients.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Not shared with any server users yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                } else {
                    recipients.forEach { recipient ->
                        RecipientRowCard(
                            recipient = recipient,
                            avatarUrl = if (recipient.hasAvatar) avatarUrlFor(recipient.userId, recipient.avatarUpdatedAt) else null,
                            imageLoader = imageLoader,
                            hasEncryptedItems = encCount > 0,
                            busy = busy,
                            onToggleUpload = {
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        onUpdateUserShare(
                                            album.id,
                                            recipient.userId,
                                            recipient.displayName,
                                            recipient.sharePublicKeyB64,
                                            !recipient.canUpload,
                                            null,
                                            null,
                                            false,
                                        )
                                    }.onSuccess { if (it != null) details = it }
                                        .onFailure { onShowToast(it.message ?: "Failed to update") }
                                    busy = false
                                }
                            },
                            onToggleDownload = {
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        onUpdateUserShare(
                                            album.id,
                                            recipient.userId,
                                            recipient.displayName,
                                            recipient.sharePublicKeyB64,
                                            null,
                                            !recipient.allowDownload,
                                            null,
                                            false,
                                        )
                                    }.onSuccess { if (it != null) details = it }
                                        .onFailure { onShowToast(it.message ?: "Failed to update") }
                                    busy = false
                                }
                            },
                            onToggleEncrypted = {
                                if (!(requireEncryption && recipient.includeEncrypted)) {
                                    scope.launch {
                                        busy = true
                                        runCatching {
                                            onUpdateUserShare(
                                                album.id,
                                                recipient.userId,
                                                recipient.displayName,
                                                recipient.sharePublicKeyB64,
                                                null,
                                                null,
                                                !recipient.includeEncrypted,
                                                false,
                                            )
                                        }.onSuccess { if (it != null) details = it }
                                            .onFailure { onShowToast(it.message ?: "Failed to update") }
                                        busy = false
                                    }
                                }
                            },
                            onSyncKey = {
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        onUpdateUserShare(
                                            album.id,
                                            recipient.userId,
                                            recipient.displayName,
                                            recipient.sharePublicKeyB64,
                                            null,
                                            null,
                                            null,
                                            true,
                                        )
                                    }.onSuccess { if (it != null) details = it }
                                        .onFailure { onShowToast(it.message ?: "Failed to sync key") }
                                    busy = false
                                }
                            },
                            onRemove = {
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        onRemoveUserShare(album.id, recipient.userId, recipient.displayName)
                                    }.onSuccess { details = it }
                                        .onFailure { onShowToast(it.message ?: "Failed to remove") }
                                    busy = false
                                }
                            },
                        )
                    }
                }
            } else {
                // Public links tab
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceSubtle)
                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PiksTextField(
                        value = linkLabel,
                        onValueChange = { linkLabel = it },
                        label = "Label (optional)",
                        placeholder = "e.g. Family",
                    )
                    PiksTextField(
                        value = linkPassword,
                        onValueChange = { linkPassword = it },
                        label = "Password (optional)",
                        placeholder = "Min 4 characters",
                        isPassword = true,
                    )
                    Text(
                        text = "Expires",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("never" to "Never", "24h" to "24 hours", "7d" to "7 days", "30d" to "30 days").forEach { (key, label) ->
                            val active = linkExpiry == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) c.accentSoft else c.surface)
                                    .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(6.dp))
                                    .clickable { linkExpiry = key }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) c.accentInk else c.muted,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CompactCheckChip(
                            label = "Downloads",
                            checked = linkAllowDownload,
                            onToggle = { linkAllowDownload = !linkAllowDownload },
                        )
                        if (encCount > 0) {
                            if (requireEncryption) {
                                CompactCheckChip(
                                    label = "Encrypted included (#k)",
                                    checked = true,
                                    onToggle = {},
                                )
                            } else {
                                CompactCheckChip(
                                    label = "Include encrypted (#k)",
                                    checked = linkIncludeEncrypted,
                                    onToggle = { linkIncludeEncrypted = !linkIncludeEncrypted },
                                )
                            }
                        }
                    }
                    PiksPrimaryButton(
                        text = "Create & Copy Public Link",
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                busy = true
                                val expIso = when (linkExpiry) {
                                    "24h" -> Instant.now().plus(24, ChronoUnit.HOURS).toString()
                                    "7d" -> Instant.now().plus(7, ChronoUnit.DAYS).toString()
                                    "30d" -> Instant.now().plus(30, ChronoUnit.DAYS).toString()
                                    else -> null
                                }
                                runCatching {
                                    onCreatePublicLink(
                                        album.id,
                                        linkLabel.trim().ifBlank { null },
                                        linkPassword.trim().ifBlank { null },
                                        expIso,
                                        linkAllowDownload,
                                        requireEncryption || linkIncludeEncrypted,
                                    )
                                }.onSuccess { res ->
                                    if (res != null) {
                                        val (url, updated) = res
                                        details = updated
                                        linkLabel = ""
                                        linkPassword = ""
                                        linkExpiry = "never"
                                        copyToClipboard(url, album.name)
                                        onShowToast("Public link created & copied")
                                    }
                                }.onFailure {
                                    onShowToast(it.message ?: "Failed to create link")
                                }
                                busy = false
                            }
                        },
                    )
                }

                Text(
                    text = "ACTIVE LINKS (${details?.publicLinks?.size ?: 0})",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.subtle,
                )

                val links = details?.publicLinks.orEmpty()
                if (links.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No public links created for this album yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                } else {
                    links.forEach { link ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surface)
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = link.label.ifBlank { "Public link" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "/s/${link.token.take(12)}…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = c.subtle,
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                    )
                                    if (link.hasPassword) {
                                        Text(
                                            text = "Password",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.warning,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(c.warningSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                    if (link.includeEncrypted) {
                                        Text(
                                            text = "E2EE #k",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.success,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(c.successSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                    Text(
                                        text = if (link.allowDownload) "Downloads on" else "View only",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                    )
                                    link.expiresAt?.let { exp ->
                                        Text(
                                            text = "· Exp ${exp.take(10)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                        )
                                    }
                                }
                            }
                            IconButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        runCatching { onBuildPublicLinkUrl(album.id, link) }
                                            .onSuccess { url ->
                                                if (url != null) {
                                                    copyToClipboard(url, album.name)
                                                    copiedLinkId = link.id
                                                    onShowToast(
                                                        if (link.includeEncrypted) "Encrypted link copied (#k in fragment)"
                                                        else "Public link copied",
                                                    )
                                                }
                                            }
                                            .onFailure { onShowToast(it.message ?: "Failed to copy") }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (copiedLinkId == link.id) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy link",
                                    tint = if (copiedLinkId == link.id) c.success else c.ink,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        runCatching { onBuildPublicLinkUrl(album.id, link) }
                                            .onSuccess { url ->
                                                if (url != null) shareViaAndroidSheet(url, album.name)
                                            }
                                            .onFailure { onShowToast(it.message ?: "Failed to share") }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share link",
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        runCatching { onDeletePublicLink(album.id, link.id) }
                                            .onSuccess { details = it }
                                            .onFailure { onShowToast(it.message ?: "Failed to revoke") }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Revoke link",
                                    tint = c.danger,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRotate) {
        PiksConfirmDialog(
            title = "Rotate album share key?",
            description = "Generates a new client-side Album Share Key, re-wraps encrypted items and active recipients, and invalidates previously copied #k public link fragments.",
            confirmLabel = "Rotate Key",
            danger = true,
            onConfirm = {
                confirmRotate = false
                scope.launch {
                    busy = true
                    runCatching { onSyncOrRotateKey(album.id, true) }
                        .onSuccess { pair ->
                            if (pair != null) {
                                pair.first.fill(0)
                                details = pair.second
                                onShowToast("Album share key rotated — re-copy encrypted public links")
                            }
                        }
                        .onFailure { onShowToast(it.message ?: "Failed to rotate key") }
                    busy = false
                }
            },
            onDismiss = { confirmRotate = false },
        )
    }
}

@Composable
private fun CompactCheckChip(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val c = PiksThemeColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (checked) c.accentSoft else c.surface)
            .border(1.dp, if (checked) c.accent else c.border, RoundedCornerShape(8.dp))
            .clickable { onToggle() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = c.accentInk,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) c.accentInk else c.muted,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ShareUserAvatar(
    displayName: String,
    avatarUrl: String?,
    imageLoader: ImageLoader,
) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(c.accentSoft),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = displayName,
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp),
            )
        } else {
            Text(
                text = displayName.take(1).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = c.accentInk,
            )
        }
    }
}

@Composable
private fun RecipientToggleChip(
    label: String,
    icon: ImageVector? = null,
    background: Color,
    border: Color,
    contentColor: Color,
    strikeThrough: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                textDecoration = if (strikeThrough) TextDecoration.LineThrough else TextDecoration.None,
            ),
            color = contentColor,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientRowCard(
    recipient: AlbumShareRecipient,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    hasEncryptedItems: Boolean,
    busy: Boolean,
    onToggleUpload: () -> Unit,
    onToggleDownload: () -> Unit,
    onToggleEncrypted: () -> Unit,
    onSyncKey: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = PiksThemeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ShareUserAvatar(
                displayName = recipient.displayName.ifBlank { recipient.username },
                avatarUrl = avatarUrl,
                imageLoader = imageLoader,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recipient.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "@${recipient.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
            }
            IconButton(
                enabled = !busy,
                onClick = onRemove,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove recipient",
                    tint = c.danger,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(color = c.border)

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RecipientToggleChip(
                label = if (recipient.canUpload) "Can upload" else "View only",
                icon = Icons.Outlined.Upload,
                background = if (recipient.canUpload) c.accentSoft else c.surfaceSubtle,
                border = if (recipient.canUpload) c.accent.copy(alpha = 0.45f) else c.border,
                contentColor = if (recipient.canUpload) c.accentInk else c.muted,
                onClick = { if (!busy) onToggleUpload() },
            )
            RecipientToggleChip(
                label = if (recipient.allowDownload) "Downloads on" else "Downloads off",
                background = c.surfaceSubtle,
                border = c.border,
                contentColor = if (recipient.allowDownload) c.ink else c.subtle,
                strikeThrough = !recipient.allowDownload,
                onClick = { if (!busy) onToggleDownload() },
            )
            if (hasEncryptedItems) {
                RecipientToggleChip(
                    label = if (recipient.includeEncrypted) "Encrypted on" else "Encrypted off",
                    icon = Icons.Outlined.Lock,
                    background = if (recipient.includeEncrypted) c.successSoft else c.surfaceSubtle,
                    border = if (recipient.includeEncrypted) c.success.copy(alpha = 0.45f) else c.border,
                    contentColor = if (recipient.includeEncrypted) c.success else c.muted,
                    onClick = { if (!busy) onToggleEncrypted() },
                )
            }
            if (hasEncryptedItems && recipient.includeEncrypted && !recipient.hasWrappedAsk) {
                if (!recipient.sharePublicKeyB64.isNullOrBlank()) {
                    PiksSecondaryButton(
                        text = "Sync key",
                        enabled = !busy,
                        onClick = onSyncKey,
                    )
                } else {
                    Text(
                        text = "Waiting for user to unlock Vault",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.warning,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
}
