package com.piks.android.data.api

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val username: String,
    val displayName: String,
    val email: String? = null,
    val role: String, // "admin" | "user"
    val quotaBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val photoBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val serverVersion: String? = null,
    val encryptByDefault: Boolean = false,
    val autoLockMinutes: Int = 30,
    val themePreference: String = "system",
    val accentColor: String = "#448AFF",
    val gridDensity: String = "condensed",
    val albumGridColumns: Int = 3,
    val gridAspect: String = "square",
    val gridSpacing: String = "normal",
    val roundedGridCorners: Boolean = true,
    val mapTheme: String = "system",
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
    val hasVault: Boolean = false,
    val authKeyVersion: Int = 0,
    val authKdfSaltB64: String? = null,
    val hasPassword: Boolean = true,
    val requireEncryption: Boolean = true,
    val isDisabled: Boolean = false,
    val hideFromShareSearch: Boolean = false,
    val setupWizardCompleted: Boolean? = null,
    val subscriptionTier: String = "free",
    val adminGrantedQuotaBytes: Long? = null,
    val createdAt: String = "",
    val trashCount: Int = 0,
    val trashSizeBytes: Long = 0L,
    val trashRetentionDays: Int = 30,
) {
    val isAdmin: Boolean get() = role == "admin"
}

@Serializable
data class ExactDuplicateGroupDto(
    val id: String,
    val reason: String = "exact",
    val similarity: Float = 1f,
    val items: List<MediaItem> = emptyList(),
)

@Serializable
data class DuplicatesResponse(
    val groups: List<ExactDuplicateGroupDto> = emptyList(),
)

@Serializable
data class VaultKdfParams(
    val algorithm: String = "argon2id",
    val timeCost: Int = 3,
    val memoryKiB: Int = 32768,
    val parallelism: Int = 1,
)

@Serializable
data class VaultKeyBundle(
    val keyVersion: Int,
    val kdfParams: VaultKdfParams,
    val kdfSaltB64: String,
    val wrappedMasterKeyB64: String,
    val wrapIvB64: String,
    val recoveryWrappedMkB64: String? = null,
    val recoveryWrapIvB64: String? = null,
    val sharePublicKeyB64: String? = null,
    val wrappedSharePrivateKeyB64: String? = null,
    val sharePrivateKeyIvB64: String? = null,
    val updatedAt: String = "",
)

@Serializable
data class VaultSetupPayload(
    val kdfParams: VaultKdfParams,
    val kdfSaltB64: String,
    val wrappedMasterKeyB64: String,
    val wrapIvB64: String,
    val recoveryWrappedMkB64: String,
    val recoveryWrapIvB64: String,
    val sharePublicKeyB64: String? = null,
    val wrappedSharePrivateKeyB64: String? = null,
    val sharePrivateKeyIvB64: String? = null,
)

@Serializable
data class VaultRotatePassphrasePayload(
    val kdfParams: VaultKdfParams,
    val kdfSaltB64: String,
    val wrappedMasterKeyB64: String,
    val wrapIvB64: String,
)

@Immutable
@Serializable
data class MediaExifInfo(
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val lensModel: String? = null,
    val focalLength: String? = null,
    val aperture: String? = null,
    val iso: Int? = null,
    val exposureTime: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val orientation: Int? = null,
)

@Immutable
@Serializable
data class EncryptedMediaMetadata(
    val filename: String,
    val mimeType: String,
    val originalSize: Long,
    val durationSec: Double? = null,
    val exif: MediaExifInfo? = null,
    val tags: List<String> = emptyList(),
    val description: String? = null,
    val uploadQuality: String? = null, // "original" | "storage_saver"
    val savedBytes: Long? = null,
)

@Immutable
@Serializable
data class MediaItem(
    val id: String,
    val userId: String,
    val mediaType: String, // "photo" | "video"
    val isEncrypted: Boolean,
    val filename: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long,
    val encryptedSizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationSec: Double? = null,
    val takenAt: String,
    val createdAt: String,
    val isFavorite: Boolean = false,
    val hasThumb: Boolean = false,
    val storageStatus: String = "synced",
    val uploadQuality: String = "original",
    val deletedAt: String? = null,
    val exif: MediaExifInfo? = null,
    val tags: List<String> = emptyList(),
    val encryptedFileKeyB64: String? = null,
    val fileKeyIvB64: String? = null,
    val encryptedMetadataB64: String? = null,
    val metadataIvB64: String? = null,
    val cryptoVersion: Int? = null,
    val albumIds: List<String>? = null,
    val placeName: String? = null,
    val sharedEncryptedFileKeyB64: String? = null,
    val sharedFileKeyIvB64: String? = null,
    val ownerDisplayName: String? = null,
    val ownerUsername: String? = null,
) {
    val isVideo: Boolean get() = mediaType == "video"
    val effectiveSizeBytes: Long get() = encryptedSizeBytes ?: sizeBytes
}

