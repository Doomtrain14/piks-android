package com.piks.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.piks.android.data.api.AdminOverview
import com.piks.android.data.api.AdminUploadTimelinePoint
import com.piks.android.data.api.AdminUserSummary
import com.piks.android.data.api.StorageHealthInfo
import com.piks.android.data.api.SystemSettings
import com.piks.android.ui.components.FormatUtils
import com.piks.android.ui.components.PiksConfirmDialog
import com.piks.android.ui.components.PiksControlHeight
import com.piks.android.ui.components.PiksPrimaryButton
import com.piks.android.ui.components.PiksSecondaryButton
import com.piks.android.ui.components.PiksSegmentedBar
import com.piks.android.ui.components.PiksSurfaceCard
import com.piks.android.ui.components.PiksTextField
import com.piks.android.ui.theme.PiksThemeColors
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val BYTES_PER_GB = 1024L * 1024L * 1024L
private val QUOTA_PRESETS_GB = listOf(0, 5, 25, 50, 100, 250)
private val POLICY_QUOTA_PRESETS_GB = listOf(0, 10, 25, 50, 100)
private val TRASH_PRESETS_DAYS = listOf(7, 14, 30, 60, 90)
private val VIDEO_SERIES_COLOR = Color(0xFF06B6D4)
private val ENCRYPTED_SERIES_COLOR = Color(0xFF10B981)
private val SAVER_SERIES_COLOR = Color(0xFFF59E0B)
private val USER_SERIES_PALETTE = listOf(
    Color(0xFF448AFF),
    Color(0xFF06B6D4),
    Color(0xFF10B981),
    Color(0xFFF59E0B),
    Color(0xFF8B5CF6),
    Color(0xFFF43F5E),
)

enum class AdminUserFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    ADMINS("Admins"),
    VAULT("Vault"),
    DISABLED("Disabled"),
}

enum class AdminUserSort(val label: String) {
    STORAGE("Storage"),
    MEDIA("Media"),
    LAST_ACTIVE("Last active"),
    NAME("Name"),
    NEWEST("Newest"),
}

object AdminDashboardMetrics {
    fun formatUptime(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val days = s / 86_400L
        val hours = (s % 86_400L) / 3_600L
        val mins = (s % 3_600L) / 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${maxOf(1L, mins)}m"
        }
    }

    fun formatRelativeActive(iso: String?, nowEpochMs: Long = System.currentTimeMillis()): String {
        if (iso.isNullOrBlank()) return "Never"
        val ts = try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            return "—"
        }
        val diffSec = ((nowEpochMs - ts) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3_600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3_600L}h ago"
            diffSec < 86_400L * 30L -> "${diffSec / 86_400L}d ago"
            else -> iso.take(10)
        }
    }

    fun formatShortUtcDate(yyyyMmDd: String): String {
        return try {
            val date = LocalDate.parse(yyyyMmDd)
            date.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        } catch (_: Exception) {
            yyyyMmDd
        }
    }

    fun filterAndSortUsers(
        users: List<AdminUserSummary>,
        query: String,
        filter: AdminUserFilter,
        sort: AdminUserSort,
    ): List<AdminUserSummary> {
        val q = query.trim().lowercase()
        val filtered = users.filter { u ->
            val matchesFilter = when (filter) {
                AdminUserFilter.ALL -> true
                AdminUserFilter.ACTIVE -> !u.isDisabled
                AdminUserFilter.ADMINS -> u.role == "admin"
                AdminUserFilter.VAULT -> u.hasVault
                AdminUserFilter.DISABLED -> u.isDisabled
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            u.username.lowercase().contains(q) || u.displayName.lowercase().contains(q)
        }
        return when (sort) {
            AdminUserSort.STORAGE -> filtered.sortedByDescending { it.usedBytes }
            AdminUserSort.MEDIA -> filtered.sortedByDescending { it.mediaCount }
            AdminUserSort.LAST_ACTIVE -> filtered.sortedByDescending { it.lastActiveAt.orEmpty() }
            AdminUserSort.NAME -> filtered.sortedBy { it.displayName.lowercase() }
            AdminUserSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
        }
    }
}

