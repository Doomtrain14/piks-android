package com.piks.android.media

import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.MemoryYearGroup
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure date matching & grouping helpers for "On This Day" Memories.
 */
object MemoriesHelper {
    fun buildMemoriesFromItems(
        items: List<MediaItem>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MemoryYearGroup> {
        val grouped = LinkedHashMap<Int, MutableList<MediaItem>>()
        for (item in items) {
            val takenDate = parseTakenLocalDate(item.takenAt, zoneId) ?: continue
            if (takenDate.year < today.year &&
                takenDate.monthValue == today.monthValue &&
                takenDate.dayOfMonth == today.dayOfMonth
            ) {
                grouped.getOrPut(takenDate.year) { mutableListOf() }.add(item)
            }
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (year, list) ->
                MemoryYearGroup(
                    year = year,
                    yearsAgo = today.year - year,
                    items = list,
                )
            }
    }

    fun formatYearsAgo(yearsAgo: Int): String = when (yearsAgo) {
        1 -> "1 year ago"
        else -> "$yearsAgo years ago"
    }

    private fun parseTakenLocalDate(iso: String?, zoneId: ZoneId): LocalDate? {
        if (iso.isNullOrBlank()) return null
        return try {
            Instant.parse(iso).atZone(zoneId).toLocalDate()
        } catch (_: Exception) {
            try {
                LocalDate.parse(iso.take(10))
            } catch (_: Exception) {
                null
            }
        }
    }
}