@Serializable
data class MediaListResponse(
    val items: List<MediaItem>,
    val nextCursor: String? = null,
    val totalCount: Int = 0,
)

@Serializable
data class TimelineBucket(
    val month: String,
    val count: Int,
)

@Serializable
data class TimelineBucketsResponse(
    val buckets: List<TimelineBucket>,
)

@Immutable
@Serializable
data class WrappedAlbumShareKey(
    val wrappedAskB64: String,
    val askIvB64: String,
    val ephemeralPubB64: String,
    val askVersion: Int = 1,
)

@Immutable
@Serializable
data class AlbumMemberAvatar(
    val userId: String,
    val username: String,
    val displayName: String,
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
)

@Immutable
@Serializable
data class AlbumSummary(
    val id: String,
    val name: String,
    val description: String = "",
    val coverMediaId: String? = null,
    val coverIsEncrypted: Boolean = false,
    val itemCount: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = "",
    val isShared: Boolean = false,
    val shareCount: Int = 0,
    val hasPublicLink: Boolean = false,
    val isSharedWithMe: Boolean = false,
    val ownerId: String? = null,
    val ownerUsername: String? = null,
    val ownerDisplayName: String? = null,
    val ownerHasAvatar: Boolean? = null,
    val ownerAvatarUpdatedAt: String? = null,
    val canUpload: Boolean = true,
    val allowDownload: Boolean = true,
    val includeEncrypted: Boolean = true,
    val ownerWrappedAskB64: String? = null,
    val ownerAskIvB64: String? = null,
    val askVersion: Int = 0,
    val needsKeySync: Boolean = false,
    val recipientWrappedAsk: WrappedAlbumShareKey? = null,
    val sharedMembers: List<AlbumMemberAvatar> = emptyList(),
)

@Immutable
@Serializable
data class ShareableUser(
    val id: String,
    val username: String,
    val displayName: String,
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
    val hasVault: Boolean = false,
    val sharePublicKeyB64: String? = null,
)

