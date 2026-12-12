package com.piks.android.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Lightweight thread-safe in-app ring-buffer logger for inspecting runtime events on device.
 */
class DiagnosticLogger(
    private val maxEntries: Int = 200,
) {
    data class Entry(
        val id: String = UUID.randomUUID().toString(),
        val timestampMs: Long = System.currentTimeMillis(),
        val category: String,
        val message: String,
    )

    private val lock = Any()
    private val entries = ArrayDeque<Entry>(maxEntries)

    fun log(category: String, message: String) {
        synchronized(lock) {
            if (entries.size >= maxEntries) {
                entries.removeFirst()
            }
            entries.addLast(Entry(category = category, message = message))
        }
    }

    /** Returns entries newest-first for UI inspection. */
    fun snapshot(): List<Entry> = synchronized(lock) {
        entries.toList().asReversed()
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
        }
    }

    fun exportText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val snap = snapshot()
        if (snap.isEmpty()) return "(No diagnostic events recorded yet)"
        return snap.joinToString("\n") { e ->
            "[${fmt.format(Date(e.timestampMs))}] [${e.category}] ${e.message}"
        }
    }
}
