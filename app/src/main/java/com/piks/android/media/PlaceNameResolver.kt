package com.piks.android.media

import android.content.Context
import android.location.Geocoder
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class ResolvedPlaceInfo(
    val label: String,
    val establishment: String? = null,
    val addressLine: String? = null,
)

/**
 * Resolves GPS coordinates into structured place details (establishment name + street/city/country
 * addressLine) cached in RAM + SharedPreferences.
 * Uses Piks server's cached Nominatim POI endpoint first, then falls back to Android Geocoder.
 */
class PlaceNameResolver(
    private val context: Context,
    private val api: PiksApiClient,
) {
    private val prefs = context.getSharedPreferences("piks_place_names_v3", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, ResolvedPlaceInfo>()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    init {
        prefs.all.forEach { (k, v) ->
            if (v is String && v.isNotBlank()) {
                val parsed = try {
                    json.decodeFromString(ResolvedPlaceInfo.serializer(), v)
                } catch (_: Exception) {
                    ResolvedPlaceInfo(label = v, establishment = null, addressLine = v)
                }
                cache[k] = parsed
            }
        }
    }

    fun coordKey(lat: Double, lng: Double, detail: String = "poi"): String =
        if (detail == "area") {
            String.format(Locale.US, "area3:%.2f,%.2f", lat, lng)
        } else {
            String.format(Locale.US, "poi3:%.4f,%.4f", lat, lng)
        }

    fun getCachedDetails(lat: Double?, lng: Double?, detail: String = "poi"): ResolvedPlaceInfo? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        return cache[coordKey(lat!!, lng!!, detail)]
    }

    fun getCached(lat: Double?, lng: Double?, detail: String = "poi"): String? =
        getCachedDetails(lat, lng, detail)?.label

    suspend fun resolveDetails(lat: Double, lng: Double, detail: String = "poi"): ResolvedPlaceInfo? {
        if (!PlaceClusterer.isValidCoordinate(lat, lng)) return null
        val key = coordKey(lat, lng, detail)
        cache[key]?.let { return it }

        val resolved = withContext(Dispatchers.IO) {
            // 1. Try Piks server's cached Nominatim POI endpoint first
            val fromServer = try {
                val res = api.getPlaceName(lat, lng, detail)
                val lbl = res.label?.takeIf { it.isNotBlank() }
                if (lbl != null) {
                    ResolvedPlaceInfo(
                        label = lbl,
                        establishment = res.establishment?.takeIf { it.isNotBlank() },
                        addressLine = res.addressLine?.takeIf { it.isNotBlank() },
                    )
                } else {
                    null
                }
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
                        val road = addr.thoroughfare?.takeIf { it.isNotBlank() }
                        val city = addr.locality?.takeIf { it.isNotBlank() }
                            ?: addr.subAdminArea?.takeIf { it.isNotBlank() }
                        val region = addr.adminArea?.takeIf { it.isNotBlank() }
                        val country = addr.countryName?.takeIf { it.isNotBlank() }
                        val venue = if (detail == "poi") {
                            addr.featureName?.trim()?.takeIf { fn ->
                                fn.length >= 2 &&
                                    !fn.matches(Regex("^\\d+[a-zA-Z]?$")) &&
                                    !fn.equals(addr.subThoroughfare, ignoreCase = true) &&
                                    !fn.equals(road, ignoreCase = true) &&
                                    !fn.equals(city, ignoreCase = true) &&
                                    !fn.equals(region, ignoreCase = true) &&
                                    !fn.equals(country, ignoreCase = true)
                            }
                        } else {
                            null
                        }
                        val addrParts = buildList {
                            if (detail == "poi" && road != null) {
                                add(road)
                                (city ?: region)?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                                country?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                            } else {
                                city?.let(::add)
                                region?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                                country?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                            }
                        }
                        val addressLine = addrParts.joinToString(", ").takeIf { it.isNotBlank() }
                        val label = if (venue != null) {
                            buildList {
                                add(venue)
                                (city ?: region)?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                                country?.takeIf { p -> none { it.equals(p, ignoreCase = true) } }?.let(::add)
                            }.joinToString(", ")
                        } else {
                            addressLine
                        }
                        if (!label.isNullOrBlank()) {
                            ResolvedPlaceInfo(
                                label = label,
                                establishment = venue,
                                addressLine = addressLine,
                            )
                        } else {
                            null
                        }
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

        if (resolved != null) {
            cache[key] = resolved
            try {
                prefs.edit().putString(key, json.encodeToString(resolved)).apply()
            } catch (_: Exception) {
            }
            _version.value += 1
        }
        return resolved
    }

    suspend fun resolve(lat: Double, lng: Double, detail: String = "poi"): String? =
        resolveDetails(lat, lng, detail)?.label
}
