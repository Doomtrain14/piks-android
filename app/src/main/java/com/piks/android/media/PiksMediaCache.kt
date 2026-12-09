package com.piks.android.media

import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class MediaCacheStats(
    val usedBytes: Long,
    val vaultBytes: Long,
    val fileCount: Int,
)

/**
 * High-throughput LRU disk cache for photos, thumbnails, and streamed video chunks
 * (both standard and decrypted vault media).
 *
 * - Lock-free concurrent reads (writes commit via atomic temp-file rename) so 20+ grid
 *   thumbnails decode in parallel with zero lock contention during fast scrolling.
 * - Supports non-blocking `putAsync(...)` backed by a write-behind RAM map so flash I/O
 *   never stalls Coil thumbnails, Lightbox HD photo display, or ExoPlayer video reads.
 * - Isolates decrypted vault files in `vault/` so locking the Vault or signing out
 *   immediately wipes decrypted media from disk and pending RAM writes.
 */
class PiksMediaCache(
    private val rootDir: File,
    private val maxBytesProvider: () -> Long,
) {
    private val standardDir: File = File(rootDir, "standard")
    private val vaultDir: File = File(rootDir, "vault")
    private val writeLock = Any()
    private val approxTotalBytes = AtomicLong(0L)
    private val sizeInitialized = AtomicBoolean(false)
    private val accessTimes = ConcurrentHashMap<String, Long>()
    private val pendingWrites = ConcurrentHashMap<String, ByteArray>()
    private val vaultClearGeneration = AtomicLong(0L)

    private val asyncWriter: ExecutorService = Executors.newFixedThreadPool(
        2,
        object : ThreadFactory {
            private val idx = AtomicInteger(1)
            override fun newThread(r: Runnable): Thread = Thread(r, "piks-cache-io-${idx.getAndIncrement()}").apply {
                isDaemon = true
            }
        },
    )

    init {
        standardDir.mkdirs()
        vaultDir.mkdirs()
    }

    private fun pendingKey(key: String, vault: Boolean): String = "${if (vault) "v" else "s"}:$key"

    fun contains(key: String, vault: Boolean): Boolean {
        if (maxBytesProvider() <= 0L) return false
        if (pendingWrites.containsKey(pendingKey(key, vault))) return true
        val file = fileFor(key, vault)
        return file.exists() && file.isFile && file.length() > 0L
    }

    /**
     * Zero-copy File handle for Coil ImageSource decoding directly from disk without allocating
     * intermediate ByteArrays on every grid thumbnail.
     */
    fun fileForRead(key: String, vault: Boolean): File? {
        if (maxBytesProvider() <= 0L) return null
        val file = fileFor(key, vault)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        accessTimes[file.absolutePath] = System.currentTimeMillis()
        return file
    }

    fun get(key: String, vault: Boolean): ByteArray? {
        if (maxBytesProvider() <= 0L) return null
        pendingWrites[pendingKey(key, vault)]?.let { return it }
        val file = fileFor(key, vault)
        if (!file.exists() || !file.isFile) return null
        return try {
            val bytes = file.readBytes()
            // Record exact LRU touch in RAM (zero flash metadata write on every scroll read)
            accessTimes[file.absolutePath] = System.currentTimeMillis()
            bytes
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Non-blocking write-behind cache insert: immediately makes `bytes` visible to `get()`
     * and `contains()` while persisting to disk on a background I/O thread.
     */
    fun putAsync(key: String, bytes: ByteArray, vault: Boolean) {
        val maxBytes = maxBytesProvider()
        if (maxBytes <= 0L || bytes.size.toLong() > maxBytes) return
        val pKey = pendingKey(key, vault)
        val gen = vaultClearGeneration.get()
        // Copy vault bytes so caller can zero its own RAM buffer without racing background flash flush
        val safeBytes = if (vault) bytes.copyOf() else bytes
        pendingWrites[pKey] = safeBytes
        try {
            asyncWriter.execute {
                try {
                    if (vault && vaultClearGeneration.get() != gen) return@execute
                    put(key, safeBytes, vault)
                } finally {
                    pendingWrites.remove(pKey, safeBytes)
                    if (vault) safeBytes.fill(0)
                }
            }
        } catch (_: Exception) {
            pendingWrites.remove(pKey, safeBytes)
            if (vault) safeBytes.fill(0)
        }
    }

    fun put(key: String, bytes: ByteArray, vault: Boolean) {
        val maxBytes = maxBytesProvider()
        if (maxBytes <= 0L) return
        if (bytes.size.toLong() > maxBytes) return

        val dir = if (vault) vaultDir else standardDir
        val dest = fileFor(key, vault)
        val tmp = File(dir, "${dest.name}.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            if (!dir.exists()) dir.mkdirs()
            tmp.writeBytes(bytes)
            val prevLen = if (dest.exists()) dest.length() else 0L
            if (!tmp.renameTo(dest)) {
                synchronized(writeLock) {
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        dest.writeBytes(bytes)
                        tmp.delete()
                    }
                }
            }
            val now = System.currentTimeMillis()
            dest.setLastModified(now)
            accessTimes[dest.absolutePath] = now

            ensureSizeInitialized()
            val updatedTotal = approxTotalBytes.addAndGet(bytes.size.toLong() - prevLen).coerceAtLeast(0L)
            // Only scan directory when cache actually exceeds maxBytes (O(1) fast path while under budget)
            if (updatedTotal > maxBytes) {
                synchronized(writeLock) {
                    trimLocked(maxBytes)
                }
            }
        } catch (_: Exception) {
            tmp.delete()
        }
    }

    fun trimToLimit(limitBytes: Long = maxBytesProvider()) = synchronized(writeLock) {
        if (limitBytes <= 0L) {
            clearAllLocked()
        } else {
            trimLocked(limitBytes)
        }
    }

    fun clearVaultCache() = synchronized(writeLock) {
        vaultClearGeneration.incrementAndGet()
        val it = pendingWrites.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (entry.key.startsWith("v:")) {
                it.remove()
            }
        }
        deleteDirContents(vaultDir)
        recomputeApproxSizeLocked()
    }

    fun clearAll() = synchronized(writeLock) {
        clearAllLocked()
    }

    fun getStats(): MediaCacheStats = synchronized(writeLock) {
        val stdFiles = listDataFiles(standardDir)
        val vaultFiles = listDataFiles(vaultDir)
        val stdBytes = stdFiles.sumOf { it.length() }
        val vaultBytes = vaultFiles.sumOf { it.length() }
        approxTotalBytes.set(stdBytes + vaultBytes)
        sizeInitialized.set(true)
        MediaCacheStats(
            usedBytes = stdBytes + vaultBytes,
            vaultBytes = vaultBytes,
            fileCount = stdFiles.size + vaultFiles.size,
        )
    }

    private fun ensureSizeInitialized() {
        if (sizeInitialized.compareAndSet(false, true)) {
            synchronized(writeLock) {
                recomputeApproxSizeLocked()
            }
        }
    }

    private fun recomputeApproxSizeLocked() {
        val total = (listDataFiles(standardDir) + listDataFiles(vaultDir)).sumOf { it.length() }
        approxTotalBytes.set(total)
        sizeInitialized.set(true)
    }

    private fun fileFor(key: String, vault: Boolean): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(if (vault) vaultDir else standardDir, safe)
    }

    private fun clearAllLocked() {
        vaultClearGeneration.incrementAndGet()
        pendingWrites.clear()
        deleteDirContents(standardDir)
        deleteDirContents(vaultDir)
        accessTimes.clear()
        approxTotalBytes.set(0L)
        sizeInitialized.set(true)
    }

    private fun trimLocked(targetBytes: Long) {
        val all = (listDataFiles(standardDir) + listDataFiles(vaultDir))
            .sortedBy { accessTimes[it.absolutePath] ?: it.lastModified() }
        var total = all.sumOf { it.length() }
        if (total <= targetBytes) {
            approxTotalBytes.set(total)
            return
        }

        for (file in all) {
            if (total <= targetBytes) break
            val len = file.length()
            if (file.delete()) {
                accessTimes.remove(file.absolutePath)
                total -= len
            }
        }
        approxTotalBytes.set(total.coerceAtLeast(0L))
    }

    private fun listDataFiles(dir: File): List<File> {
        val files = dir.listFiles() ?: return emptyList()
        return files.filter { it.isFile && !it.name.endsWith(".tmp") }
    }

    private fun deleteDirContents(dir: File) {
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    companion object {
        private const val TOUCH_INTERVAL_MS = 60_000L

        fun photoKey(mediaId: String): String = "photo_$mediaId"
        fun thumbKey(mediaId: String): String = "thumb_$mediaId"
        fun videoHeaderKey(mediaId: String): String = "vhead_$mediaId"
        fun videoChunkKey(mediaId: String, chunkIndex: Int): String = "vchunk_${mediaId}_$chunkIndex"
        fun stdVideoBlockKey(mediaId: String, blockIndex: Int): String = "svblk_${mediaId}_$blockIndex"
    }
}
