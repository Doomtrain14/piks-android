package com.piks.android.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.piks.android.data.api.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.piksDataStore by preferencesDataStore(name = "piks_settings")

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class GridDensity(val key: String, val columns: Int) {
    MICRO("micro", 8),
    ULTRA("ultra", 7),
    DENSE("dense", 6),
    CONDENSED("condensed", 5),
    COMPACT("compact", 4),
    COMFORTABLE("comfortable", 3),
    LARGE("large", 2);

    companion object {
        fun fromKey(key: String?): GridDensity = entries.firstOrNull { it.key == key } ?: CONDENSED
    }
}

enum class GridAspect(val key: String) {
    SQUARE("square"),
    PORTRAIT("portrait");

    companion object {
        fun fromKey(key: String?): GridAspect = entries.firstOrNull { it.key == key } ?: SQUARE
    }
}

enum class GridSpacing(val key: String, val dpValue: Int) {
    NONE("none", 0),
    TIGHT("tight", 4),
    NORMAL("normal", 10),
    WIDE("wide", 16);

    companion object {
        fun fromKey(key: String?): GridSpacing = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class UploadQuality(val key: String) {
    ORIGINAL("original"),
    STORAGE_SAVER("storage_saver");

    companion object {
        fun fromKey(key: String?): UploadQuality = entries.firstOrNull { it.key == key } ?: STORAGE_SAVER
    }
}

enum class StorageSaverTarget(val key: String) {
    BOTH("both"),
    IMAGES_ONLY("images_only"),
    VIDEOS_ONLY("videos_only");

    companion object {
        fun fromKey(key: String?): StorageSaverTarget = entries.firstOrNull { it.key == key } ?: IMAGES_ONLY
    }
}

enum class AlbumSortMode(val key: String, val label: String) {
    RECENT("recent", "Recently updated"),
    NAME_ASC("name", "Name A–Z"),
    MOST_ITEMS("items", "Most items");

    companion object {
        fun fromKey(key: String?): AlbumSortMode = entries.firstOrNull { it.key == key } ?: RECENT
    }
}

enum class FaceGroupingStrictness(val key: String, val label: String, val hint: String) {
    STRICT("strict", "Strict", "Fewer wrong merges — best if different people were grouped together"),
    BALANCED("balanced", "Balanced", "Recommended accuracy for everyday photos"),
    RELAXED("relaxed", "Relaxed", "Groups across lighting & angles — may occasionally combine similar faces");

    companion object {
        fun fromKey(key: String?): FaceGroupingStrictness = entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

data class BackupSettings(
    val autoBackupEnabled: Boolean = false,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val batteryNotLow: Boolean = true,
    val includeVideos: Boolean = true,
    val encryptAutoBackup: Boolean = false,
    val alwaysOnMonitor: Boolean = false,
    val uploadQuality: UploadQuality = UploadQuality.STORAGE_SAVER,
    val storageSaverTarget: StorageSaverTarget = StorageSaverTarget.IMAGES_ONLY,
    val targetAlbumId: String = "",
    val lastScanEpochMs: Long = 0L,
) {
    fun shouldCompress(mediaType: String): Boolean {
        if (uploadQuality != UploadQuality.STORAGE_SAVER) return false
        return when (storageSaverTarget) {
            StorageSaverTarget.BOTH -> true
            StorageSaverTarget.IMAGES_ONLY -> mediaType == "photo"
            StorageSaverTarget.VIDEOS_ONLY -> mediaType == "video"
        }
    }
}

data class AppLockSettings(
    val enabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val linkVaultUnlock: Boolean = false,
    val timeoutSeconds: Int = 30, // 0 = immediate, 30, 60, 300
)

class SettingsStore(private val context: Context) {

    val serverUrlFlow: Flow<String> = context.piksDataStore.data.map { prefs ->
        normalizeServerUrl(prefs[KEY_SERVER_URL].orEmpty())
    }

    val themeModeFlow: Flow<ThemeMode> = context.piksDataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[KEY_THEME_MODE])
    }

    val mapThemeFlow: Flow<ThemeMode> = context.piksDataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[KEY_MAP_THEME])
    }

