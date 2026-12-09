package com.piks.android.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.piks.android.data.api.AdminUserSummary
import com.piks.android.data.api.StorageHealthInfo
import com.piks.android.data.api.SystemSettings
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors

@Composable
fun AdminScreen(
    currentUserId: String,
    users: List<AdminUserSummary>,
    storage: StorageHealthInfo?,
    settings: SystemSettings?,
    loading: Boolean,
    onRefresh: () -> Unit,
    onRetrySync: () -> Unit,
    onUpdateSettings: (allowRegistration: Boolean?, defaultQuotaBytes: Long?, trashRetentionDays: Int?) -> Unit,
    onCreateUser: (username: String, displayName: String?, password: String, role: String, quotaBytes: Long, hideFromShareSearch: Boolean) -> Unit,
    onToggleDisabled: (AdminUserSummary) -> Unit,
    onToggleShareHidden: (AdminUserSummary) -> Unit = {},
    onDeleteUser: (AdminUserSummary) -> Unit,
) {
    val c = PiksThemeColors.current
    var showCreateUser by remember { mutableStateOf(false) }
    var deletingUser by remember { mutableStateOf<AdminUserSummary?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Administration", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                Text("Storage health, system policies & accounts", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            PiksSecondaryButton(text = "Refresh", onClick = onRefresh)
        }

        if (loading && storage == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
        }

        // Server Overview KPI Dashboard
        if (users.isNotEmpty() || storage != null) {
            val totalUsers = users.size
            val activeUsers = users.count { !it.isDisabled }
            val vaultUsers = users.count { it.hasVault }
            val totalMedia = users.sumOf { it.mediaCount }
            val totalEncrypted = users.sumOf { it.encryptedCount }
            val encryptedPct = if (totalMedia > 0) ((totalEncrypted * 100) / totalMedia) else 0
            val totalLibraryBytes = users.sumOf { it.usedBytes }
            val pendingSync = storage?.pendingSyncCount ?: 0
            val failedSync = storage?.failedSyncCount ?: 0

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdminStatCard(
                        icon = Icons.Outlined.Group,
                        label = "Users",
                        value = totalUsers.toString(),
                        subtitle = "$activeUsers active · $vaultUsers Vault",
                        accentTint = c.accent,
                        accentBg = c.accentSoft,
                        modifier = Modifier.weight(1f),
                    )
                    AdminStatCard(
                        icon = Icons.Outlined.PhotoLibrary,
                        label = "Total Media",
                        value = totalMedia.toString(),
                        subtitle = if (totalMedia > 0) "$totalEncrypted encrypted ($encryptedPct%)" else "No items yet",
                        accentTint = c.accent,
                        accentBg = c.accentSoft,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdminStatCard(
                        icon = Icons.Outlined.Storage,
                        label = "Library Size",
                        value = FormatUtils.formatBytes(totalLibraryBytes),
                        subtitle = storage?.freeBytes?.let { "${FormatUtils.formatBytes(it)} free on server" }
                            ?: (storage?.driver ?: "Storage"),
                        accentTint = c.accent,
                        accentBg = c.accentSoft,
                        modifier = Modifier.weight(1f),
                    )
                    val syncHealthy = (storage?.ok != false) && failedSync == 0
                    AdminStatCard(
                        icon = Icons.Outlined.CloudSync,
                        label = "Sync Queue",
                        value = if (failedSync > 0) "$failedSync failed" else if (pendingSync > 0) "$pendingSync syncing" else "Synced",
                        subtitle = if (syncHealthy) "Driver: ${storage?.driver ?: "ok"}" else "$pendingSync pending · $failedSync failed",
                        accentTint = if (syncHealthy) c.success else c.danger,
                        accentBg = if (syncHealthy) c.successSoft else c.dangerSoft,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Storage Health Card
        storage?.let { st ->
            PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Storage, contentDescription = null, tint = c.accent)
                            Text("Storage Driver (${st.driver})", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (st.ok) c.successSoft else c.dangerSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = if (st.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (st.ok) c.success else c.danger,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (st.ok) "Healthy" else "Error",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (st.ok) c.success else c.danger,
                            )
                        }
                    }

                    Text("Target: ${st.target}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text(st.message, style = MaterialTheme.typography.bodySmall, color = c.subtle)

                    if (st.totalBytes != null && st.totalBytes > 0L && st.freeBytes != null) {
                        val usedBytes = st.usedBytes ?: (st.totalBytes - st.freeBytes).coerceAtLeast(0L)
                        val usedFraction = (usedBytes.toDouble() / st.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                        val usedPct = (usedFraction * 100f).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${FormatUtils.formatBytes(usedBytes)} used ($usedPct%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.ink,
                                )
                                Text(
                                    text = "${FormatUtils.formatBytes(st.freeBytes)} free of ${FormatUtils.formatBytes(st.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.subtle,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { maxOf(0.02f, usedFraction) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (usedFraction > 0.9f) c.danger else c.accent,
                                trackColor = c.border,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Pending sync: ${st.pendingSyncCount} · Failed: ${st.failedSyncCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (st.failedSyncCount > 0) c.danger else c.muted,
                        )
                        if (st.failedSyncCount > 0) {
                            PiksSecondaryButton(text = "Retry Sync", onClick = onRetrySync)
                        }
                    }
                }
            }
        }

        // System Settings Card
        settings?.let { sys ->
            var trashDays by remember(sys.trashRetentionDays) { mutableStateOf(sys.trashRetentionDays.toString()) }
            var defaultQuotaGb by remember(sys.defaultUserQuotaBytes) {
                mutableStateOf((sys.defaultUserQuotaBytes / (1024L * 1024L * 1024L)).toString())
            }

            PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("System Settings", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow self-registration", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text("Let new users create accounts on the login page", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                        }
                        Switch(
                            checked = sys.allowRegistration,
                            onCheckedChange = { onUpdateSettings(it, null, null) },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PiksTextField(
                            value = defaultQuotaGb,
                            onValueChange = { defaultQuotaGb = it.filter(Char::isDigit) },
                            label = "Default quota (GB, 0=unlimited)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        PiksTextField(
                            value = trashDays,
                            onValueChange = { trashDays = it.filter(Char::isDigit) },
                            label = "Trash retention (days)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    PiksSecondaryButton(
                        text = "Save System Settings",
                        onClick = {
                            val quota = (defaultQuotaGb.toLongOrNull() ?: 0L) * 1024L * 1024L * 1024L
                            val days = (trashDays.toIntOrNull() ?: 30).coerceIn(1, 365)
                            onUpdateSettings(null, quota, days)
                        },
                    )
                }
            }
        }

        // Users Management Card
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Users (${users.size})", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    PiksPrimaryButton(text = "Add User", onClick = { showCreateUser = true })
                }

                users.forEachIndexed { idx, user ->
                    if (idx > 0) HorizontalDivider(color = c.border)
                    val isSelf = user.id == currentUserId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(user.displayName, style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (user.role == "admin") c.accentSoft else c.surfaceSubtle)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = user.role.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (user.role == "admin") c.accentInk else c.subtle,
                                    )
                                }
                                if (user.isDisabled) {
                                    Text("DISABLED", style = MaterialTheme.typography.labelSmall, color = c.danger)
                                }
                                if (user.hideFromShareSearch) {
                                    Text("HIDDEN", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                            Text(
                                text = "@${user.username} · ${user.mediaCount} items (${user.encryptedCount} encrypted) · ${FormatUtils.formatBytes(user.usedBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.subtle,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TextButton(onClick = { onToggleShareHidden(user) }) {
                                    Text(
                                        text = if (user.hideFromShareSearch) "Show in share" else "Hide from share",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.accent,
                                    )
                                }
                                if (!isSelf) {
                                    TextButton(onClick = { onToggleDisabled(user) }) {
                                        Text(
                                            text = if (user.isDisabled) "Enable" else "Disable",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (user.isDisabled) c.success else c.warning,
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingUser = user },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete user",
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
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showCreateUser) {
        CreateUserDialog(
            onCreate = { u, d, pw, role, quota, hideShare ->
                showCreateUser = false
                onCreateUser(u, d, pw, role, quota, hideShare)
            },
            onDismiss = { showCreateUser = false },
        )
    }

    deletingUser?.let { target ->
        PiksConfirmDialog(
            title = "Delete @${target.username}?",
            description = "This permanently deletes the user account and all ${target.mediaCount} of their stored photos and videos.",
            confirmLabel = "Delete User",
            danger = true,
            onConfirm = {
                deletingUser = null
                onDeleteUser(target)
            },
            onDismiss = { deletingUser = null },
        )
    }
}

@Composable
private fun AdminStatCard(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    accentTint: Color,
    accentBg: Color,
    modifier: Modifier = Modifier,
) {
    val c = PiksThemeColors.current
    PiksSurfaceCard(modifier = modifier, padding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = c.ink,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreateUserDialog(
    onCreate: (username: String, displayName: String?, password: String, role: String, quotaBytes: Long, hideFromShareSearch: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("user") }
    var quotaGb by remember { mutableStateOf("0") }
    var hideFromShareSearch by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceRaised,
        shape = RoundedCornerShape(10.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = null, tint = c.accent)
                Text("Create User", style = MaterialTheme.typography.titleLarge, color = c.ink)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PiksTextField(value = username, onValueChange = { username = it }, label = "Username", placeholder = "e.g. sam")
                PiksTextField(value = displayName, onValueChange = { displayName = it }, label = "Display name (optional)")
                PiksTextField(value = password, onValueChange = { password = it }, label = "Password (min 8 chars)", isPassword = true)
                PiksSegmentedBar(
                    options = listOf("user" to "Standard User", "admin" to "Administrator"),
                    selected = role,
                    onSelect = { role = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                PiksTextField(
                    value = quotaGb,
                    onValueChange = { quotaGb = it.filter(Char::isDigit) },
                    label = "Storage quota GB (0 = unlimited)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Exclude from share search",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = hideFromShareSearch,
                        onCheckedChange = { hideFromShareSearch = it },
                    )
                }
            }
        },
        confirmButton = {
            PiksPrimaryButton(
                text = "Create",
                enabled = username.trim().length >= 3 && password.length >= 8,
                onClick = {
                    val qBytes = (quotaGb.toLongOrNull() ?: 0L) * 1024L * 1024L * 1024L
                    onCreate(username.trim(), displayName.trim().ifBlank { null }, password, role, qBytes, hideFromShareSearch)
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}
