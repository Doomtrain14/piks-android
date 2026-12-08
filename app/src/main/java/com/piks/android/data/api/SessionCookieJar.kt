package com.piks.android.data.api

import com.piks.android.crypto.AndroidKeyStoreHelper
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class StoredCookie(
    val name: String,
    val value: String,
    val expiresAt: Long,
    val domain: String,
    val path: String,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean,
)

/**
 * Persistent encrypted CookieJar storing the Piks HttpOnly session cookie (piks_session)
 * securely via Android Keystore so foreground UI and background WorkManager workers share sessions.
 */
class SessionCookieJar(
    private val keyStore: AndroidKeyStoreHelper,
) : CookieJar {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, StoredCookie>()

    init {
        loadFromStore()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        var changed = false
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
            if (cookie.expiresAt <= now || cookie.value.isEmpty()) {
                if (cache.remove(key) != null) changed = true
            } else {
                cache[key] = StoredCookie(
                    name = cookie.name,
                    value = cookie.value,
                    expiresAt = cookie.expiresAt,
                    domain = cookie.domain,
                    path = cookie.path,
                    secure = cookie.secure,
                    httpOnly = cookie.httpOnly,
                    hostOnly = cookie.hostOnly,
                )
                changed = true
            }
        }
        if (changed) persistToStore()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val matching = mutableListOf<Cookie>()
        val expiredKeys = mutableListOf<String>()

        for ((key, sc) in cache) {
            if (sc.expiresAt <= now) {
                expiredKeys.add(key)
                continue
            }
            val builder = Cookie.Builder()
                .name(sc.name)
                .value(sc.value)
                .expiresAt(sc.expiresAt)
                .path(sc.path)
            if (sc.hostOnly) builder.hostOnlyDomain(sc.domain) else builder.domain(sc.domain)
            if (sc.secure) builder.secure()
            if (sc.httpOnly) builder.httpOnly()
            val cookie = builder.build()
            if (cookie.matches(url)) {
                matching.add(cookie)
            }
        }

        if (expiredKeys.isNotEmpty()) {
            expiredKeys.forEach { cache.remove(it) }
            persistToStore()
        }
        return matching
    }

    fun clear() {
        cache.clear()
        keyStore.remove(PREF_COOKIES)
    }

    fun hasSessionCookie(): Boolean = cache.values.any {
        it.name == "piks_session" && it.expiresAt > System.currentTimeMillis()
    }

    private fun loadFromStore() {
        val raw = keyStore.getString(PREF_COOKIES) ?: return
        try {
            val list = json.decodeFromString<List<StoredCookie>>(raw)
            val now = System.currentTimeMillis()
            for (sc in list) {
                if (sc.expiresAt > now) {
                    cache["${sc.domain}|${sc.path}|${sc.name}"] = sc
                }
            }
        } catch (_: Exception) {
            keyStore.remove(PREF_COOKIES)
        }
    }

    private fun persistToStore() {
        try {
            val serialized = json.encodeToString(cache.values.toList())
            keyStore.putString(PREF_COOKIES, serialized)
        } catch (_: Exception) {
            // Best-effort persistence
        }
    }

    companion object {
        private const val PREF_COOKIES = "piks_session_cookies_v1"
    }
}