    val recentTagsFlow: Flow<List<String>> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_RECENT_TAGS]
            .orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val recentSearchesFlow: Flow<List<String>> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_RECENT_SEARCHES]
            .orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(6)
    }

    val albumSortModeFlow: Flow<AlbumSortMode> = context.piksDataStore.data.map { prefs ->
        AlbumSortMode.fromKey(prefs[KEY_ALBUM_SORT])
    }

    val smartSearchEnabledFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_SMART_SEARCH_ENABLED] ?: false
    }

    val smartSearchWifiOnlyFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_SMART_SEARCH_WIFI_ONLY] ?: true
    }

    val maxSearchIndexSizeMbFlow: Flow<Int> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_MAX_SEARCH_INDEX_MB] ?: DEFAULT_MAX_SEARCH_INDEX_MB
    }

    suspend fun getSmartSearchEnabled(): Boolean = smartSearchEnabledFlow.first()

    suspend fun getSmartSearchWifiOnly(): Boolean = smartSearchWifiOnlyFlow.first()

    suspend fun getMaxSearchIndexSizeMb(): Int = maxSearchIndexSizeMbFlow.first()

    suspend fun getSmartSearchLastSyncIso(): String =
        context.piksDataStore.data.map { it[KEY_SMART_SEARCH_LAST_SYNC].orEmpty() }.first()

    suspend fun setSmartSearchEnabled(enabled: Boolean) {
        context.piksDataStore.edit { it[KEY_SMART_SEARCH_ENABLED] = enabled }
    }

    suspend fun setSmartSearchWifiOnly(wifiOnly: Boolean) {
        context.piksDataStore.edit { it[KEY_SMART_SEARCH_WIFI_ONLY] = wifiOnly }
    }

    suspend fun setMaxSearchIndexSizeMb(mb: Int) {
        context.piksDataStore.edit { it[KEY_MAX_SEARCH_INDEX_MB] = mb.coerceAtLeast(0) }
    }

    suspend fun setSmartSearchLastSyncIso(iso: String) {
        context.piksDataStore.edit { it[KEY_SMART_SEARCH_LAST_SYNC] = iso }
    }

    val gridDensityFlow: Flow<GridDensity> = context.piksDataStore.data.map { prefs ->
        GridDensity.fromKey(prefs[KEY_GRID_DENSITY])
    }

    val albumGridColumnsFlow: Flow<Int> = context.piksDataStore.data.map { prefs ->
        (prefs[KEY_ALBUM_GRID_COLUMNS] ?: 3).coerceIn(1, 4)
    }

    val roundedGridCornersFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_ROUNDED_GRID_CORNERS] ?: true
    }

    /** iOS-style translucent Liquid Glass chrome; default false renders pure Android Material 3. */
    val liquidGlassEnabledFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_LIQUID_GLASS_ENABLED] ?: false
    }

    val faceGroupingStrictnessFlow: Flow<FaceGroupingStrictness> = context.piksDataStore.data.map { prefs ->
        FaceGroupingStrictness.fromKey(prefs[KEY_FACE_GROUPING_STRICTNESS])
    }

    val faceMatchAccessoriesFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_FACE_MATCH_ACCESSORIES] ?: false
    }

    /** Keeps a background connection (foreground service) so shared album messages arrive instantly. */
    val instantMessagesFlow: Flow<Boolean> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_INSTANT_MESSAGES] ?: true
    }

    suspend fun getInstantMessagesEnabled(): Boolean = instantMessagesFlow.first()

    suspend fun setInstantMessagesEnabled(enabled: Boolean) {
        context.piksDataStore.edit { it[KEY_INSTANT_MESSAGES] = enabled }
    }

    val gridAspectFlow: Flow<GridAspect> = context.piksDataStore.data.map { prefs ->
        GridAspect.fromKey(prefs[KEY_GRID_ASPECT])
    }

    val gridSpacingFlow: Flow<GridSpacing> = context.piksDataStore.data.map { prefs ->
        GridSpacing.fromKey(prefs[KEY_GRID_SPACING])
    }

    val maxCacheSizeMbFlow: Flow<Int> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_MAX_CACHE_MB] ?: DEFAULT_MAX_CACHE_MB
    }

    val maxThumbCacheSizeMbFlow: Flow<Int> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_MAX_THUMB_CACHE_MB] ?: DEFAULT_MAX_THUMB_CACHE_MB
    }

    val accentColorHexFlow: Flow<String> = context.piksDataStore.data.map { prefs ->
        prefs[KEY_ACCENT_COLOR_HEX] ?: DEFAULT_ACCENT_COLOR_HEX
    }

    val appLockSettingsFlow: Flow<AppLockSettings> = context.piksDataStore.data.map { prefs ->
        AppLockSettings(
            enabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[KEY_APP_LOCK_BIOMETRIC] ?: false,
            linkVaultUnlock = prefs[KEY_APP_LOCK_LINK_VAULT] ?: false,
            timeoutSeconds = prefs[KEY_APP_LOCK_TIMEOUT_SEC] ?: 30,
        )
    }

    val backupSettingsFlow: Flow<BackupSettings> = context.piksDataStore.data.map { prefs ->
        BackupSettings(
            autoBackupEnabled = prefs[KEY_AUTO_BACKUP_ENABLED] ?: false,
            wifiOnly = prefs[KEY_BACKUP_WIFI_ONLY] ?: true,
            chargingOnly = prefs[KEY_BACKUP_CHARGING_ONLY] ?: false,
            batteryNotLow = prefs[KEY_BACKUP_BATTERY_NOT_LOW] ?: true,
            includeVideos = prefs[KEY_BACKUP_INCLUDE_VIDEOS] ?: true,
            encryptAutoBackup = prefs[KEY_BACKUP_ENCRYPT] ?: false,
            alwaysOnMonitor = prefs[KEY_BACKUP_ALWAYS_ON_MONITOR] ?: false,
            uploadQuality = UploadQuality.fromKey(prefs[KEY_UPLOAD_QUALITY]),
            storageSaverTarget = StorageSaverTarget.fromKey(prefs[KEY_STORAGE_SAVER_TARGET]),
            targetAlbumId = prefs[KEY_BACKUP_ALBUM_ID].orEmpty(),
            lastScanEpochMs = prefs[KEY_LAST_SCAN_MS] ?: 0L,
        )
    }

    suspend fun getServerUrl(): String = serverUrlFlow.first()

    suspend fun getLastAccountKey(): String =
        context.piksDataStore.data.map { it[KEY_LAST_ACCOUNT_KEY].orEmpty() }.first()

    suspend fun setLastAccountKey(accountKey: String) {
        context.piksDataStore.edit { it[KEY_LAST_ACCOUNT_KEY] = accountKey }
    }

    suspend fun saveCachedUserProfile(profile: UserProfile?, serverUrl: String) {
        val normalized = normalizeServerUrl(serverUrl)
        context.piksDataStore.edit { prefs ->
            if (profile == null || normalized.isBlank()) {
                prefs.remove(KEY_CACHED_USER_PROFILE_JSON)
                prefs.remove(KEY_CACHED_USER_PROFILE_SERVER)
            } else {
                prefs[KEY_CACHED_USER_PROFILE_JSON] = profileJson.encodeToString(profile)
                prefs[KEY_CACHED_USER_PROFILE_SERVER] = normalized
            }
        }
    }

    suspend fun getCachedUserProfile(serverUrl: String): UserProfile? {
        val normalized = normalizeServerUrl(serverUrl)
        if (normalized.isBlank()) return null
        val prefs = context.piksDataStore.data.first()
        if (normalizeServerUrl(prefs[KEY_CACHED_USER_PROFILE_SERVER].orEmpty()) != normalized) return null
        val raw = prefs[KEY_CACHED_USER_PROFILE_JSON] ?: return null
        return runCatching { profileJson.decodeFromString<UserProfile>(raw) }.getOrNull()
    }

    suspend fun hasCompletedOnboarding(accountKey: String): Boolean {
        val normalizedKey = normalizeAccountKey(accountKey)
        if (normalizedKey.isBlank()) return true
        val raw = context.piksDataStore.data.map { it[KEY_ONBOARDED_ACCOUNTS].orEmpty() }.first()
        return raw.split("\n").any { normalizeAccountKey(it) == normalizedKey }
    }

    suspend fun markOnboardingCompleted(accountKey: String) {
        val normalizedKey = normalizeAccountKey(accountKey)
        if (normalizedKey.isBlank()) return
        context.piksDataStore.edit { prefs ->
            val existing = prefs[KEY_ONBOARDED_ACCOUNTS]
                .orEmpty()
                .split("\n")
                .map { normalizeAccountKey(it) }
                .filter { it.isNotBlank() }
                .toMutableSet()
            existing.add(normalizedKey)
            prefs[KEY_ONBOARDED_ACCOUNTS] = existing.joinToString("\n")
        }
    }

    suspend fun setServerUrl(url: String) {
        val normalized = normalizeServerUrl(url)
        context.piksDataStore.edit { it[KEY_SERVER_URL] = normalized }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.piksDataStore.edit { it[KEY_THEME_MODE] = mode.key }
    }

    suspend fun setMapTheme(mode: ThemeMode) {
        context.piksDataStore.edit { it[KEY_MAP_THEME] = mode.key }
    }

    suspend fun setGridDensity(density: GridDensity) {
        context.piksDataStore.edit { it[KEY_GRID_DENSITY] = density.key }
    }

    suspend fun setAlbumGridColumns(columns: Int) {
        context.piksDataStore.edit { it[KEY_ALBUM_GRID_COLUMNS] = columns.coerceIn(1, 4) }
    }

    suspend fun setRoundedGridCorners(rounded: Boolean) {
        context.piksDataStore.edit { it[KEY_ROUNDED_GRID_CORNERS] = rounded }
    }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) {
        context.piksDataStore.edit { it[KEY_LIQUID_GLASS_ENABLED] = enabled }
    }

    suspend fun setFaceGroupingStrictness(strictness: FaceGroupingStrictness) {
        context.piksDataStore.edit { it[KEY_FACE_GROUPING_STRICTNESS] = strictness.key }
    }

    suspend fun setFaceMatchAccessories(enabled: Boolean) {
        context.piksDataStore.edit { it[KEY_FACE_MATCH_ACCESSORIES] = enabled }
    }

    suspend fun setGridAspect(aspect: GridAspect) {
        context.piksDataStore.edit { it[KEY_GRID_ASPECT] = aspect.key }
    }

    suspend fun setGridSpacing(spacing: GridSpacing) {
        context.piksDataStore.edit { it[KEY_GRID_SPACING] = spacing.key }
    }

    suspend fun getMaxCacheSizeMb(): Int = maxCacheSizeMbFlow.first()

    suspend fun setMaxCacheSizeMb(sizeMb: Int) {
        context.piksDataStore.edit { it[KEY_MAX_CACHE_MB] = sizeMb.coerceIn(0, 10240) }
    }

    suspend fun getMaxThumbCacheSizeMb(): Int = maxThumbCacheSizeMbFlow.first()

    suspend fun setMaxThumbCacheSizeMb(sizeMb: Int) {
        context.piksDataStore.edit { it[KEY_MAX_THUMB_CACHE_MB] = sizeMb.coerceIn(0, 2048) }
    }

    suspend fun setAccentColorHex(hex: String) {
        val normalized = normalizeAccentHex(hex) ?: DEFAULT_ACCENT_COLOR_HEX
        context.piksDataStore.edit { it[KEY_ACCENT_COLOR_HEX] = normalized }
    }

    suspend fun getAppLockSettings(): AppLockSettings = appLockSettingsFlow.first()

    suspend fun updateAppLockSettings(transform: (AppLockSettings) -> AppLockSettings) {
        context.piksDataStore.edit { prefs ->
            val current = AppLockSettings(
                enabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
                biometricEnabled = prefs[KEY_APP_LOCK_BIOMETRIC] ?: false,
                linkVaultUnlock = prefs[KEY_APP_LOCK_LINK_VAULT] ?: false,
                timeoutSeconds = prefs[KEY_APP_LOCK_TIMEOUT_SEC] ?: 30,
            )
            val next = transform(current)
            prefs[KEY_APP_LOCK_ENABLED] = next.enabled
            prefs[KEY_APP_LOCK_BIOMETRIC] = next.biometricEnabled
            prefs[KEY_APP_LOCK_LINK_VAULT] = next.linkVaultUnlock
            prefs[KEY_APP_LOCK_TIMEOUT_SEC] = next.timeoutSeconds
        }
    }

    suspend fun getBackupSettings(): BackupSettings = backupSettingsFlow.first()

    suspend fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings) {
        context.piksDataStore.edit { prefs ->
            val current = BackupSettings(
                autoBackupEnabled = prefs[KEY_AUTO_BACKUP_ENABLED] ?: false,
                wifiOnly = prefs[KEY_BACKUP_WIFI_ONLY] ?: true,
                chargingOnly = prefs[KEY_BACKUP_CHARGING_ONLY] ?: false,
                batteryNotLow = prefs[KEY_BACKUP_BATTERY_NOT_LOW] ?: true,
                includeVideos = prefs[KEY_BACKUP_INCLUDE_VIDEOS] ?: true,
                encryptAutoBackup = prefs[KEY_BACKUP_ENCRYPT] ?: false,
                alwaysOnMonitor = prefs[KEY_BACKUP_ALWAYS_ON_MONITOR] ?: false,
                uploadQuality = UploadQuality.fromKey(prefs[KEY_UPLOAD_QUALITY]),
                storageSaverTarget = StorageSaverTarget.fromKey(prefs[KEY_STORAGE_SAVER_TARGET]),
                targetAlbumId = prefs[KEY_BACKUP_ALBUM_ID].orEmpty(),
                lastScanEpochMs = prefs[KEY_LAST_SCAN_MS] ?: 0L,
            )
            val next = transform(current)
            prefs[KEY_AUTO_BACKUP_ENABLED] = next.autoBackupEnabled
            prefs[KEY_BACKUP_WIFI_ONLY] = next.wifiOnly
            prefs[KEY_BACKUP_CHARGING_ONLY] = next.chargingOnly
            prefs[KEY_BACKUP_BATTERY_NOT_LOW] = next.batteryNotLow
            prefs[KEY_BACKUP_INCLUDE_VIDEOS] = next.includeVideos
            prefs[KEY_BACKUP_ENCRYPT] = next.encryptAutoBackup
            prefs[KEY_BACKUP_ALWAYS_ON_MONITOR] = next.alwaysOnMonitor
            prefs[KEY_UPLOAD_QUALITY] = next.uploadQuality.key
            prefs[KEY_STORAGE_SAVER_TARGET] = next.storageSaverTarget.key
            prefs[KEY_BACKUP_ALBUM_ID] = next.targetAlbumId
            prefs[KEY_LAST_SCAN_MS] = next.lastScanEpochMs
        }
    }

    suspend fun setLastScanEpochMs(epochMs: Long) {
        context.piksDataStore.edit { it[KEY_LAST_SCAN_MS] = epochMs }
    }

    suspend fun recordRecentTags(newTags: List<String>) {
        val cleaned = newTags.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        context.piksDataStore.edit { prefs ->
            val existing = prefs[KEY_RECENT_TAGS]
                .orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val merged = LinkedHashMap<String, String>()
            for (tag in cleaned) {
                merged[tag.lowercase()] = tag
            }
            for (tag in existing) {
                merged.putIfAbsent(tag.lowercase(), tag)
            }
            prefs[KEY_RECENT_TAGS] = merged.values.take(15).joinToString("\n")
        }
    }

    suspend fun recordRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        context.piksDataStore.edit { prefs ->
            val existing = prefs[KEY_RECENT_SEARCHES]
                .orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCHES] = (listOf(clean) + existing).take(6).joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.piksDataStore.edit { prefs ->
            val next = prefs[KEY_RECENT_SEARCHES]
                .orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(query, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCHES] = next.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.piksDataStore.edit { it.remove(KEY_RECENT_SEARCHES) }
    }

    suspend fun setAlbumSortMode(mode: AlbumSortMode) {
        context.piksDataStore.edit { it[KEY_ALBUM_SORT] = mode.key }
    }

    companion object {
        private val KEY_SERVER_URL = stringPreferencesKey("server_url")
        private val KEY_LAST_ACCOUNT_KEY = stringPreferencesKey("last_account_key")
        private val KEY_CACHED_USER_PROFILE_JSON = stringPreferencesKey("cached_user_profile_json")
        private val KEY_CACHED_USER_PROFILE_SERVER = stringPreferencesKey("cached_user_profile_server")
        private val KEY_ONBOARDED_ACCOUNTS = stringPreferencesKey("onboarded_accounts")

        private val profileJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_MAP_THEME = stringPreferencesKey("map_theme")
        private val KEY_GRID_DENSITY = stringPreferencesKey("grid_density")
        private val KEY_ALBUM_GRID_COLUMNS = intPreferencesKey("album_grid_columns")
        private val KEY_ROUNDED_GRID_CORNERS = booleanPreferencesKey("rounded_grid_corners")
        private val KEY_LIQUID_GLASS_ENABLED = booleanPreferencesKey("liquid_glass_enabled")
        private val KEY_FACE_GROUPING_STRICTNESS = stringPreferencesKey("face_grouping_strictness")
        private val KEY_FACE_MATCH_ACCESSORIES = booleanPreferencesKey("face_match_accessories")
        private val KEY_INSTANT_MESSAGES = booleanPreferencesKey("instant_message_notifications")
        private val KEY_GRID_ASPECT = stringPreferencesKey("grid_aspect")
        private val KEY_GRID_SPACING = stringPreferencesKey("grid_spacing")
        private val KEY_AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        private val KEY_BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        private val KEY_BACKUP_CHARGING_ONLY = booleanPreferencesKey("backup_charging_only")
        private val KEY_BACKUP_BATTERY_NOT_LOW = booleanPreferencesKey("backup_battery_not_low")
        private val KEY_BACKUP_INCLUDE_VIDEOS = booleanPreferencesKey("backup_include_videos")
        private val KEY_BACKUP_ENCRYPT = booleanPreferencesKey("backup_encrypt")
        private val KEY_BACKUP_ALWAYS_ON_MONITOR = booleanPreferencesKey("backup_always_on_monitor")
        private val KEY_UPLOAD_QUALITY = stringPreferencesKey("upload_quality")
        private val KEY_STORAGE_SAVER_TARGET = stringPreferencesKey("storage_saver_target")
        private val KEY_BACKUP_ALBUM_ID = stringPreferencesKey("backup_album_id")
        private val KEY_LAST_SCAN_MS = longPreferencesKey("last_scan_epoch_ms")
        private val KEY_MAX_CACHE_MB = intPreferencesKey("max_cache_size_mb")
        private val KEY_MAX_THUMB_CACHE_MB = intPreferencesKey("max_thumb_cache_size_mb")
        private val KEY_ACCENT_COLOR_HEX = stringPreferencesKey("accent_color_hex")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_APP_LOCK_BIOMETRIC = booleanPreferencesKey("app_lock_biometric")
        private val KEY_APP_LOCK_LINK_VAULT = booleanPreferencesKey("app_lock_link_vault")
        private val KEY_APP_LOCK_TIMEOUT_SEC = intPreferencesKey("app_lock_timeout_sec")
        private val KEY_RECENT_TAGS = stringPreferencesKey("recent_tags")
        private val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        private val KEY_ALBUM_SORT = stringPreferencesKey("album_sort")
        private val KEY_SMART_SEARCH_ENABLED = booleanPreferencesKey("smart_search_enabled")
        private val KEY_SMART_SEARCH_WIFI_ONLY = booleanPreferencesKey("smart_search_wifi_only")
        private val KEY_SMART_SEARCH_LAST_SYNC = stringPreferencesKey("smart_search_last_sync_iso")
        private val KEY_MAX_SEARCH_INDEX_MB = intPreferencesKey("max_search_index_size_mb")

        const val DEFAULT_MAX_CACHE_MB = 2048
        const val DEFAULT_MAX_THUMB_CACHE_MB = 500
        const val DEFAULT_MAX_SEARCH_INDEX_MB = 50
        const val DEFAULT_ACCENT_COLOR_HEX = "#448AFF"

        val defaultCloudUrl: String
            get() = normalizeServerUrl(com.piks.android.BuildConfig.PIKS_CLOUD_URL)

        fun isCloudServerUrl(raw: String): Boolean {
            val clean = normalizeServerUrl(raw)
            return clean.isBlank() || clean.equals(defaultCloudUrl, ignoreCase = true)
        }

        fun displayServerLabel(raw: String): String {
            val clean = normalizeServerUrl(raw)
            return if (isCloudServerUrl(clean)) "Piks Cloud" else clean
        }

        private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

        fun normalizeAccentHex(input: String): String? {
            val trimmed = input.trim()
            val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
            return if (HEX_REGEX.matches(withHash)) withHash.uppercase() else null
        }

        fun normalizeServerUrl(raw: String): String {
            var trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            // Lowercase scheme and host (RFC 3986): Coil's network fetcher requires lowercase http/https.
            trimmed = when {
                trimmed.startsWith("http://", ignoreCase = true) -> "http://${trimmed.substring(7)}"
                trimmed.startsWith("https://", ignoreCase = true) -> "https://${trimmed.substring(8)}"
                else -> "https://$trimmed"
            }
            val schemeEnd = trimmed.indexOf("://")
            if (schemeEnd >= 0) {
                val hostStart = schemeEnd + 3
                val pathStart = trimmed.indexOfAny(charArrayOf('/', '?', '#'), startIndex = hostStart)
                trimmed = if (pathStart < 0) {
                    trimmed.substring(0, hostStart) + trimmed.substring(hostStart).lowercase()
                } else {
                    trimmed.substring(0, hostStart) +
                        trimmed.substring(hostStart, pathStart).lowercase() +
                        trimmed.substring(pathStart)
                }
            }
            return trimmed
        }

        fun normalizeAccountKey(accountKey: String): String {
            val trimmed = accountKey.trim()
            if (trimmed.isEmpty()) return ""
            val sep = trimmed.lastIndexOf('|')
            if (sep <= 0) return trimmed
            val urlPart = normalizeServerUrl(trimmed.substring(0, sep))
            val userPart = trimmed.substring(sep + 1)
            return "$urlPart|$userPart"
        }
    }
}
