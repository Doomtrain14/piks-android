package com.piks.android.media

import android.content.Context
import android.location.Geocoder
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves GPS coordinates into human-readable place names (e.g. "Makati, Metro Manila, Philippines")
 * using rounded ~1.1km coordinate buckets cached in RAM + SharedPreferences.
 * Tries on-device Android Geocoder first, then falls back to Piks server's cached Nominatim endpoint.
 */
class PlaceNameResolver(
    private val context: Context,
    private val api: PiksApiClient,
) {
    private val prefs = context.getSharedPreferences("piks_place_names_v1", Context.MODE_PRIVATE)
    private val cache = ConcurrentHashMap<String, String>()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    init {
        prefs.all.forEach { (k, v) ->
            if (v is String && v.isNotBlank()) {
                cache[k] = v
            }
        }
    }

    fun coordKey(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.2f,%.2f", lat, lng)

    fun getCached(lat: Double?, lng: Double?): String? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        return cache[coordKey(lat!!, lng!!)]
    }

    suspend fun resolve(lat: Double, lng: Double): String? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        val key = coordKey(lat, lng)
        cache[key]?.let { return it }

        val resolved = withContext(Dispatchers.IO) {
            // 1. Try Piks server's cached Nominatim endpoint first (consistent across devices & works on de-Googled phones)
            val fromServer = try {
                api.getPlaceName(lat, lng).label?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
            if (fromServer != null) return@withContext fromServer

            // 2. Fallback to Android built-in Geocoder
            if (Geocoder.isPresent()) {
                try {
                    @Suppress("DEPRECATION")
                    val list = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lng, 1)
                    val addr = list?.firstOrNull()
                    if (addr != null) {
                        val parts = buildList {
                            addr.locality?.takeIf { it.isNotBlank() }?.let(::add)
                                ?: addr.subAdminArea?.takeIf { it.isNotBlank() }?.let(::add)
                            addr.adminArea?.takeIf { it.isNotBlank() && it !in this }?.let(::add)
                            addr.countryName?.takeIf { it.isNotBlank() && it !in this }?.let(::add)
                        }
                        parts.joinToString(", ").takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }

        if (!resolved.isNullOrBlank()) {
            cache[key] = resolved
            prefs.edit().putString(key, resolved).apply()
            _version.value += 1
        }
        return resolved
    }
}