@Composable
fun AdminScreen(
    currentUserId: String,
    overview: AdminOverview?,
    users: List<AdminUserSummary>,
    storage: StorageHealthInfo?,
    settings: SystemSettings?,
    loading: Boolean,
    imageLoader: ImageLoader,
    avatarUrlFor: (userId: String, updatedAt: String?) -> String?,
    onRefresh: () -> Unit,
    onRetrySync: () -> Unit,
    onUpdateSettings: (allowRegistration: Boolean?, defaultQuotaBytes: Long?, trashRetentionDays: Int?, requireEncryption: Boolean?) -> Unit,
    onCreateUser: (username: String, displayName: String?, password: String, role: String, quotaBytes: Long, hideFromShareSearch: Boolean) -> Unit,
    onUpdateUser: (
        userId: String,
        displayName: String?,
        role: String?,
        quotaBytes: Long?,
        isDisabled: Boolean?,
        hideFromShareSearch: Boolean?,
        setupWizardCompleted: Boolean?,
        newPassword: String?,
        onComplete: (String?) -> Unit,
    ) -> Unit,
    onRevokeUserSessions: (AdminUserSummary) -> Unit,
    onDeleteUser: (AdminUserSummary) -> Unit,
) {
    val c = PiksThemeColors.current
    var showCreateUser by remember { mutableStateOf(false) }
    var managingUserId by remember { mutableStateOf<String?>(null) }
    var deletingUser by remember { mutableStateOf<AdminUserSummary?>(null) }

    var userQuery by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf(AdminUserFilter.ALL) }
    var userSort by remember { mutableStateOf(AdminUserSort.STORAGE) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val managingUser = remember(users, managingUserId) {
        managingUserId?.let { id -> users.firstOrNull { it.id == id } }
    }
    val filteredUsers = remember(users, userQuery, userFilter, userSort) {
        AdminDashboardMetrics.filterAndSortUsers(users, userQuery, userFilter, userSort)
    }

    val totalLibraryBytes = overview?.totals?.usedBytes ?: users.sumOf { it.usedBytes }
    val totalMediaCount = overview?.totals?.mediaCount ?: users.sumOf { it.mediaCount }
    val totalEncryptedCount = overview?.totals?.encryptedCount ?: users.sumOf { it.encryptedCount }
    val encryptedPct = if (totalMediaCount > 0) ((totalEncryptedCount * 100) / totalMediaCount) else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Administration", style = MaterialTheme.typography.headlineSmall, color = c.ink)
                Text(
                    text = "Analytics, storage health, policies & accounts",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }
            PiksSecondaryButton(text = "Refresh", onClick = onRefresh)
        }

        if (loading && storage == null && overview == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = c.accent)
            }
        }

        // 1. Server Overview KPI Grid
        if (users.isNotEmpty() || storage != null || overview != null) {
            val activeUsers = users.count { !it.isDisabled }
            val vaultUsers = users.count { it.hasVault }
            val pendingSync = storage?.pendingSyncCount ?: 0
            val failedSync = storage?.failedSyncCount ?: 0
            val syncHealthy = (storage?.ok != false) && failedSync == 0

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdminStatCard(
                        icon = Icons.Outlined.Group,
                        label = "Users",
                        value = users.size.toString(),
                        subtitle = buildString {
                            append("$activeUsers active · $vaultUsers Vault")
                            overview?.totals?.activeSessions?.let { append(" · $it sess") }
                        },
                        accentTint = c.accent,
                        accentBg = c.accentSoft,
                        modifier = Modifier.weight(1f),
                    )
                    AdminStatCard(
                        icon = Icons.Outlined.PhotoLibrary,
                        label = "Media Library",
                        value = totalMediaCount.toString(),
                        subtitle = if (overview != null) {
                            "${overview.totals.photoCount} photos · ${overview.totals.videoCount} videos"
                        } else if (totalMediaCount > 0) {
                            "$totalEncryptedCount encrypted ($encryptedPct%)"
                        } else {
                            "No items yet"
                        },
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
                        subtitle = buildString {
                            append("$encryptedPct% encrypted")
                            val trashBytes = overview?.totals?.trashBytes ?: 0L
                            if (trashBytes > 0L) {
                                append(" · ${FormatUtils.formatBytes(trashBytes)} trash")
                            }
                        },
                        accentTint = c.accent,
                        accentBg = c.accentSoft,
                        modifier = Modifier.weight(1f),
                    )
                    AdminStatCard(
                        icon = Icons.Outlined.CloudSync,
                        label = "Sync & Server",
                        value = if (failedSync > 0) {
                            "$failedSync failed"
                        } else if (pendingSync > 0) {
                            "$pendingSync syncing"
                        } else {
                            "Healthy"
                        },
                        subtitle = buildString {
                            append(storage?.driver ?: "Storage")
                            overview?.system?.uptimeSeconds?.let {
                                append(" · Up ${AdminDashboardMetrics.formatUptime(it)}")
                            }
                        },
                        accentTint = if (syncHealthy) c.success else c.danger,
                        accentBg = if (syncHealthy) c.successSoft else c.dangerSoft,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2. Upload Activity Bar Chart
        overview?.takeIf { it.uploadTimeline.isNotEmpty() }?.let { ov ->
            AdminUploadActivityChartCard(timeline = ov.uploadTimeline)
        }

        // 3. Library Composition (Donut + Encryption + Quality)
        overview?.let { ov ->
            AdminCompositionCard(overview = ov)
        }

        // 4. Storage by User Distribution
        if (users.isNotEmpty()) {
            AdminStorageByUserCard(
                users = users,
                onSelectUser = { managingUserId = it.id },
            )
        }

        // 5. Storage Health & Server Runtime Card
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
                            Text("Storage & Runtime", style = MaterialTheme.typography.titleMedium, color = c.ink)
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
                                text = if (st.ok) "Connected" else "Error",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (st.ok) c.success else c.danger,
                            )
                        }
                    }

                    Text("Driver: ${st.driver} · Target: ${st.target}", style = MaterialTheme.typography.bodySmall, color = c.muted)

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
                                    text = "${FormatUtils.formatBytes(st.freeBytes)} free",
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

                    overview?.system?.let { sys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniRuntimeBox("SQLite DB", FormatUtils.formatBytes(sys.dbSizeBytes), Modifier.weight(1f))
                            MiniRuntimeBox("Memory", FormatUtils.formatBytes(sys.memoryRssBytes), Modifier.weight(1f))
                            MiniRuntimeBox("Uptime", AdminDashboardMetrics.formatUptime(sys.uptimeSeconds), Modifier.weight(1f))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sync queue: ${st.pendingSyncCount} pending · ${st.failedSyncCount} failed",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (st.failedSyncCount > 0) c.danger else c.muted,
                        )
                        if (st.failedSyncCount > 0) {
                            PiksSecondaryButton(text = "Retry Sync", onClick = onRetrySync)
                        }
                    }

                    if (!st.ok) {
                        Text(st.message, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                }
            }
        }

        // 6. System Policies Card
        settings?.let { sys ->
            AdminSystemPoliciesCard(
                settings = sys,
                onUpdateSettings = onUpdateSettings,
            )
        }

        // 7. User Management Card
        PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (filteredUsers.size == users.size) {
                            "Users (${users.size})"
                        } else {
                            "Users (${filteredUsers.size}/${users.size})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                    )
                    PiksPrimaryButton(text = "Add User", onClick = { showCreateUser = true })
                }

                // Search + Sort row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    PiksTextField(
                        value = userQuery,
                        onValueChange = { userQuery = it },
                        label = "Search users",
                        placeholder = "Name or @username",
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Row(
                            modifier = Modifier
                                .height(PiksControlHeight)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.surfaceSubtle)
                                .border(1.dp, c.border, RoundedCornerShape(6.dp))
                                .clickable { sortMenuExpanded = true }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                            Text(userSort.label, style = MaterialTheme.typography.labelMedium, color = c.ink)
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = c.surfaceRaised,
                        ) {
                            AdminUserSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Sort by ${option.label}",
                                            color = if (option == userSort) c.accent else c.ink,
                                            fontWeight = if (option == userSort) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        userSort = option
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                // Filter chips strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AdminUserFilter.entries.forEach { f ->
                        val count = when (f) {
                            AdminUserFilter.ALL -> users.size
                            AdminUserFilter.ACTIVE -> users.count { !it.isDisabled }
                            AdminUserFilter.ADMINS -> users.count { it.role == "admin" }
                            AdminUserFilter.VAULT -> users.count { it.hasVault }
                            AdminUserFilter.DISABLED -> users.count { it.isDisabled }
                        }
                        val selected = f == userFilter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) c.accentSoft else c.surfaceSubtle)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) c.accent.copy(alpha = 0.45f) else c.border,
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .clickable { userFilter = f }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "${f.label} ($count)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) c.accentInk else c.muted,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }

                if (filteredUsers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("No users match your filter.", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                    }
                } else {
                    filteredUsers.forEachIndexed { idx, user ->
                        if (idx > 0) HorizontalDivider(color = c.border)
                        AdminUserRow(
                            user = user,
                            totalLibraryBytes = totalLibraryBytes,
                            avatarUrl = if (user.hasAvatar) avatarUrlFor(user.id, user.avatarUpdatedAt) else null,
                            imageLoader = imageLoader,
                            onManage = { managingUserId = user.id },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    // Manage User Bottom Sheet
    managingUser?.let { target ->
        ManageUserBottomSheet(
            user = target,
            isSelf = target.id == currentUserId,
            avatarUrl = if (target.hasAvatar) avatarUrlFor(target.id, target.avatarUpdatedAt) else null,
            imageLoader = imageLoader,
            onSave = { displayName, role, quotaBytes, isDisabled, hideShare, setupWizardCompleted, newPw, onComplete ->
                onUpdateUser(target.id, displayName, role, quotaBytes, isDisabled, hideShare, setupWizardCompleted, newPw, onComplete)
            },
            onRevokeSessions = { onRevokeUserSessions(target) },
            onRequestDelete = {
                managingUserId = null
                deletingUser = target
            },
            onDismiss = { managingUserId = null },
        )
    }

    if (showCreateUser) {
        val defaultQuotaGb = ((settings?.defaultUserQuotaBytes ?: 0L) / BYTES_PER_GB).toInt()
        CreateUserDialog(
            initialQuotaGb = defaultQuotaGb,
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
            description = "This permanently deletes the account and all ${target.mediaCount} stored items (${FormatUtils.formatBytes(target.usedBytes)}).",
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
private fun AdminUploadActivityChartCard(timeline: List<AdminUploadTimelinePoint>) {
    val c = PiksThemeColors.current
    var rangeDays by remember { mutableIntStateOf(14) }
    var metric by remember { mutableStateOf("count") } // "count" | "bytes"
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    val visible = remember(timeline, rangeDays) { timeline.takeLast(rangeDays) }
    val totalCount = remember(visible) { visible.sumOf { it.count } }
    val totalPhotos = remember(visible) { visible.sumOf { it.photos } }
    val totalVideos = remember(visible) { visible.sumOf { it.videos } }
    val totalBytes = remember(visible) { visible.sumOf { it.bytes } }
    val maxVal = remember(visible, metric) {
        maxOf(1L, visible.maxOfOrNull { if (metric == "count") it.count.toLong() else it.bytes } ?: 1L)
    }
    val selectedPoint = selectedIdx?.let { visible.getOrNull(it) }

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.BarChart, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Upload Activity", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            text = "$totalCount items ($totalPhotos photos · $totalVideos videos) · ${FormatUtils.formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiksSegmentedBar(
                    options = listOf("count" to "Items", "bytes" to "Volume"),
                    selected = metric,
                    onSelect = { metric = it },
                    equalWidth = true,
                    modifier = Modifier.weight(1.2f),
                )
                PiksSegmentedBar(
                    options = listOf(14 to "14D", 30 to "30D"),
                    selected = rangeDays,
                    onSelect = {
                        rangeDays = it
                        selectedIdx = null
                    },
                    equalWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }

            // Legend or selected-day inspector
            if (selectedPoint != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${AdminDashboardMetrics.formatShortUtcDate(selectedPoint.date)}: ${selectedPoint.count} uploads (${selectedPoint.photos}p · ${selectedPoint.videos}v)",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accentInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = FormatUtils.formatBytes(selectedPoint.bytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accentInk,
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot("Photos", c.accent)
                    LegendDot("Videos", VIDEO_SERIES_COLOR)
                    Text("Tap a bar for details", style = MaterialTheme.typography.labelSmall, color = c.subtle)
                }
            }

            // Stacked interactive bar chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(if (rangeDays == 14) 5.dp else 2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                visible.forEachIndexed { idx, point ->
                    val v = if (metric == "count") point.count.toLong() else point.bytes
                    val heightFraction = if (v > 0L) (v.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f) else 0.03f
                    val videoRatio = if (point.count > 0) point.videos.toFloat() / point.count.toFloat() else 0f
                    val isSelected = selectedIdx == idx

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { selectedIdx = if (isSelected) null else idx },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(heightFraction)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(1.5.dp, c.ink, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            if (v == 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(c.border.copy(alpha = 0.6f)),
                                )
                            } else {
                                if (videoRatio > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(videoRatio)
                                            .background(VIDEO_SERIES_COLOR),
                                    )
                                }
                                if (videoRatio < 1f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f - videoRatio)
                                            .background(c.accent),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (visible.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(AdminDashboardMetrics.formatShortUtcDate(visible.first().date), style = MaterialTheme.typography.labelSmall, color = c.subtle)
                    Text(AdminDashboardMetrics.formatShortUtcDate(visible[visible.size / 2].date), style = MaterialTheme.typography.labelSmall, color = c.subtle)
                    Text(AdminDashboardMetrics.formatShortUtcDate(visible.last().date), style = MaterialTheme.typography.labelSmall, color = c.subtle)
                }
            }
        }
    }
}

@Composable
private fun AdminCompositionCard(overview: AdminOverview) {
    val c = PiksThemeColors.current
    val t = overview.totals
    val total = t.mediaCount
    val photoFrac = if (total > 0) t.photoCount.toFloat() / total.toFloat() else 0f
    val videoFrac = if (total > 0) t.videoCount.toFloat() / total.toFloat() else 0f
    val encPct = if (total > 0) ((t.encryptedCount * 100) / total) else 0
    val saverPct = if (total > 0) ((t.storageSaverCount * 100) / total) else 0

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text("Library Composition", style = MaterialTheme.typography.titleMedium, color = c.ink)
                }
                Text(FormatUtils.formatBytes(t.usedBytes), style = MaterialTheme.typography.labelMedium, color = c.muted)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Donut chart drawn with Compose Canvas
                Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 11.dp.toPx()
                        val pad = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(pad, pad)
                        drawArc(
                            color = c.border,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx),
                        )
                        if (total > 0) {
                            val photoSweep = photoFrac * 360f
                            if (photoSweep > 0f) {
                                drawArc(
                                    color = c.accent,
                                    startAngle = -90f,
                                    sweepAngle = photoSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                                )
                            }
                            val videoSweep = videoFrac * 360f
                            if (videoSweep > 0f) {
                                drawArc(
                                    color = VIDEO_SERIES_COLOR,
                                    startAngle = -90f + photoSweep,
                                    sweepAngle = videoSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(total.toString(), style = MaterialTheme.typography.titleSmall, color = c.ink, fontWeight = FontWeight.Bold)
                        Text("items", style = MaterialTheme.typography.labelSmall, color = c.subtle)
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot("Photos", c.accent)
                        Text(
                            text = "${t.photoCount} · ${FormatUtils.formatBytes(t.photoBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot("Videos", VIDEO_SERIES_COLOR)
                        Text(
                            text = "${t.videoCount} · ${FormatUtils.formatBytes(t.videoBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.ink,
                        )
                    }
                }
            }

            // Encrypted ratio bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Zero-Knowledge Encrypted", style = MaterialTheme.typography.labelSmall, color = c.muted)
                    Text(
                        text = "${t.encryptedCount} ($encPct%) · ${FormatUtils.formatBytes(t.encryptedBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                LinearProgressIndicator(
                    progress = { (encPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ENCRYPTED_SERIES_COLOR,
                    trackColor = c.border,
                )
            }

            // Storage Saver ratio bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Storage Saver vs Original", style = MaterialTheme.typography.labelSmall, color = c.muted)
                    Text(
                        text = "${t.storageSaverCount} saver ($saverPct%) · ${t.originalQualityCount} orig",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                LinearProgressIndicator(
                    progress = { (saverPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = SAVER_SERIES_COLOR,
                    trackColor = c.border,
                )
            }

            // Secondary tiles (2x2 for portrait phone clarity)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniRuntimeBox("Albums", t.albumCount.toString(), Modifier.weight(1f))
                    MiniRuntimeBox("Shared", t.sharedAlbumCount.toString(), Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniRuntimeBox("Links", t.publicLinkCount.toString(), Modifier.weight(1f))
                    MiniRuntimeBox("Trash", if (t.trashCount > 0) FormatUtils.formatBytes(t.trashBytes) else "Empty", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AdminStorageByUserCard(
    users: List<AdminUserSummary>,
    onSelectUser: (AdminUserSummary) -> Unit,
) {
    val c = PiksThemeColors.current
    val ranked = remember(users) { users.sortedByDescending { it.usedBytes }.take(6) }
    val totalBytes = remember(users) { users.sumOf { it.usedBytes } }

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Storage by User", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text("Top ${ranked.size} of ${users.size}", style = MaterialTheme.typography.labelSmall, color = c.subtle)
            }

            // Proportional stacked bar
            if (totalBytes > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.border),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    ranked.forEachIndexed { idx, u ->
                        val weight = (u.usedBytes.toFloat() / totalBytes.toFloat()).coerceAtLeast(0f)
                        if (weight > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .weight(weight)
                                    .fillMaxHeight()
                                    .background(USER_SERIES_PALETTE[idx % USER_SERIES_PALETTE.size]),
                            )
                        }
                    }
                }
            }

            ranked.forEachIndexed { idx, u ->
                val color = USER_SERIES_PALETTE[idx % USER_SERIES_PALETTE.size]
                val sharePct = if (totalBytes > 0L) ((u.usedBytes * 100L) / totalBytes).toInt() else 0
                val quotaFrac = if (u.quotaBytes > 0L) (u.usedBytes.toFloat() / u.quotaBytes.toFloat()).coerceIn(0f, 1f) else null
                val barTint = when {
                    quotaFrac != null && quotaFrac >= 0.95f -> c.danger
                    quotaFrac != null && quotaFrac >= 0.80f -> c.warning
                    else -> color
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectUser(u) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(color),
                            )
                            Text(
                                text = u.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.ink,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                text = "@${u.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (u.quotaBytes > 0L) {
                                "${FormatUtils.formatBytes(u.usedBytes)} / ${FormatUtils.formatBytes(u.quotaBytes)}"
                            } else {
                                "${FormatUtils.formatBytes(u.usedBytes)} ($sharePct%)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            val raw = quotaFrac ?: (sharePct / 100f)
                            if (u.usedBytes > 0L) maxOf(0.03f, raw) else 0f
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = barTint,
                        trackColor = c.border,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminSystemPoliciesCard(
    settings: SystemSettings,
    onUpdateSettings: (allowRegistration: Boolean?, defaultQuotaBytes: Long?, trashRetentionDays: Int?, requireEncryption: Boolean?) -> Unit,
) {
    val c = PiksThemeColors.current
    var trashDays by remember(settings.trashRetentionDays) { mutableStateOf(settings.trashRetentionDays.toString()) }
    var defaultQuotaGb by remember(settings.defaultUserQuotaBytes) {
        mutableStateOf((settings.defaultUserQuotaBytes / BYTES_PER_GB).toString())
    }

    PiksSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text("System Policies", style = MaterialTheme.typography.titleMedium, color = c.ink)
            }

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
                    checked = settings.allowRegistration,
                    onCheckedChange = { onUpdateSettings(it, null, null, null) },
                )
            }

            HorizontalDivider(color = c.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Require end-to-end encryption", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text("Enforces zero-knowledge encryption for all uploads. Users cannot turn it off.", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                }
                Switch(
                    checked = settings.requireEncryption,
                    onCheckedChange = { onUpdateSettings(null, null, null, it) },
                )
            }

            HorizontalDivider(color = c.border)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Default New-User Quota", style = MaterialTheme.typography.labelMedium, color = c.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    POLICY_QUOTA_PRESETS_GB.forEach { gb ->
                        PresetChip(
                            label = if (gb == 0) "Unlimited" else "$gb GB",
                            selected = defaultQuotaGb.toIntOrNull() == gb,
                            onClick = { defaultQuotaGb = gb.toString() },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Trash Retention", style = MaterialTheme.typography.labelMedium, color = c.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TRASH_PRESETS_DAYS.forEach { d ->
                        PresetChip(
                            label = "${d}d",
                            selected = trashDays.toIntOrNull() == d,
                            onClick = { trashDays = d.toString() },
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PiksTextField(
                    value = defaultQuotaGb,
                    onValueChange = { defaultQuotaGb = it.filter(Char::isDigit) },
                    label = "Quota GB (0=∞)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                PiksTextField(
                    value = trashDays,
                    onValueChange = { trashDays = it.filter(Char::isDigit) },
                    label = "Trash days",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            PiksSecondaryButton(
                text = "Save Policies",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val quota = (defaultQuotaGb.toLongOrNull() ?: 0L) * BYTES_PER_GB
                    val days = (trashDays.toIntOrNull() ?: 30).coerceIn(1, 365)
                    onUpdateSettings(null, quota, days, null)
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUserRow(
    user: AdminUserSummary,
    totalLibraryBytes: Long,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    onManage: () -> Unit,
) {
    val c = PiksThemeColors.current
    val quotaFrac = if (user.quotaBytes > 0L) {
        (user.usedBytes.toFloat() / user.quotaBytes.toFloat()).coerceIn(0f, 1f)
    } else if (totalLibraryBytes > 0L) {
        (user.usedBytes.toFloat() / totalLibraryBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val barColor = when {
        user.quotaBytes > 0L && quotaFrac >= 0.95f -> c.danger
        user.quotaBytes > 0L && quotaFrac >= 0.80f -> c.warning
        else -> c.accent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onManage)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UserAvatarBadge(
                displayName = user.displayName.ifBlank { user.username },
                avatarUrl = avatarUrl,
                imageLoader = imageLoader,
                size = 38.dp,
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SmallTagBadge(
                        text = user.role.uppercase(),
                        fg = if (user.role == "admin") c.accentInk else c.subtle,
                        bg = if (user.role == "admin") c.accentSoft else c.surfaceSubtle,
                    )
                    if (user.hasVault) {
                        SmallTagBadge("VAULT", c.success, c.successSoft)
                    }
                    if (user.isDisabled) {
                        SmallTagBadge("DISABLED", c.danger, c.dangerSoft)
                    }
                    if (!user.setupWizardCompleted) {
                        SmallTagBadge("WIZARD PENDING", c.warning, c.warningSoft)
                    }
                    if (user.hideFromShareSearch) {
                        Icon(
                            Icons.Outlined.VisibilityOff,
                            contentDescription = "Hidden from share search",
                            tint = c.muted,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = "@${user.username} · ${user.mediaCount} items · ${user.activeSessionCount} sess · ${AdminDashboardMetrics.formatRelativeActive(user.lastActiveAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.surfaceSubtle)
                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("Manage", style = MaterialTheme.typography.labelSmall, color = c.accent, fontWeight = FontWeight.SemiBold)
            }
        }

        // Compact storage/quota bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinearProgressIndicator(
                progress = { if (user.usedBytes > 0L) maxOf(0.03f, quotaFrac) else 0f },
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = barColor,
                trackColor = c.border,
            )
            Text(
                text = if (user.quotaBytes > 0L) {
                    "${FormatUtils.formatBytes(user.usedBytes)} / ${FormatUtils.formatBytes(user.quotaBytes)}"
                } else {
                    "${FormatUtils.formatBytes(user.usedBytes)} · ∞"
                },
                style = MaterialTheme.typography.labelSmall,
                color = c.subtle,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ManageUserBottomSheet(
    user: AdminUserSummary,
    isSelf: Boolean,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    onSave: (
        displayName: String?,
        role: String?,
        quotaBytes: Long?,
        isDisabled: Boolean?,
        hideFromShareSearch: Boolean?,
        setupWizardCompleted: Boolean?,
        newPassword: String?,
        onComplete: (String?) -> Unit,
    ) -> Unit,
    onRevokeSessions: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember(user.id, user.displayName) { mutableStateOf(user.displayName) }
    var role by remember(user.id, user.role) { mutableStateOf(user.role) }
    var quotaGb by remember(user.id, user.quotaBytes) {
        mutableStateOf((user.quotaBytes / BYTES_PER_GB).toString())
    }
    var isDisabled by remember(user.id, user.isDisabled) { mutableStateOf(user.isDisabled) }
    var hideFromShareSearch by remember(user.id, user.hideFromShareSearch) { mutableStateOf(user.hideFromShareSearch) }
    var setupWizardCompleted by remember(user.id, user.setupWizardCompleted) { mutableStateOf(user.setupWizardCompleted) }
    var showPasswordReset by remember(user.id) { mutableStateOf(false) }
    var newPassword by remember(user.id) { mutableStateOf("") }
    var confirmPassword by remember(user.id) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedQuotaBytes = (quotaGb.toLongOrNull() ?: 0L) * BYTES_PER_GB
    val quotaPct = if (parsedQuotaBytes > 0L) ((user.usedBytes * 100L) / parsedQuotaBytes).toInt().coerceIn(0, 100) else null

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Identity header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                UserAvatarBadge(
                    displayName = user.displayName.ifBlank { user.username },
                    avatarUrl = avatarUrl,
                    imageLoader = imageLoader,
                    size = 44.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(user.displayName, style = MaterialTheme.typography.titleLarge, color = c.ink)
                        if (isSelf) SmallTagBadge("YOU", c.accentInk, c.accentSoft)
                    }
                    Text(
                        text = "@${user.username} · Active ${AdminDashboardMetrics.formatRelativeActive(user.lastActiveAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }

            // Summary tiles (2x2 for portrait phone clarity)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniRuntimeBox("Media", "${user.mediaCount} (${user.photoCount}p·${user.videoCount}v)", Modifier.weight(1f))
                    MiniRuntimeBox("Sessions", "${user.activeSessionCount} active", Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiniRuntimeBox("Vault", if (user.hasVault) "${user.encryptedCount} E2EE" else "Not set", Modifier.weight(1f))
                    MiniRuntimeBox("Setup Wizard", if (setupWizardCompleted) "Completed" else "Pending", Modifier.weight(1f))
                }
            }

            // Profile & Role
            PiksTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = "Display Name",
                enabled = !saving,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Role", style = MaterialTheme.typography.labelMedium, color = c.muted)
                PiksSegmentedBar(
                    options = listOf("user" to "Standard User", "admin" to "Administrator"),
                    selected = role,
                    onSelect = { if (!isSelf) role = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isSelf) {
                    Text(
                        text = "You cannot demote or disable your own administrator account.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.subtle,
                    )
                }
            }

            HorizontalDivider(color = c.border)

            // Storage Quota
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Storage Quota", style = MaterialTheme.typography.titleSmall, color = c.ink)
                    Text(
                        text = if (parsedQuotaBytes > 0L) {
                            "${FormatUtils.formatBytes(user.usedBytes)} / ${FormatUtils.formatBytes(parsedQuotaBytes)} ($quotaPct%)"
                        } else {
                            "${FormatUtils.formatBytes(user.usedBytes)} (Unlimited)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUOTA_PRESETS_GB.forEach { gb ->
                        PresetChip(
                            label = if (gb == 0) "Unlimited" else "$gb GB",
                            selected = quotaGb.toIntOrNull() == gb,
                            onClick = { quotaGb = gb.toString() },
                        )
                    }
                }
                PiksTextField(
                    value = quotaGb,
                    onValueChange = { quotaGb = it.filter(Char::isDigit) },
                    label = "Custom Quota GB (0 = unlimited)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = !saving,
                )
            }

            HorizontalDivider(color = c.border)

            // Onboarding, Access & Privacy Switches
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Setup Wizard Completed", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        SmallTagBadge(
                            text = if (setupWizardCompleted) "DONE" else "NEXT START",
                            fg = if (setupWizardCompleted) c.success else c.warning,
                            bg = if (setupWizardCompleted) c.successSoft else c.warningSoft,
                        )
                    }
                    Text(
                        text = if (setupWizardCompleted) {
                            "Turn off to show the setup wizard on next app start"
                        } else {
                            "Setup wizard will be shown on next app start"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.subtle,
                    )
                }
                Switch(
                    checked = setupWizardCompleted,
                    onCheckedChange = { setupWizardCompleted = it },
                    enabled = !saving,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Account Disabled", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text("Blocks sign-in and revokes all active sessions", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                }
                Switch(
                    checked = isDisabled,
                    onCheckedChange = { if (!isSelf) isDisabled = it },
                    enabled = !isSelf && !saving,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hide from Album Share Search", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text("Excludes this user from share recipient suggestions", style = MaterialTheme.typography.bodySmall, color = c.subtle)
                }
                Switch(
                    checked = hideFromShareSearch,
                    onCheckedChange = { hideFromShareSearch = it },
                    enabled = !saving,
                )
            }

            HorizontalDivider(color = c.border)

            // Security actions: Reset Password & Sign Out Devices
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PiksSecondaryButton(
                    text = if (showPasswordReset) "Cancel Reset" else "Reset Password",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showPasswordReset = !showPasswordReset
                        newPassword = ""
                        confirmPassword = ""
                        error = null
                    },
                )
                if (!isSelf) {
                    PiksSecondaryButton(
                        text = "Sign Out (${user.activeSessionCount})",
                        enabled = user.activeSessionCount > 0 && !saving,
                        modifier = Modifier.weight(1f),
                        onClick = onRevokeSessions,
                    )
                }
            }

            if (showPasswordReset) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceSubtle)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Setting a new password signs @${user.username} out of all devices. Their Vault passphrase is unchanged.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                    PiksTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = "New password (min 8 chars)",
                        isPassword = true,
                        enabled = !saving,
                    )
                    PiksTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "Confirm new password",
                        isPassword = true,
                        enabled = !saving,
                    )
                }
            }

            if (!error.isNullOrBlank()) {
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
            }

            // Primary Save + Delete Account
            PiksPrimaryButton(
                text = if (saving) "Saving…" else "Save Changes",
                loading = saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (displayName.trim().isEmpty()) {
                        error = "Display name cannot be empty"
                        return@PiksPrimaryButton
                    }
                    if (showPasswordReset && newPassword.isNotEmpty()) {
                        if (newPassword.length < 8) {
                            error = "Password must be at least 8 characters"
                            return@PiksPrimaryButton
                        }
                        if (newPassword != confirmPassword) {
                            error = "Passwords do not match"
                            return@PiksPrimaryButton
                        }
                    }
                    error = null
                    saving = true
                    onSave(
                        displayName.trim(),
                        if (isSelf) null else role,
                        parsedQuotaBytes,
                        if (isSelf) null else isDisabled,
                        hideFromShareSearch,
                        setupWizardCompleted,
                        if (showPasswordReset && newPassword.isNotEmpty()) newPassword else null,
                    ) { errMsg ->
                        saving = false
                        if (errMsg == null) {
                            onDismiss()
                        } else {
                            error = errMsg
                        }
                    }
                },
            )

            if (!isSelf) {
                TextButton(
                    onClick = onRequestDelete,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.danger, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Account & All Media", color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun UserAvatarBadge(
    displayName: String,
    avatarUrl: String?,
    imageLoader: ImageLoader,
    size: Dp,
) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(c.accentSoft)
            .border(1.dp, c.accent.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = displayName,
                imageLoader = imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = FormatUtils.initials(displayName),
                style = MaterialTheme.typography.labelMedium,
                color = c.accentInk,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SmallTagBadge(text: String, fg: Color, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val c = PiksThemeColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.muted)
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = PiksThemeColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) c.accentSoft else c.surfaceSubtle)
            .border(
                width = 1.dp,
                color = if (selected) c.accent else c.border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) c.accentInk else c.muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun MiniRuntimeBox(label: String, value: String, modifier: Modifier = Modifier) {
    val c = PiksThemeColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.surfaceSubtle.copy(alpha = 0.7f))
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.labelMedium, color = c.ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateUserDialog(
    initialQuotaGb: Int,
    onCreate: (username: String, displayName: String?, password: String, role: String, quotaBytes: Long, hideFromShareSearch: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = PiksThemeColors.current
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("user") }
    var quotaGb by remember(initialQuotaGb) { mutableStateOf(initialQuotaGb.toString()) }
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PiksTextField(value = username, onValueChange = { username = it }, label = "Username", placeholder = "e.g. sam")
                PiksTextField(value = displayName, onValueChange = { displayName = it }, label = "Display name (optional)")
                PiksTextField(value = password, onValueChange = { password = it }, label = "Password (min 8 chars)", isPassword = true)
                PiksSegmentedBar(
                    options = listOf("user" to "Standard User", "admin" to "Administrator"),
                    selected = role,
                    onSelect = { role = it },
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUOTA_PRESETS_GB.forEach { gb ->
                        PresetChip(
                            label = if (gb == 0) "Unlimited" else "$gb GB",
                            selected = quotaGb.toIntOrNull() == gb,
                            onClick = { quotaGb = gb.toString() },
                        )
                    }
                }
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
                    val qBytes = (quotaGb.toLongOrNull() ?: 0L) * BYTES_PER_GB
                    onCreate(username.trim(), displayName.trim().ifBlank { null }, password, role, qBytes, hideFromShareSearch)
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) }
        },
    )
}