@Immutable
@Serializable
data class AlbumShareRecipient(
    val id: String,
    val albumId: String,
    val userId: String,
    val username: String,
    val displayName: String,
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
    val hasVault: Boolean = false,
    val sharePublicKeyB64: String? = null,
    val canUpload: Boolean = false,
    val allowDownload: Boolean = true,
    val includeEncrypted: Boolean = false,
    val hasWrappedAsk: Boolean = false,
    val askVersion: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Immutable
@Serializable
data class AlbumPublicLink(
    val id: String,
    val albumId: String,
    val token: String,
    val label: String = "",
    val hasPassword: Boolean = false,
    val expiresAt: String? = null,
    val allowDownload: Boolean = true,
    val includeEncrypted: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Immutable
@Serializable
data class AlbumShareDetails(
    val albumId: String,
    val ownerWrappedAskB64: String? = null,
    val ownerAskIvB64: String? = null,
    val askVersion: Int = 0,
    val encryptedItemCount: Int = 0,
    val wrappedItemCount: Int = 0,
    val recipients: List<AlbumShareRecipient> = emptyList(),
    val publicLinks: List<AlbumPublicLink> = emptyList(),
)

@Serializable
data class ShareableUsersResponse(val users: List<ShareableUser> = emptyList())

@Serializable
data class AlbumShareDetailsResponse(val shares: AlbumShareDetails)

@Serializable
data class CreatePublicLinkResponse(val link: AlbumPublicLink, val shares: AlbumShareDetails)

@Serializable
data class DuplicateMatch(
    val id: String,
    val takenAt: String,
    val filename: String? = null,
    val isEncrypted: Boolean = false,
)

@Serializable
data class CheckDuplicateResponse(
    val duplicate: DuplicateMatch? = null,
)

@Serializable
data class DirectMediaUrlResponse(
    val url: String? = null,
    val expiresAt: String? = null,
    val sizeBytes: Long = 0L,
)

@Serializable
data class InitUploadPayload(
    val isEncrypted: Boolean,
    val mediaType: String,
    val filename: String? = null,
    val mimeType: String? = null,
    val totalBytes: Long,
    val originalSizeBytes: Long,
    val contentHash: String,
    val width: Int? = null,
    val height: Int? = null,
    val durationSec: Double? = null,
    val takenAt: String? = null,
    val encryptedFileKeyB64: String? = null,
    val fileKeyIvB64: String? = null,
    val encryptedMetadataB64: String? = null,
    val metadataIvB64: String? = null,
    val cryptoVersion: Int? = null,
    val albumId: String? = null,
    val uploadQuality: String? = null,
    val sharedEncryptedFileKeyB64: String? = null,
    val sharedFileKeyIvB64: String? = null,
    val sharedAskVersion: Int? = null,
)

@Serializable
data class InitUploadResponse(
    val uploadId: String,
    val chunkSize: Int,
    val uploadedBytes: Long = 0L,
    val duplicateOf: DuplicateMatch? = null,
)

@Serializable
data class UploadChunkResponse(
    val uploadedBytes: Long,
    val totalBytes: Long,
)

@Serializable
data class CompleteUploadResponse(
    val item: MediaItem,
)

@Immutable
@Serializable
data class MemoryYearGroup(
    val year: Int,
    val yearsAgo: Int,
    val items: List<MediaItem> = emptyList(),
)

@Serializable
data class MemoriesResponse(
    val month: Int = 0,
    val day: Int = 0,
    val years: List<MemoryYearGroup> = emptyList(),
)

@Serializable
data class PlacesResponse(
    val items: List<MediaItem> = emptyList(),
)

@Serializable
data class PlaceNameResponse(
    val label: String? = null,
    val establishment: String? = null,
    val addressLine: String? = null,
    val city: String? = null,
    val region: String? = null,
    val country: String? = null,
)

@Serializable
data class StorageHealthInfo(
    val driver: String,
    val target: String,
    val ok: Boolean,
    val message: String,
    val totalBytes: Long? = null,
    val usedBytes: Long? = null,
    val freeBytes: Long? = null,
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
    val checkedAt: String = "",
)

@Serializable
data class AdminUserSummary(
    val id: String,
    val username: String,
    val displayName: String,
    val role: String,
    val quotaBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val encryptByDefault: Boolean = false,
    val autoLockMinutes: Int = 30,
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
    val hasVault: Boolean = false,
    val isDisabled: Boolean = false,
    val hideFromShareSearch: Boolean = false,
    val setupWizardCompleted: Boolean = false,
    val createdAt: String = "",
    val mediaCount: Int = 0,
    val encryptedCount: Int = 0,
    val photoCount: Int = 0,
    val videoCount: Int = 0,
    val albumCount: Int = 0,
    val trashCount: Int = 0,
    val trashBytes: Long = 0L,
    val activeSessionCount: Int = 0,
    val lastActiveAt: String? = null,
)

@Serializable
data class AdminUploadTimelinePoint(
    val date: String,
    val count: Int = 0,
    val bytes: Long = 0L,
    val photos: Int = 0,
    val videos: Int = 0,
)

@Serializable
data class AdminOverviewTotals(
    val users: Int = 0,
    val activeUsers: Int = 0,
    val disabledUsers: Int = 0,
    val adminUsers: Int = 0,
    val vaultUsers: Int = 0,
    val mediaCount: Int = 0,
    val photoCount: Int = 0,
    val videoCount: Int = 0,
    val encryptedCount: Int = 0,
    val unencryptedCount: Int = 0,
    val storageSaverCount: Int = 0,
    val originalQualityCount: Int = 0,
    val usedBytes: Long = 0L,
    val photoBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val encryptedBytes: Long = 0L,
    val trashCount: Int = 0,
    val trashBytes: Long = 0L,
    val albumCount: Int = 0,
    val sharedAlbumCount: Int = 0,
    val publicLinkCount: Int = 0,
    val activeSessions: Int = 0,
    val activeUploadSessions: Int = 0,
)

@Serializable
data class AdminSystemRuntime(
    val uptimeSeconds: Long = 0L,
    val nodeVersion: String = "",
    val dbSizeBytes: Long = 0L,
    val memoryRssBytes: Long = 0L,
    val stagingBytes: Long = 0L,
    val serverTime: String = "",
)

@Serializable
data class AdminOverview(
    val totals: AdminOverviewTotals = AdminOverviewTotals(),
    val uploadTimeline: List<AdminUploadTimelinePoint> = emptyList(),
    val system: AdminSystemRuntime = AdminSystemRuntime(),
)

@Serializable
data class SystemSettings(
    val allowRegistration: Boolean = false,
    val defaultUserQuotaBytes: Long = 0L,
    val trashRetentionDays: Int = 30,
    val requireEncryption: Boolean = true,
)

@Serializable
data class LoginParamsResponse(
    val authKeyVersion: Int = 0,
    val authKdfSaltB64: String? = null,
    val kdfParams: VaultKdfParams = VaultKdfParams(),
)

@Serializable
data class ChangePasswordResponse(
    val ok: Boolean = true,
    val user: UserProfile? = null,
)

@Serializable
data class CheckMediaExistsResponse(
    val existingIds: List<String> = emptyList(),
)

@Serializable
data class EncryptedSearchIndexEntry(
    val mediaId: String,
    val modelId: String,
    val encryptedBlobB64: String,
    val ivB64: String,
    val updatedAt: String = "",
)

@Serializable
data class DecryptedSearchPayload(
    val v: Int = 1,
    val model: String,
    val vecB64: String? = null,
    val ocr: String? = null,
)

@Serializable
data class SearchIndexBatchResponse(
    val ok: Boolean = true,
    val saved: Int = 0,
    val skipped: Int = 0,
)

@Serializable
data class SearchIndexSyncResponse(
    val entries: List<EncryptedSearchIndexEntry> = emptyList(),
    val hasMore: Boolean = false,
    val serverTime: String = "",
)

@Serializable
data class PeopleSyncResponse(
    val synced: Boolean = false,
    val encryptedBlobB64: String? = null,
    val ivB64: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class PeopleSyncPutResponse(
    val ok: Boolean = true,
    val updatedAt: String = "",
)

@Serializable
data class CloudSubscriptionPlan(
    val tier: String,
    val name: String,
    val tagline: String = "",
    val quotaBytes: Long = 0L,
    val quotaLabel: String = "",
    val monthlyPriceUsd: Double = 0.0,
    val yearlyPriceUsd: Double = 0.0,
    val highlights: List<String> = emptyList(),
    val recommended: Boolean = false,
)

@Serializable
data class SetupStatusResponse(
    val needsSetup: Boolean,
    val allowRegistration: Boolean,
    val cloudMode: Boolean = false,
    val oauthProviders: List<String> = emptyList(),
    val appleServiceId: String? = null,
    val googleClientId: String? = null,
    val googleIosClientId: String? = null,
    val freeQuotaBytes: Long = 0L,
    val defaultUserQuotaBytes: Long = 0L,
    val requireEncryption: Boolean = true,
    val plans: List<CloudSubscriptionPlan> = emptyList(),
) {
    fun effectiveFreeQuotaBytes(): Long =
        if (defaultUserQuotaBytes > 0L) defaultUserQuotaBytes else freeQuotaBytes

    fun freeQuotaSubtitle(): String {
        val bytes = effectiveFreeQuotaBytes()
        if (bytes <= 0L) return "Includes free encrypted storage"
        return "Includes ${formatCompactQuota(bytes)} free encrypted storage"
    }

    companion object {
        fun formatCompactQuota(bytes: Long): String {
            if (bytes <= 0L) return "Unlimited"
            val tb = 1024L * 1024L * 1024L * 1024L
            val gb = 1024L * 1024L * 1024L
            val mb = 1024L * 1024L
            return when {
                bytes >= tb -> formatOneDecimal(bytes.toDouble() / tb.toDouble(), "TB")
                bytes >= gb -> formatOneDecimal(bytes.toDouble() / gb.toDouble(), "GB")
                else -> "${maxOf(1L, bytes / mb)} MB"
            }
        }

        private fun formatOneDecimal(value: Double, unit: String): String {
            val rounded = kotlin.math.round(value * 10.0) / 10.0
            val text = if (rounded == rounded.toLong().toDouble()) {
                rounded.toLong().toString()
            } else {
                rounded.toString()
            }
            return "$text $unit"
        }
    }
}

@Serializable
data class OAuthAuthResponse(
    val user: UserProfile,
    val isNewUser: Boolean = false,
)

@Serializable
data class HealthResponse(
    val status: String,
    val driver: String = "filesystem",
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
)

@Serializable
data class UserResponse(val user: UserProfile)

@Serializable
data class VaultBundleResponse(val bundle: VaultKeyBundle? = null)

@Serializable
data class MediaItemResponse(val item: MediaItem)

@Serializable
data class AlbumsResponse(
    val albums: List<AlbumSummary> = emptyList(),
    val sharedAlbums: List<AlbumSummary> = emptyList(),
)

@Serializable
data class AlbumResponse(val album: AlbumSummary)

@Serializable
data class AddAlbumItemsResponse(
    val ok: Boolean = true,
    val added: Int = 0,
    val addedIds: List<String>? = null,
    val album: AlbumSummary,
)

object AlbumAddFeedbackFormatter {
    data class SelectedItem(
        val id: String,
        val mediaType: String, // "photo" | "video"
        val alreadyInAlbumLocally: Boolean,
    )

    /**
     * Formats a concise add-to-album toast naming only the photos/videos that were actually added
     * and reporting how many duplicates were already in the album.
     */
    fun format(
        albumName: String?,
        selectedItems: List<SelectedItem>,
        totalRequested: Int,
        serverAdded: Int,
        serverAddedIds: List<String>? = null,
    ): String {
        val total = maxOf(totalRequested, selectedItems.size)
        val addedCount = serverAdded.coerceIn(0, total)
        val duplicateCount = (total - addedCount).coerceAtLeast(0)
        val trimmedName = albumName?.trim().orEmpty()
        val targetLabel = if (trimmedName.isEmpty()) "album" else "\"$trimmedName\""

        if (addedCount == 0) {
            return if (duplicateCount <= 1) {
                "Already in $targetLabel"
            } else {
                "$duplicateCount already in $targetLabel"
            }
        }

        var addedPhotos = 0
        var addedVideos = 0

        if (serverAddedIds != null && serverAddedIds.size == addedCount) {
            val idSet = serverAddedIds.toSet()
            val matched = selectedItems.filter { it.id in idSet }
            if (matched.size == addedCount) {
                addedPhotos = matched.count { it.mediaType != "video" }
                addedVideos = matched.count { it.mediaType == "video" }
            }
        } else if (addedCount == total && selectedItems.size == total) {
            addedPhotos = selectedItems.count { it.mediaType != "video" }
            addedVideos = selectedItems.count { it.mediaType == "video" }
        } else {
            val localNew = selectedItems.filter { !it.alreadyInAlbumLocally }
            if (localNew.size == addedCount) {
                addedPhotos = localNew.count { it.mediaType != "video" }
                addedVideos = localNew.count { it.mediaType == "video" }
            } else if (selectedItems.isNotEmpty() && selectedItems.all { it.mediaType != "video" }) {
                addedPhotos = addedCount
            } else if (selectedItems.isNotEmpty() && selectedItems.all { it.mediaType == "video" }) {
                addedVideos = addedCount
            }
        }

        val addedSummary = when {
            addedPhotos > 0 && addedVideos > 0 -> {
                val pLabel = if (addedPhotos == 1) "photo" else "photos"
                val vLabel = if (addedVideos == 1) "video" else "videos"
                "$addedPhotos $pLabel and $addedVideos $vLabel"
            }
            addedPhotos > 0 -> "$addedPhotos ${if (addedPhotos == 1) "photo" else "photos"}"
            addedVideos > 0 -> "$addedVideos ${if (addedVideos == 1) "video" else "videos"}"
            else -> "$addedCount ${if (addedCount == 1) "item" else "items"}"
        }

        return if (duplicateCount > 0) {
            "Added $addedSummary to $targetLabel ($duplicateCount already in album)"
        } else {
            "Added $addedSummary to $targetLabel"
        }
    }
}

@Serializable
data class OkResponse(val ok: Boolean = true)

@Serializable
data class DeleteMediaResponse(val ok: Boolean, val permanent: Boolean)

@Serializable
data class BulkActionResponse(val ok: Boolean, val affected: Int)

@Serializable
data class EmptyTrashResponse(val ok: Boolean, val deleted: Int)

@Immutable
@Serializable
data class EmptyTrashJobStatus(
    val jobId: String,
    val status: String, // "running" | "completed" | "failed"
    val total: Int = 0,
    val deleted: Int = 0,
    val failed: Int = 0,
    val totalBytes: Long = 0L,
    val freedBytes: Long = 0L,
    val currentItemName: String? = null,
    val error: String? = null,
    val startedAt: String = "",
    val completedAt: String? = null,
) {
    val isRunning: Boolean get() = status == "running"
    val doneCount: Int get() = deleted + failed
    val progressPct: Int
        get() = if (total > 0) ((doneCount * 100) / total).coerceIn(0, 100) else 100
}

@Serializable
data class StartEmptyTrashResponse(val ok: Boolean = true, val job: EmptyTrashJobStatus)

@Serializable
data class EmptyTrashStatusResponse(val job: EmptyTrashJobStatus? = null)

@Serializable
data class AdminOverviewResponse(val overview: AdminOverview)

@Serializable
data class AdminRevokeSessionsResponse(val ok: Boolean = true, val revoked: Int = 0)

@Serializable
data class AdminUsersResponse(val users: List<AdminUserSummary>)

@Serializable
data class AdminUserResponse(val user: AdminUserSummary)

@Serializable
data class AdminStorageResponse(val storage: StorageHealthInfo)

@Serializable
data class AdminRetrySyncResponse(val ok: Boolean, val queued: Int)

@Serializable
data class AdminSettingsResponse(val settings: SystemSettings)

@Serializable
data class ApiErrorBody(
    val error: String? = null,
    val code: String? = null,
    val expectedOffset: Long? = null,
)

// --- Shared Album Comments, Replies, Reactions & Notifications ---

@Immutable
@Serializable
data class AlbumCommentReaction(
    val emoji: String,
    val count: Int = 0,
    val userIds: List<String> = emptyList(),
    val reactedByMe: Boolean = false,
)

@Immutable
@Serializable
data class AlbumComment(
    val id: String,
    val albumId: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val hasAvatar: Boolean = false,
    val avatarUpdatedAt: String? = null,
    val body: String = "",
    val parentId: String? = null,
    val replyToDisplayName: String? = null,
    val replyToBody: String? = null,
    val mediaId: String? = null,
    val mediaIsEncrypted: Boolean = false,
    val reactions: List<AlbumCommentReaction> = emptyList(),
    val createdAt: String = "",
    val updatedAt: String? = null,
)

@Serializable
data class AlbumCommentsResponse(
    val comments: List<AlbumComment> = emptyList(),
    val unreadCount: Int = 0,
    /** Delivered / seen watermarks of the other album members (server v0.1.12+). */
    val receipts: List<AlbumChatReceipt> = emptyList(),
)

@Immutable
@Serializable
data class AlbumChatReceipt(
    val userId: String = "",
    val displayName: String = "",
    val deliveredAt: String? = null,
    val readAt: String? = null,
)

@Serializable
data class AlbumCommentResponse(val comment: AlbumComment)

@Immutable
@Serializable
data class AlbumActivityNotification(
    val id: String,
    val type: String = "album_comment", // album_comment | album_reply | album_reaction | system_test
    val albumId: String = "",
    val albumName: String = "Shared Album",
    val commentId: String? = null,
    val mediaId: String? = null,
    val actorUserId: String = "",
    val actorDisplayName: String = "Member",
    val messagePreview: String = "",
    val isRead: Boolean = false,
    val createdAt: String = "",
)

@Serializable
data class NotificationsResponse(
    val notifications: List<AlbumActivityNotification> = emptyList(),
    val unreadCount: Int = 0,
)

@Serializable
data class TestNotificationResponse(
    val ok: Boolean = false,
    val liveConnections: Int = 0,
    val delivered: Boolean = false,
)

@Serializable
data class RealtimeServerEvent(
    val type: String = "",
    val albumId: String? = null,
    val comment: AlbumComment? = null,
    val commentId: String? = null,
    val notification: AlbumActivityNotification? = null,
    // typing
    val userId: String? = null,
    val displayName: String? = null,
    val typing: Boolean? = null,
    // chat_receipt
    val receipt: AlbumChatReceipt? = null,
)
