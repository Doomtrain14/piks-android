package com.piks.android.data.api

import com.piks.android.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

class ApiException(
    val status: Int,
    override val message: String,
    val code: String? = null,
    val expectedOffset: Long? = null,
) : IOException(message)

/**
 * Full HTTP client for the Piks Fastify backend API.
 * Mirrors frontend/src/api/client.ts with OkHttp session cookies and streaming Range fetches.
 */
class PiksApiClient(
    val okHttpClient: OkHttpClient,
    private val baseUrlProvider: () -> String,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val octetStreamType = "application/octet-stream".toMediaType()

    /** Cookie-free HTTP/2 client for direct presigned S3/R2 requests (never leaks session cookies). */
    private val directOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .build()

    /**
     * Long-lived SSE streaming client. The server sends a heartbeat every 25 s, so a 75 s read
     * timeout detects silently dropped connections (e.g. Wi-Fi ↔ mobile switches) and reconnects.
     */
    private val sseOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private data class CachedDirectUrl(
        val url: String?, // null = negative cache (staging/non-S3)
        val expiresAtMs: Long,
    )

    private val directUrlCache = ConcurrentHashMap<String, CachedDirectUrl>()

    fun baseUrl(): String = SettingsStore.normalizeServerUrl(baseUrlProvider())

    fun mediaBlobUrl(mediaId: String, download: Boolean = false): String {
        val base = "${baseUrl()}/api/media/${encodeSegment(mediaId)}/blob"
        return if (download) "$base?download=1" else base
    }

    fun mediaThumbUrl(mediaId: String): String =
        "${baseUrl()}/api/media/${encodeSegment(mediaId)}/thumb"

    fun userAvatarUrl(userId: String, version: String? = null): String {
        val base = "${baseUrl()}/api/auth/avatar/${encodeSegment(userId)}"
        return if (!version.isNullOrBlank()) "$base?v=${encodeSegment(version)}" else base
    }

    // --- Health & Auth ---

    suspend fun getHealth(overrideBaseUrl: String? = null): HealthResponse =
        requestJson("GET", "/api/health", serializer = HealthResponse.serializer(), overrideBaseUrl = overrideBaseUrl)

    suspend fun getSetupStatus(overrideBaseUrl: String? = null): SetupStatusResponse =
        requestJson("GET", "/api/auth/setup-status", serializer = SetupStatusResponse.serializer(), overrideBaseUrl = overrideBaseUrl)

    suspend fun getLoginParams(username: String, overrideBaseUrl: String? = null): LoginParamsResponse =
        requestJson(
            "GET",
            "/api/auth/login-params?username=${encodeSegment(username)}",
            serializer = LoginParamsResponse.serializer(),
            overrideBaseUrl = overrideBaseUrl,
        )

    suspend fun register(
        username: String,
        displayName: String?,
        password: String,
        authKeyVersion: Int? = null,
        authKdfSaltB64: String? = null,
        vaultSetup: VaultSetupPayload? = null,
    ): UserProfile {
        val body = buildJsonObject {
            put("username", username)
            if (!displayName.isNullOrBlank()) put("displayName", displayName)
            put("password", password)
            authKeyVersion?.let { put("authKeyVersion", it) }
            authKdfSaltB64?.let { put("authKdfSaltB64", it) }
            vaultSetup?.let { put("vaultSetup", json.encodeToJsonElement(VaultSetupPayload.serializer(), it)) }
        }
        return requestJson("POST", "/api/auth/register", body, UserResponse.serializer()).user
    }

    suspend fun login(username: String, password: String): UserProfile {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
        }
        return requestJson("POST", "/api/auth/login", body, UserResponse.serializer()).user
    }

    suspend fun migrateSplitKey(
        currentPassword: String,
        newPassword: String,
        authKdfSaltB64: String,
        vaultSetup: VaultSetupPayload? = null,
        vaultRotate: VaultRotatePassphrasePayload? = null,
    ): UserProfile {
        val body = buildJsonObject {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
            put("authKdfSaltB64", authKdfSaltB64)
            vaultSetup?.let { put("vaultSetup", json.encodeToJsonElement(VaultSetupPayload.serializer(), it)) }
            vaultRotate?.let { put("vaultRotate", json.encodeToJsonElement(VaultRotatePassphrasePayload.serializer(), it)) }
        }
        return requestJson("POST", "/api/auth/migrate-split-key", body, UserResponse.serializer()).user
    }

    suspend fun oauthApple(idToken: String, nonce: String?, displayName: String?): OAuthAuthResponse {
        val body = buildJsonObject {
            put("idToken", idToken)
            if (!nonce.isNullOrBlank()) put("nonce", nonce)
            if (!displayName.isNullOrBlank()) put("displayName", displayName)
        }
        return requestJson("POST", "/api/auth/oauth/apple", body, OAuthAuthResponse.serializer())
    }

    suspend fun oauthGoogle(idToken: String, displayName: String?): OAuthAuthResponse {
        val body = buildJsonObject {
            put("idToken", idToken)
            if (!displayName.isNullOrBlank()) put("displayName", displayName)
        }
        return requestJson("POST", "/api/auth/oauth/google", body, OAuthAuthResponse.serializer())
    }

    suspend fun logout() {
        requestJson("POST", "/api/auth/logout", buildJsonObject {}, OkResponse.serializer())
    }

    suspend fun me(): UserProfile =
        requestJson("GET", "/api/auth/me", serializer = UserResponse.serializer()).user

    suspend fun updateProfile(
        displayName: String? = null,
        encryptByDefault: Boolean? = null,
        autoLockMinutes: Int? = null,
        themePreference: String? = null,
        accentColor: String? = null,
        gridDensity: String? = null,
        albumGridColumns: Int? = null,
        gridAspect: String? = null,
        gridSpacing: String? = null,
        roundedGridCorners: Boolean? = null,
        mapTheme: String? = null,
        setupWizardCompleted: Boolean? = null,
    ): UserProfile {
        val body = buildJsonObject {
            displayName?.let { put("displayName", it) }
            encryptByDefault?.let { put("encryptByDefault", it) }
            autoLockMinutes?.let { put("autoLockMinutes", it) }
            themePreference?.let { put("themePreference", it) }
            accentColor?.let { put("accentColor", it) }
            gridDensity?.let { put("gridDensity", it) }
            albumGridColumns?.let { put("albumGridColumns", it) }
            gridAspect?.let { put("gridAspect", it) }
            gridSpacing?.let { put("gridSpacing", it) }
            roundedGridCorners?.let { put("roundedGridCorners", it) }
            mapTheme?.let { put("mapTheme", it) }
            setupWizardCompleted?.let { put("setupWizardCompleted", it) }
        }
        return requestJson("PATCH", "/api/auth/profile", body, UserResponse.serializer()).user
    }

    suspend fun uploadAvatar(bytes: ByteArray): UserProfile = withContext(Dispatchers.IO) {
        val url = "${baseUrl()}/api/auth/avatar"
        val req = Request.Builder()
            .url(url)
            .put(bytes.toRequestBody(octetStreamType))
            .build()
        executeAndParse(req, UserResponse.serializer()).user
    }

    suspend fun deleteAvatar(): UserProfile =
        requestJson("DELETE", "/api/auth/avatar", serializer = UserResponse.serializer()).user

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        authKeyVersion: Int? = null,
        authKdfSaltB64: String? = null,
        vaultRotate: VaultRotatePassphrasePayload? = null,
    ): UserProfile? {
        val body = buildJsonObject {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
            authKeyVersion?.let { put("authKeyVersion", it) }
            authKdfSaltB64?.let { put("authKdfSaltB64", it) }
            vaultRotate?.let { put("vaultRotate", json.encodeToJsonElement(VaultRotatePassphrasePayload.serializer(), it)) }
        }
        return requestJson("POST", "/api/auth/change-password", body, ChangePasswordResponse.serializer()).user
    }

    // --- Vault ---

    suspend fun getVaultKeyBundle(): VaultKeyBundle? =
        requestJson("GET", "/api/vault/key-bundle", serializer = VaultBundleResponse.serializer()).bundle

    suspend fun setupVault(payload: VaultSetupPayload): VaultKeyBundle {
        val raw = json.encodeToString(VaultSetupPayload.serializer(), payload)
        return requestJsonRaw("POST", "/api/vault/setup", raw, VaultBundleResponse.serializer()).bundle
            ?: throw ApiException(500, "Missing vault bundle in response")
    }

    suspend fun rotateVaultPassphrase(payload: VaultRotatePassphrasePayload): VaultKeyBundle {
        val raw = json.encodeToString(VaultRotatePassphrasePayload.serializer(), payload)
        return requestJsonRaw("PUT", "/api/vault/passphrase", raw, VaultBundleResponse.serializer()).bundle
            ?: throw ApiException(500, "Missing vault bundle in response")
    }

    suspend fun putVaultShareKeypair(
        sharePublicKeyB64: String,
        wrappedSharePrivateKeyB64: String,
        sharePrivateKeyIvB64: String,
    ): VaultKeyBundle {
        val body = buildJsonObject {
            put("sharePublicKeyB64", sharePublicKeyB64)
            put("wrappedSharePrivateKeyB64", wrappedSharePrivateKeyB64)
            put("sharePrivateKeyIvB64", sharePrivateKeyIvB64)
        }
        return requestJson("PUT", "/api/vault/share-keypair", body, VaultBundleResponse.serializer()).bundle
            ?: throw ApiException(500, "Server returned empty vault bundle")
    }

    // --- Uploads ---

    suspend fun checkDuplicate(contentHash: String): DuplicateMatch? {
        val body = buildJsonObject { put("contentHash", contentHash) }
        return requestJson("POST", "/api/uploads/check-duplicate", body, CheckDuplicateResponse.serializer()).duplicate
    }

    suspend fun initUpload(payload: InitUploadPayload): InitUploadResponse {
        val raw = json.encodeToString(InitUploadPayload.serializer(), payload)
        return requestJsonRaw("POST", "/api/uploads/init", raw, InitUploadResponse.serializer())
    }

    suspend fun uploadChunk(
        uploadId: String,
        offset: Long,
        bytes: ByteArray,
        length: Int = bytes.size,
    ): UploadChunkResponse = withContext(Dispatchers.IO) {
        val url = "${baseUrl()}/api/uploads/${encodeSegment(uploadId)}/chunk?offset=$offset"
        val req = Request.Builder()
            .url(url)
            .put(bytes.toRequestBody(octetStreamType, 0, length))
            .build()
        executeAndParse(req, UploadChunkResponse.serializer())
    }

    suspend fun uploadEncryptedThumb(uploadId: String, bytes: ByteArray): OkResponse =
        withContext(Dispatchers.IO) {
            val url = "${baseUrl()}/api/uploads/${encodeSegment(uploadId)}/thumb"
            val req = Request.Builder()
                .url(url)
                .put(bytes.toRequestBody(octetStreamType))
                .build()
            executeAndParse(req, OkResponse.serializer())
        }

    suspend fun completeUpload(uploadId: String): MediaItem =
        requestJson(
            "POST",
            "/api/uploads/${encodeSegment(uploadId)}/complete",
            buildJsonObject {},
            CompleteUploadResponse.serializer(),
        ).item

    suspend fun abortUpload(uploadId: String) {
        requestJson("DELETE", "/api/uploads/${encodeSegment(uploadId)}", serializer = OkResponse.serializer())
    }

    // --- Media ---

    suspend fun listMedia(
        cursor: String? = null,
        limit: Int = 120,
        type: String? = null,
        encrypted: String? = null,
        favorite: Boolean = false,
        trash: Boolean = false,
        albumId: String? = null,
        query: String? = null,
        from: String? = null,
        to: String? = null,
        sort: String? = null,
    ): MediaListResponse {
        val base = "${baseUrl()}/api/media".toHttpUrlOrNull()
            ?: throw ApiException(0, "Invalid server URL")
        val urlBuilder = base.newBuilder()
        if (!cursor.isNullOrBlank()) urlBuilder.addQueryParameter("cursor", cursor)
        urlBuilder.addQueryParameter("limit", limit.toString())
        if (!type.isNullOrBlank()) urlBuilder.addQueryParameter("type", type)
        if (!encrypted.isNullOrBlank()) urlBuilder.addQueryParameter("encrypted", encrypted)
        if (favorite) urlBuilder.addQueryParameter("favorite", "true")
        if (trash) urlBuilder.addQueryParameter("trash", "true")
        if (!albumId.isNullOrBlank()) urlBuilder.addQueryParameter("albumId", albumId)
        if (!query.isNullOrBlank()) urlBuilder.addQueryParameter("q", query)
        if (!from.isNullOrBlank()) urlBuilder.addQueryParameter("from", from)
        if (!to.isNullOrBlank()) urlBuilder.addQueryParameter("to", to)
        if (!sort.isNullOrBlank()) urlBuilder.addQueryParameter("sort", sort)

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        return withContext(Dispatchers.IO) { executeAndParse(req, MediaListResponse.serializer()) }
    }

    suspend fun getDuplicates(): DuplicatesResponse =
        requestJson("GET", "/api/media/duplicates", serializer = DuplicatesResponse.serializer())

    suspend fun getTimelineBuckets(): List<TimelineBucket> =
        requestJson("GET", "/api/media/timeline-buckets", serializer = TimelineBucketsResponse.serializer()).buckets

    suspend fun getMemories(month: Int, day: Int, year: Int): MemoriesResponse {
        val base = "${baseUrl()}/api/media/memories".toHttpUrlOrNull()
            ?: throw ApiException(0, "Invalid server URL")
        val url = base.newBuilder()
            .addQueryParameter("month", month.toString())
            .addQueryParameter("day", day.toString())
            .addQueryParameter("year", year.toString())
            .build()
        val req = Request.Builder().url(url).get().build()
        return withContext(Dispatchers.IO) { executeAndParse(req, MemoriesResponse.serializer()) }
    }

    suspend fun getPlacesMedia(): List<MediaItem> =
        requestJson("GET", "/api/media/places", serializer = PlacesResponse.serializer()).items

    suspend fun getPlaceName(lat: Double, lng: Double, detail: String = "poi"): PlaceNameResponse {
        val base = "${baseUrl()}/api/media/place-name".toHttpUrlOrNull()
            ?: throw ApiException(0, "Invalid server URL")
        val url = base.newBuilder()
            .addQueryParameter("lat", String.format(java.util.Locale.US, "%.5f", lat))
            .addQueryParameter("lng", String.format(java.util.Locale.US, "%.5f", lng))
            .addQueryParameter("detail", detail)
            .build()
        val req = Request.Builder().url(url).get().build()
        return withContext(Dispatchers.IO) { executeAndParse(req, PlaceNameResponse.serializer()) }
    }

    suspend fun getMedia(id: String): MediaItem =
        requestJson("GET", "/api/media/${encodeSegment(id)}", serializer = MediaItemResponse.serializer()).item

    suspend fun updateMedia(
        id: String,
        isFavorite: Boolean? = null,
        tags: List<String>? = null,
        encryptedMetadataB64: String? = null,
        metadataIvB64: String? = null,
    ): MediaItem {
        val body = buildJsonObject {
            isFavorite?.let { put("isFavorite", it) }
            tags?.let { list ->
                put("tags", buildJsonArray { list.forEach { add(JsonPrimitive(it)) } })
            }
            encryptedMetadataB64?.let { put("encryptedMetadataB64", it) }
            metadataIvB64?.let { put("metadataIvB64", it) }
        }
        return requestJson("PATCH", "/api/media/${encodeSegment(id)}", body, MediaItemResponse.serializer()).item
    }

    suspend fun updateEncryptedThumb(mediaId: String, bytes: ByteArray): OkResponse =
        withContext(Dispatchers.IO) {
            val url = "${baseUrl()}/api/media/${encodeSegment(mediaId)}/thumb"
            val req = Request.Builder()
                .url(url)
                .put(bytes.toRequestBody(octetStreamType))
                .build()
            executeAndParse(req, OkResponse.serializer())
        }

    suspend fun deleteMedia(
        id: String,
        permanent: Boolean = false,
        password: String? = null,
        vaultUnlocked: Boolean = false,
    ): DeleteMediaResponse {
        val path = "/api/media/${encodeSegment(id)}" + if (permanent) "?permanent=true" else ""
        val body = if (password != null || vaultUnlocked) {
            buildJsonObject {
                password?.let { put("password", it) }
                if (vaultUnlocked) put("vaultUnlocked", true)
            }
        } else {
            null
        }
        return requestJson("DELETE", path, body, DeleteMediaResponse.serializer())
    }

    suspend fun bulkMediaAction(
        ids: List<String>,
        action: String,
        password: String? = null,
        vaultUnlocked: Boolean = false,
    ): BulkActionResponse {
        val body = buildJsonObject {
            put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
            put("action", action)
            password?.let { put("password", it) }
            if (vaultUnlocked) put("vaultUnlocked", true)
        }
        return requestJson("POST", "/api/media/bulk", body, BulkActionResponse.serializer())
    }

    suspend fun emptyTrash(
        password: String? = null,
        vaultUnlocked: Boolean = false,
    ): EmptyTrashResponse {
        val body = buildJsonObject {
            password?.let { put("password", it) }
            if (vaultUnlocked) put("vaultUnlocked", true)
        }
        return requestJson("POST", "/api/media/trash/empty", body, EmptyTrashResponse.serializer())
    }

    suspend fun startEmptyTrash(
        password: String? = null,
        vaultUnlocked: Boolean = false,
    ): EmptyTrashJobStatus {
        val body = buildJsonObject {
            password?.let { put("password", it) }
            if (vaultUnlocked) put("vaultUnlocked", true)
        }
        return requestJson("POST", "/api/media/trash/empty/start", body, StartEmptyTrashResponse.serializer()).job
    }

    suspend fun getEmptyTrashStatus(): EmptyTrashJobStatus? =
        requestJson("GET", "/api/media/trash/empty/status", serializer = EmptyTrashStatusResponse.serializer()).job

    suspend fun checkMediaExists(ids: List<String>): Set<String> {
        if (ids.isEmpty()) return emptySet()
        val body = buildJsonObject {
            put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
        }
        return requestJson("POST", "/api/media/check-exists", body, CheckMediaExistsResponse.serializer())
            .existingIds
            .toSet()
    }

    // --- Zero-Knowledge Encrypted Smart Search Index Sync ---

    suspend fun putSearchIndexBatch(entries: List<EncryptedSearchIndexEntry>): SearchIndexBatchResponse {
        if (entries.isEmpty()) return SearchIndexBatchResponse(ok = true, saved = 0, skipped = 0)
        val body = buildJsonObject {
            put(
                "entries",
                buildJsonArray {
                    entries.forEach { e ->
                        add(
                            buildJsonObject {
                                put("mediaId", e.mediaId)
                                put("modelId", e.modelId)
                                put("encryptedBlobB64", e.encryptedBlobB64)
                                put("ivB64", e.ivB64)
                            },
                        )
                    }
                },
            )
        }
        return requestJson("PUT", "/api/media/search-index/batch", body, SearchIndexBatchResponse.serializer())
    }

    suspend fun getSearchIndex(since: String? = null, limit: Int = 500): SearchIndexSyncResponse {
        val base = "${baseUrl()}/api/media/search-index".toHttpUrlOrNull()
            ?: throw ApiException(0, "Invalid server URL")
        val urlBuilder = base.newBuilder().addQueryParameter("limit", limit.coerceIn(1, 1000).toString())
        if (!since.isNullOrBlank()) {
            urlBuilder.addQueryParameter("since", since)
        }
        val req = Request.Builder().url(urlBuilder.build()).get().build()
        return withContext(Dispatchers.IO) { executeAndParse(req, SearchIndexSyncResponse.serializer()) }
    }

    suspend fun deleteSearchIndex() {
        requestJson("DELETE", "/api/media/search-index", serializer = OkResponse.serializer())
    }

    // --- Zero-Knowledge Encrypted People Sync ---

    suspend fun getPeopleSync(): PeopleSyncResponse =
        requestJson("GET", "/api/media/people-sync", serializer = PeopleSyncResponse.serializer())

    suspend fun putPeopleSync(encryptedBlobB64: String, ivB64: String): PeopleSyncPutResponse {
        val body = buildJsonObject {
            put("encryptedBlobB64", encryptedBlobB64)
            put("ivB64", ivB64)
        }
        return requestJson("PUT", "/api/media/people-sync", body, PeopleSyncPutResponse.serializer())
    }

    suspend fun deletePeopleSync() {
        requestJson("DELETE", "/api/media/people-sync", serializer = OkResponse.serializer())
    }

    // --- Raw binary fetches (used for decryption, downloads & ExoPlayer streaming) ---

    suspend fun fetchBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, "HTTP ${resp.code} fetching media")
            }
            resp.body?.bytes() ?: ByteArray(0)
        }
    }

    fun getDirectMediaUrlBlocking(mediaId: String): String? {
        val now = System.currentTimeMillis()
        directUrlCache[mediaId]?.let { cached ->
            if (now < cached.expiresAtMs - 60_000L) {
                return cached.url
            }
        }

        val url = "${baseUrl()}/api/media/${encodeSegment(mediaId)}/direct-url"
        val req = Request.Builder().url(url).get().build()
        return try {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    // Older server or unavailable: short negative cache so we don't spam /direct-url
                    directUrlCache[mediaId] = CachedDirectUrl(null, now + 90_000L)
                    return null
                }
                val body = resp.body?.string() ?: return null
                val parsed = json.decodeFromString(DirectMediaUrlResponse.serializer(), body)
                if (parsed.url.isNullOrBlank()) {
                    directUrlCache[mediaId] = CachedDirectUrl(null, now + 90_000L)
                    null
                } else {
                    val expMs = parsed.expiresAt?.let {
                        try {
                            Instant.parse(it).toEpochMilli()
                        } catch (_: Exception) {
                            null
                        }
                    } ?: (now + 12 * 60_000L)
                    if (directUrlCache.size > 128) directUrlCache.clear()
                    directUrlCache[mediaId] = CachedDirectUrl(parsed.url, expMs)
                    parsed.url
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun invalidateDirectMediaUrl(mediaId: String) {
        directUrlCache.remove(mediaId)
    }

    fun fetchByteRangeWithDirectFallbackBlocking(
        mediaId: String,
        fallbackUrl: String,
        start: Long,
        end: Long,
    ): ByteArray {
        val directUrl = getDirectMediaUrlBlocking(mediaId)
        if (!directUrl.isNullOrBlank()) {
            try {
                return fetchByteRangeWithClientBlocking(directOkHttpClient, directUrl, start, end)
            } catch (e: ApiException) {
                if (e.status == 401 || e.status == 403 || e.status == 404) {
                    invalidateDirectMediaUrl(mediaId)
                }
                // Fall back seamlessly to authenticated VPS /blob endpoint
            } catch (_: IOException) {
                invalidateDirectMediaUrl(mediaId)
            }
        }
        return fetchByteRangeWithClientBlocking(okHttpClient, fallbackUrl, start, end)
    }

    fun <T> openMediaStreamWithDirectFallbackBlocking(
        mediaId: String,
        fallbackUrl: String,
        onResponse: (body: okhttp3.ResponseBody, viaDirectUrl: Boolean) -> T,
    ): T {
        val directUrl = getDirectMediaUrlBlocking(mediaId)
        if (!directUrl.isNullOrBlank()) {
            try {
                val directReq = Request.Builder().url(directUrl).get().build()
                directOkHttpClient.newCall(directReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body ?: throw IllegalStateException("Empty response body")
                        return onResponse(body, true)
                    }
                    if (resp.code == 401 || resp.code == 403 || resp.code == 404) {
                        invalidateDirectMediaUrl(mediaId)
                    }
                }
            } catch (_: Exception) {
                invalidateDirectMediaUrl(mediaId)
            }
        }
        val req = Request.Builder().url(fallbackUrl).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, "HTTP ${resp.code} downloading media")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            return onResponse(body, false)
        }
    }

    suspend fun fetchBytesWithProgressDirect(
        mediaId: String,
        fallbackUrl: String,
        expectedTotalBytes: Long = -1L,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): ByteArray = withContext(Dispatchers.IO) {
        val directUrl = getDirectMediaUrlBlocking(mediaId)
        if (!directUrl.isNullOrBlank()) {
            try {
                return@withContext executeBytesWithProgress(
                    directOkHttpClient,
                    directUrl,
                    expectedTotalBytes,
                    onProgress,
                )
            } catch (_: Exception) {
                invalidateDirectMediaUrl(mediaId)
            }
        }
        executeBytesWithProgress(okHttpClient, fallbackUrl, expectedTotalBytes, onProgress)
    }

    suspend fun fetchBytesWithProgress(
        url: String,
        expectedTotalBytes: Long = -1L,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): ByteArray = withContext(Dispatchers.IO) {
        executeBytesWithProgress(okHttpClient, url, expectedTotalBytes, onProgress)
    }

    private fun executeBytesWithProgress(
        client: OkHttpClient,
        url: String,
        expectedTotalBytes: Long,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): ByteArray {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, "HTTP ${resp.code} fetching media")
            }
            val body = resp.body ?: return ByteArray(0)
            val contentLength = body.contentLength().let { if (it > 0L) it else expectedTotalBytes }
            val out = ByteArrayOutputStream(
                if (contentLength in 1L..(16L * 1024L * 1024L)) contentLength.toInt() else 64 * 1024,
            )
            val buffer = ByteArray(32 * 1024)
            var totalRead = 0L
            var lastReported = 0L
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    totalRead += read.toLong()
                    if (totalRead - lastReported >= 32 * 1024 || (contentLength > 0 && totalRead >= contentLength)) {
                        lastReported = totalRead
                        onProgress(totalRead, contentLength)
                    }
                }
            }
            onProgress(totalRead, if (contentLength > 0) contentLength else totalRead)
            return out.toByteArray()
        }
    }

    fun fetchByteRangeBlocking(url: String, start: Long, end: Long): ByteArray =
        fetchByteRangeWithClientBlocking(okHttpClient, url, start, end)

    private fun fetchByteRangeWithClientBlocking(
        client: OkHttpClient,
        url: String,
        start: Long,
        end: Long,
    ): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=$start-$end")
            .header("Accept-Encoding", "identity")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code != 206 && resp.code != 200) {
                throw ApiException(resp.code, "HTTP ${resp.code} fetching byte range $start-$end")
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (resp.code == 200 && bytes.size.toLong() > (end - start + 1L)) {
                val safeStart = start.toInt().coerceIn(0, bytes.size)
                val safeEndExclusive = (end + 1L).toInt().coerceIn(safeStart, bytes.size)
                return bytes.copyOfRange(safeStart, safeEndExclusive)
            }
            return bytes
        }
    }

    // --- Albums ---

    suspend fun listAlbums(): List<AlbumSummary> =
        requestJson("GET", "/api/albums", serializer = AlbumsResponse.serializer()).albums

    suspend fun listAlbumsWithShared(): AlbumsResponse =
        requestJson("GET", "/api/albums", serializer = AlbumsResponse.serializer())

    suspend fun leaveSharedAlbum(albumId: String) {
        requestJson("DELETE", "/api/albums/${encodeSegment(albumId)}/leave", serializer = OkResponse.serializer())
    }

    // --- Album Sharing ---

    suspend fun searchShareableUsers(query: String = ""): List<ShareableUser> {
        val base = "${baseUrl()}/api/users/shareable".toHttpUrlOrNull()
            ?: throw ApiException(0, "Invalid server URL")
        val url = if (query.isNotBlank()) {
            base.newBuilder().addQueryParameter("q", query.trim()).build()
        } else {
            base
        }
        val req = Request.Builder().url(url).get().build()
        return withContext(Dispatchers.IO) { executeAndParse(req, ShareableUsersResponse.serializer()) }.users
    }

    suspend fun getAlbumShares(albumId: String): AlbumShareDetails =
        requestJson(
            "GET",
            "/api/albums/${encodeSegment(albumId)}/shares",
            serializer = AlbumShareDetailsResponse.serializer(),
        ).shares

    suspend fun putAlbumShareKey(
        albumId: String,
        ownerWrappedAskB64: String? = null,
        ownerAskIvB64: String? = null,
        rotate: Boolean = false,
        itemKeys: List<Triple<String, String, String>> = emptyList(), // (mediaId, wrappedFekB64, fekIvB64)
        recipientKeys: List<Pair<String, com.piks.android.crypto.PiksCryptoEngine.RecipientWrappedAsk>> = emptyList(),
    ): AlbumShareDetails {
        val body = buildJsonObject {
            ownerWrappedAskB64?.let { put("ownerWrappedAskB64", it) }
            ownerAskIvB64?.let { put("ownerAskIvB64", it) }
            if (rotate) put("rotate", true)
            if (itemKeys.isNotEmpty()) {
                put(
                    "itemKeys",
                    buildJsonArray {
                        itemKeys.forEach { (mid, wf, iv) ->
                            add(
                                buildJsonObject {
                                    put("mediaId", mid)
                                    put("wrappedFekB64", wf)
                                    put("fekIvB64", iv)
                                },
                            )
                        }
                    },
                )
            }
            if (recipientKeys.isNotEmpty()) {
                put(
                    "recipientKeys",
                    buildJsonArray {
                        recipientKeys.forEach { (uid, rk) ->
                            add(
                                buildJsonObject {
                                    put("userId", uid)
                                    put("wrappedAskB64", rk.wrappedAskB64)
                                    put("askIvB64", rk.askIvB64)
                                    put("ephemeralPubB64", rk.ephemeralPubB64)
                                },
                            )
                        }
                    },
                )
            }
        }
        return requestJson(
            "PUT",
            "/api/albums/${encodeSegment(albumId)}/share-key",
            body,
            AlbumShareDetailsResponse.serializer(),
        ).shares
    }

    suspend fun upsertAlbumUserShare(
        albumId: String,
        userId: String,
        canUpload: Boolean,
        allowDownload: Boolean,
        includeEncrypted: Boolean,
        wrappedAsk: com.piks.android.crypto.PiksCryptoEngine.RecipientWrappedAsk? = null,
    ): AlbumShareDetails {
        val body = buildJsonObject {
            put("userId", userId)
            put("canUpload", canUpload)
            put("allowDownload", allowDownload)
            put("includeEncrypted", includeEncrypted)
            wrappedAsk?.let {
                put("wrappedAskB64", it.wrappedAskB64)
                put("askIvB64", it.askIvB64)
                put("ephemeralPubB64", it.ephemeralPubB64)
            }
        }
        return requestJson(
            "POST",
            "/api/albums/${encodeSegment(albumId)}/shares/users",
            body,
            AlbumShareDetailsResponse.serializer(),
        ).shares
    }

    suspend fun updateAlbumUserShare(
        albumId: String,
        targetUserId: String,
        canUpload: Boolean? = null,
        allowDownload: Boolean? = null,
        includeEncrypted: Boolean? = null,
        wrappedAsk: com.piks.android.crypto.PiksCryptoEngine.RecipientWrappedAsk? = null,
    ): AlbumShareDetails {
        val body = buildJsonObject {
            canUpload?.let { put("canUpload", it) }
            allowDownload?.let { put("allowDownload", it) }
            includeEncrypted?.let { put("includeEncrypted", it) }
            wrappedAsk?.let {
                put("wrappedAskB64", it.wrappedAskB64)
                put("askIvB64", it.askIvB64)
                put("ephemeralPubB64", it.ephemeralPubB64)
            }
        }
        return requestJson(
            "PATCH",
            "/api/albums/${encodeSegment(albumId)}/shares/users/${encodeSegment(targetUserId)}",
            body,
            AlbumShareDetailsResponse.serializer(),
        ).shares
    }

    suspend fun removeAlbumUserShare(albumId: String, targetUserId: String): AlbumShareDetails =
        requestJson(
            "DELETE",
            "/api/albums/${encodeSegment(albumId)}/shares/users/${encodeSegment(targetUserId)}",
            serializer = AlbumShareDetailsResponse.serializer(),
        ).shares

    suspend fun createAlbumPublicLink(
        albumId: String,
        label: String? = null,
        password: String? = null,
        expiresAt: String? = null,
        allowDownload: Boolean = true,
        includeEncrypted: Boolean = false,
    ): CreatePublicLinkResponse {
        val body = buildJsonObject {
            if (!label.isNullOrBlank()) put("label", label.trim())
            if (!password.isNullOrBlank()) put("password", password)
            if (!expiresAt.isNullOrBlank()) put("expiresAt", expiresAt)
            put("allowDownload", allowDownload)
            put("includeEncrypted", includeEncrypted)
        }
        return requestJson(
            "POST",
            "/api/albums/${encodeSegment(albumId)}/shares/public",
            body,
            CreatePublicLinkResponse.serializer(),
        )
    }

    suspend fun deleteAlbumPublicLink(albumId: String, linkId: String): AlbumShareDetails =
        requestJson(
            "DELETE",
            "/api/albums/${encodeSegment(albumId)}/shares/public/${encodeSegment(linkId)}",
            serializer = AlbumShareDetailsResponse.serializer(),
        ).shares

    suspend fun getAlbum(id: String): AlbumSummary =
        requestJson("GET", "/api/albums/${encodeSegment(id)}", serializer = AlbumResponse.serializer()).album

    suspend fun createAlbum(
        name: String,
        description: String = "",
        mediaIds: List<String> = emptyList(),
    ): AlbumSummary {
        val body = buildJsonObject {
            put("name", name)
            if (description.isNotBlank()) put("description", description)
            if (mediaIds.isNotEmpty()) {
                put("mediaIds", buildJsonArray { mediaIds.forEach { add(JsonPrimitive(it)) } })
            }
        }
        return requestJson("POST", "/api/albums", body, AlbumResponse.serializer()).album
    }

    suspend fun updateAlbum(
        id: String,
        name: String? = null,
        description: String? = null,
        coverMediaId: String? = null,
        clearCover: Boolean = false,
    ): AlbumSummary {
        val body = buildJsonObject {
            name?.let { put("name", it) }
            description?.let { put("description", it) }
            if (clearCover) {
                put("coverMediaId", kotlinx.serialization.json.JsonNull)
            } else if (coverMediaId != null) {
                put("coverMediaId", coverMediaId)
            }
        }
        return requestJson("PATCH", "/api/albums/${encodeSegment(id)}", body, AlbumResponse.serializer()).album
    }

    suspend fun deleteAlbum(id: String) {
        requestJson("DELETE", "/api/albums/${encodeSegment(id)}", serializer = OkResponse.serializer())
    }

    suspend fun addAlbumItems(
        albumId: String,
        mediaIds: List<String>,
        sharedKeys: List<Triple<String, String, String>> = emptyList(),
    ): AddAlbumItemsResponse {
        val body = buildJsonObject {
            put("mediaIds", buildJsonArray { mediaIds.forEach { add(JsonPrimitive(it)) } })
            if (sharedKeys.isNotEmpty()) {
                put(
                    "sharedKeys",
                    buildJsonArray {
                        sharedKeys.forEach { (mid, wf, iv) ->
                            add(
                                buildJsonObject {
                                    put("mediaId", mid)
                                    put("wrappedFekB64", wf)
                                    put("fekIvB64", iv)
                                },
                            )
                        }
                    },
                )
            }
        }
        return requestJson("POST", "/api/albums/${encodeSegment(albumId)}/items", body, AddAlbumItemsResponse.serializer())
    }

    suspend fun removeAlbumItems(albumId: String, mediaIds: List<String>): AlbumSummary {
        val body = buildJsonObject {
            put("mediaIds", buildJsonArray { mediaIds.forEach { add(JsonPrimitive(it)) } })
        }
        return requestJson("DELETE", "/api/albums/${encodeSegment(albumId)}/items", body, AlbumResponse.serializer()).album
    }

    // --- Shared Album Comments, Replies, Reactions & Notifications ---

    suspend fun listAlbumComments(
        albumId: String,
        since: String? = null,
        limit: Int = 120,
    ): AlbumCommentsResponse {
        val params = buildList {
            add("limit=$limit")
            if (!since.isNullOrBlank()) add("since=${encodeSegment(since)}")
        }.joinToString("&")
        return requestJson(
            "GET",
            "/api/albums/${encodeSegment(albumId)}/comments?$params",
            serializer = AlbumCommentsResponse.serializer(),
        )
    }

    suspend fun postAlbumComment(
        albumId: String,
        bodyText: String,
        parentId: String? = null,
        mediaId: String? = null,
    ): AlbumComment {
        val body = buildJsonObject {
            put("body", bodyText)
            if (!parentId.isNullOrBlank()) put("parentId", parentId)
            if (!mediaId.isNullOrBlank()) put("mediaId", mediaId)
        }
        return requestJson(
            "POST",
            "/api/albums/${encodeSegment(albumId)}/comments",
            body,
            AlbumCommentResponse.serializer(),
        ).comment
    }

    suspend fun deleteAlbumComment(albumId: String, commentId: String) {
        requestJson(
            "DELETE",
            "/api/albums/${encodeSegment(albumId)}/comments/${encodeSegment(commentId)}",
            serializer = OkResponse.serializer(),
        )
    }

    suspend fun toggleCommentReaction(
        albumId: String,
        commentId: String,
        emoji: String,
    ): AlbumComment {
        val body = buildJsonObject { put("emoji", emoji) }
        return requestJson(
            "POST",
            "/api/albums/${encodeSegment(albumId)}/comments/${encodeSegment(commentId)}/reactions",
            body,
            AlbumCommentResponse.serializer(),
        ).comment
    }

    /** Tells the other album members this user is (or stopped) typing (server v0.1.12+). */
    suspend fun sendTyping(albumId: String, typing: Boolean) {
        val body = buildJsonObject { put("typing", typing) }
        requestJson("POST", "/api/albums/${encodeSegment(albumId)}/typing", body, OkResponse.serializer())
    }

    suspend fun listNotifications(unreadOnly: Boolean = true, limit: Int = 30): NotificationsResponse {
        val q = if (unreadOnly) "unreadOnly=true&limit=$limit" else "limit=$limit"
        return requestJson("GET", "/api/notifications?$q", serializer = NotificationsResponse.serializer())
    }

    suspend fun markNotificationsRead(ids: List<String>? = null, albumId: String? = null) {
        val body = buildJsonObject {
            if (!ids.isNullOrEmpty()) {
                put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
            }
            if (!albumId.isNullOrBlank()) put("albumId", albumId)
        }
        requestJson("POST", "/api/notifications/read", body, OkResponse.serializer())
    }

    /** Asks the server to push a test notification to this account's live devices (server v0.1.11+). */
    suspend fun sendTestNotification(): TestNotificationResponse =
        requestJson("POST", "/api/notifications/test", buildJsonObject { }, TestNotificationResponse.serializer())

    /**
     * Connects to `GET /api/events/stream` and emits parsed SSE events in real time
     * until disconnected or the coroutine is cancelled.
     */
    suspend fun streamRealtimeEvents(
        onEvent: suspend (RealtimeServerEvent) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val base = baseUrl()
        if (base.isBlank()) throw ApiException(0, "Server URL not configured")
        val request = Request.Builder()
            .url("$base/api/events/stream")
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .header("Accept-Encoding", "identity")
            .get()
            .build()
        val call = sseOkHttpClient.newCall(request)
        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
        val cancelHandle = job?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw ApiException(response.code, "SSE HTTP ${response.code}")
                }
                val source = response.body?.source() ?: return@use
                while (currentCoroutineContext().isActive) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val payload = line.substring(5).trim()
                        if (payload.isNotEmpty()) {
                            val evt = runCatching {
                                json.decodeFromString(RealtimeServerEvent.serializer(), payload)
                            }.getOrNull()
                            if (evt != null) {
                                onEvent(evt)
                            }
                        }
                    }
                }
            }
        } finally {
            cancelHandle?.dispose()
            call.cancel()
        }
    }

    // --- Admin ---

    suspend fun adminGetOverview(): AdminOverview =
        requestJson("GET", "/api/admin/overview", serializer = AdminOverviewResponse.serializer()).overview

    suspend fun adminListUsers(): List<AdminUserSummary> =
        requestJson("GET", "/api/admin/users", serializer = AdminUsersResponse.serializer()).users

    suspend fun adminCreateUser(
        username: String,
        displayName: String?,
        password: String,
        role: String,
        quotaBytes: Long,
        hideFromShareSearch: Boolean = false,
    ): AdminUserSummary {
        val body = buildJsonObject {
            put("username", username)
            if (!displayName.isNullOrBlank()) put("displayName", displayName)
            put("password", password)
            put("role", role)
            put("quotaBytes", quotaBytes)
            if (hideFromShareSearch) put("hideFromShareSearch", true)
        }
        return requestJson("POST", "/api/admin/users", body, AdminUserResponse.serializer()).user
    }

    suspend fun adminUpdateUser(
        id: String,
        displayName: String? = null,
        role: String? = null,
        quotaBytes: Long? = null,
        isDisabled: Boolean? = null,
        hideFromShareSearch: Boolean? = null,
        setupWizardCompleted: Boolean? = null,
        newPassword: String? = null,
    ) {
        val body = buildJsonObject {
            displayName?.let { put("displayName", it) }
            role?.let { put("role", it) }
            quotaBytes?.let { put("quotaBytes", it) }
            isDisabled?.let { put("isDisabled", it) }
            hideFromShareSearch?.let { put("hideFromShareSearch", it) }
            setupWizardCompleted?.let { put("setupWizardCompleted", it) }
            if (!newPassword.isNullOrEmpty()) put("newPassword", newPassword)
        }
        requestJson("PATCH", "/api/admin/users/${encodeSegment(id)}", body, OkResponse.serializer())
    }

    suspend fun adminRevokeUserSessions(id: String): Int =
        requestJson(
            "POST",
            "/api/admin/users/${encodeSegment(id)}/revoke-sessions",
            buildJsonObject {},
            AdminRevokeSessionsResponse.serializer(),
        ).revoked

    suspend fun adminDeleteUser(id: String) {
        requestJson("DELETE", "/api/admin/users/${encodeSegment(id)}", serializer = OkResponse.serializer())
    }

    suspend fun adminGetStorage(): StorageHealthInfo =
        requestJson("GET", "/api/admin/storage", serializer = AdminStorageResponse.serializer()).storage

    suspend fun adminRetrySync(): Int =
        requestJson("POST", "/api/admin/storage/retry-sync", buildJsonObject {}, AdminRetrySyncResponse.serializer()).queued

    suspend fun adminGetSettings(): SystemSettings =
        requestJson("GET", "/api/admin/settings", serializer = AdminSettingsResponse.serializer()).settings

    suspend fun adminUpdateSettings(
        allowRegistration: Boolean? = null,
        defaultUserQuotaBytes: Long? = null,
        trashRetentionDays: Int? = null,
        requireEncryption: Boolean? = null,
    ): SystemSettings {
        val body = buildJsonObject {
            allowRegistration?.let { put("allowRegistration", it) }
            defaultUserQuotaBytes?.let { put("defaultUserQuotaBytes", it) }
            trashRetentionDays?.let { put("trashRetentionDays", it) }
            requireEncryption?.let { put("requireEncryption", it) }
        }
        return requestJson("PATCH", "/api/admin/settings", body, AdminSettingsResponse.serializer()).settings
    }

    // --- Internals ---

    private suspend fun <T> requestJson(
        method: String,
        path: String,
        body: JsonObject? = null,
        serializer: KSerializer<T>,
        overrideBaseUrl: String? = null,
    ): T {
        val rawBody = body?.toString()
        return requestJsonRaw(method, path, rawBody, serializer, overrideBaseUrl)
    }

    private suspend fun <T> requestJsonRaw(
        method: String,
        path: String,
        rawJsonBody: String?,
        serializer: KSerializer<T>,
        overrideBaseUrl: String? = null,
    ): T = withContext(Dispatchers.IO) {
        val root = SettingsStore.normalizeServerUrl(overrideBaseUrl ?: baseUrl())
        if (root.isEmpty()) throw ApiException(0, "Server URL is not configured")
        val url = "$root$path"
        val reqBuilder = Request.Builder().url(url)
        val reqBody = rawJsonBody?.toRequestBody(jsonMediaType)
        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post(reqBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> reqBuilder.put(reqBody ?: "{}".toRequestBody(jsonMediaType))
            "PATCH" -> reqBuilder.patch(reqBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (reqBody != null) reqBuilder.delete(reqBody) else reqBuilder.delete()
            else -> reqBuilder.method(method, reqBody)
        }
        executeAndParse(reqBuilder.build(), serializer)
    }

    private fun <T> executeAndParse(request: Request, serializer: KSerializer<T>): T {
        okHttpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                var msg = "Request failed (${resp.code})"
                var code: String? = null
                var expectedOffset: Long? = null
                if (raw.isNotBlank()) {
                    try {
                        val err = json.decodeFromString(ApiErrorBody.serializer(), raw)
                        if (!err.error.isNullOrBlank()) msg = err.error
                        code = err.code
                        expectedOffset = err.expectedOffset
                    } catch (_: Exception) {
                        // Non-JSON error body
                    }
                }
                throw ApiException(resp.code, msg, code, expectedOffset)
            }
            return json.decodeFromString(serializer, raw)
        }
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
