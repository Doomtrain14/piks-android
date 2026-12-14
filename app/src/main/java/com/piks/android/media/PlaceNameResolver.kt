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
 * Resolves GPS coordinates into human-readable place names (including establishment/POI names when
 * available, e.g. "Torch, Makati, Philippines") cached in RAM + SharedPreferences.
 * Uses Piks server's cached Nominatim endpoint first, then falls back to Android Geocoder.
 */
class PlaceNameResolver(
    private val context: Context,
    private val api: PiksApiClient,
) {
    private val prefs = context.getSharedPreferences("piks_place_names_v2", Context.MODE_PRIVATE)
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

    fun coordKey(lat: Double, lng: Double, detail: String = "poi"): String =
        if (detail == "area") {
            String.format(Locale.US, "area:%.2f,%.2f", lat, lng)
        } else {
            String.format(Locale.US, "poi:%.4f,%.4f", lat, lng)
        }

    fun getCached(lat: Double?, lng: Double?, detail: String = "poi"): String? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        return cache[coordKey(lat!!, lng!!, detail)]
    }

    suspend fun resolve(lat: Double, lng: Double, detail: String = "poi"): String? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        val key = coordKey(lat, lng, detail)
        cache[key]?.let { return it }

        val resolved = withContext(Dispatchers.IO) {
            // 1. Try Piks server's cached Nominatim endpoint first (consistent across devices & works on de-Googled phones)
            val fromServer = try {
                api.getPlaceName(lat, lng, detail).label?.takeIf { it.isNotBlank() }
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
                        val city = addr.locality?.takeIf { it.isNotBlank() }
                            ?: addr.subAdminArea?.takeIf { it.isNotBlank() }
                        val region = addr.adminArea?.takeIf { it.isNotBlank() }
                        val country = addr.countryName?.takeIf { it.isNotBlank() }
                        val venue = if (detail == "poi") {
                            addr.featureName?.trim()?.takeIf { fn ->
                                fn.length >= 2 &&
                                    !fn.matches(Regex("^\\d+[a-zA-Z]?$")) &&
                                    !fn.equals(addr.subThoroughfare, ignoreCase = true) &&
                                    !fn.equals(addr.thoroughfare, ignoreCase = true) &&
                                    !fn.equals(city, ignoreCase = true) &&
                                    !fn.equals(region, ignoreCase = true) &&
                                    !fn.equals(country, ignoreCase = true)
                            }
                        } else {
                            null
                        }
                        val parts = buildList {
                            if (venue != null) {
                                add(venue)
                                (city ?: region)?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                                country?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                            } else {
                                city?.let(::add)
                                region?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                                country?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                            }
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
