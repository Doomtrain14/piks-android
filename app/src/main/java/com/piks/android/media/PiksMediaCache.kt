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
    val thumbUsedBytes: Long = 0L,
    val thumbCipherBytes: Long = 0L,
    val thumbFileCount: Int = 0,
)

/**
 * High-throughput LRU disk cache with two independent storage pools:
 * 1. Media pool (`standard/`, `vault/`): full-resolution photos & streamed video chunks (`maxBytesProvider`).
 * 2. Thumbnail pool (`thumbs/`, `thumbs_cipher/`, `thumbs_vault/`): dedicated thumbnail budget
 *    (`maxThumbBytesProvider`, default 100 MB) so streaming videos or viewing full-res photos never evicts thumbnails.
 *
 * Security invariant:
 * - Decrypted vault files live in `vault/` and `thumbs_vault/`, both wiped immediately by `clearVaultCache()`.
 * - `thumbs_cipher/` stores ONLY raw encrypted PIKS1 ciphertext so encrypted thumbnails survive Vault locks
 *   and decrypt locally on unlock with zero server requests; wiped on `clearThumbCache()` or `clearAll()` (logout).
 */
class PiksMediaCache(
    private val rootDir: File,
    private val maxBytesProvider: () -> Long,
    private val maxThumbBytesProvider: () -> Long = { DEFAULT_MAX_THUMB_BYTES },
) {
    constructor(
        rootDir: File,
        maxBytesProvider: () -> Long,
    ) : this(rootDir, maxBytesProvider, { DEFAULT_MAX_THUMB_BYTES })
    private val standardDir: File = File(rootDir, "standard")
    private val vaultDir: File = File(rootDir, "vault")
    private val thumbsDir: File = File(rootDir, "thumbs")
    private val thumbsVaultDir: File = File(rootDir, "thumbs_vault")
    private val thumbsCipherDir: File = File(rootDir, "thumbs_cipher")

    private val writeLock = Any()
    private val approxMediaBytes = AtomicLong(0L)
    private val approxThumbBytes = AtomicLong(0L)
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
        thumbsDir.mkdirs()
        thumbsVaultDir.mkdirs()
        thumbsCipherDir.mkdirs()
    }

    private fun isThumbKey(key: String): Boolean = key.startsWith("thumb_")

    private fun pendingKey(key: String, vault: Boolean): String = when {
        isThumbKey(key) && vault -> "tv:$key"
        isThumbKey(key) -> "ts:$key"
        vault -> "v:$key"
        else -> "s:$key"
    }

    private fun cipherPendingKey(mediaId: String): String = "tc:$mediaId"

    private fun budgetForKey(key: String): Long =
        if (isThumbKey(key)) maxThumbBytesProvider() else maxBytesProvider()

    fun contains(key: String, vault: Boolean): Boolean {
        if (budgetForKey(key) <= 0L) return false
        if (pendingWrites.containsKey(pendingKey(key, vault))) return true
        val file = fileFor(key, vault)
        return file.exists() && file.isFile && file.length() > 0L
    }

    /**
     * Zero-copy File handle for Coil ImageSource decoding directly from disk without allocating
     * intermediate ByteArrays on every grid thumbnail.
     */
    fun fileForRead(key: String, vault: Boolean): File? {
        if (budgetForKey(key) <= 0L) return null
        val file = fileFor(key, vault)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        accessTimes[file.absolutePath] = System.currentTimeMillis()
        return file
    }

    fun get(key: String, vault: Boolean): ByteArray? {
        if (budgetForKey(key) <= 0L) return null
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

    /** Reads raw encrypted PIKS1 thumbnail ciphertext from the persistent thumbnail cache (survives Vault lock). */
    fun getThumbCipher(mediaId: String): ByteArray? {
        if (maxThumbBytesProvider() <= 0L) return null
        pendingWrites[cipherPendingKey(mediaId)]?.let { return it }
        val file = thumbCipherFileFor(mediaId)
        if (!file.exists() || !file.isFile) return null
        return try {
            val bytes = file.readBytes()
            accessTimes[file.absolutePath] = System.currentTimeMillis()
            bytes
        } catch (_: Exception) {
            null
        }
    }

    /** Non-blocking write of raw encrypted PIKS1 thumbnail ciphertext into `thumbs_cipher/`. */
    fun putThumbCipherAsync(mediaId: String, cipherBytes: ByteArray) {
        val maxBytes = maxThumbBytesProvider()
        if (maxBytes <= 0L || cipherBytes.isEmpty() || cipherBytes.size.toLong() > maxBytes) return
        val pKey = cipherPendingKey(mediaId)
        val safeBytes = cipherBytes.copyOf()
        pendingWrites[pKey] = safeBytes
        try {
            asyncWriter.execute {
                try {
                    putThumbCipher(mediaId, safeBytes)
                } finally {
                    pendingWrites.remove(pKey, safeBytes)
                }
            }
        } catch (_: Exception) {
            pendingWrites.remove(pKey, safeBytes)
        }
    }

    fun putThumbCipher(mediaId: String, cipherBytes: ByteArray) {
        val maxBytes = maxThumbBytesProvider()
        if (maxBytes <= 0L || cipherBytes.isEmpty() || cipherBytes.size.toLong() > maxBytes) return
        writeFileAndTrack(
            dir = thumbsCipherDir,
            dest = thumbCipherFileFor(mediaId),
            bytes = cipherBytes,
            isThumb = true,
            maxBytes = maxBytes,
        )
    }

    /**
     * Non-blocking write-behind cache insert: immediately makes `bytes` visible to `get()`
     * and `contains()` while persisting to disk on a background I/O thread.
     */
    fun putAsync(key: String, bytes: ByteArray, vault: Boolean) {
        val maxBytes = budgetForKey(key)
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
        val isThumb = isThumbKey(key)
        val maxBytes = if (isThumb) maxThumbBytesProvider() else maxBytesProvider()
        if (maxBytes <= 0L || bytes.size.toLong() > maxBytes) return
        val dir = dirFor(key, vault)
        writeFileAndTrack(
            dir = dir,
            dest = fileFor(key, vault),
            bytes = bytes,
            isThumb = isThumb,
            maxBytes = maxBytes,
        )
    }

    private fun writeFileAndTrack(
        dir: File,
        dest: File,
        bytes: ByteArray,
        isThumb: Boolean,
        maxBytes: Long,
    ) {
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
            val counter = if (isThumb) approxThumbBytes else approxMediaBytes
            val updatedTotal = counter.addAndGet(bytes.size.toLong() - prevLen).coerceAtLeast(0L)
            if (updatedTotal > maxBytes) {
                synchronized(writeLock) {
                    if (isThumb) trimThumbsLocked(maxBytes) else trimMediaLocked(maxBytes)
                }
            }
        } catch (_: Exception) {
            tmp.delete()
        }
    }

    fun trimToLimit(limitBytes: Long = maxBytesProvider()) = synchronized(writeLock) {
        if (limitBytes <= 0L) {
            clearMediaOnlyLocked()
        } else {
            trimMediaLocked(limitBytes)
        }
    }

    fun trimThumbToLimit(limitBytes: Long = maxThumbBytesProvider()) = synchronized(writeLock) {
        if (limitBytes <= 0L) {
            clearThumbCacheLocked()
        } else {
            trimThumbsLocked(limitBytes)
        }
    }

    /** Wipes decrypted Vault plaintext (`vault/` and `thumbs_vault/`), preserving opaque ciphertext in `thumbs_cipher/`. */
    fun clearVaultCache() = synchronized(writeLock) {
        vaultClearGeneration.incrementAndGet()
        val it = pendingWrites.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (entry.key.startsWith("v:") || entry.key.startsWith("tv:")) {
                it.remove()
            }
        }
        deleteDirContents(vaultDir)
        deleteDirContents(thumbsVaultDir)
        recomputeApproxSizesLocked()
    }

    fun clearMediaOnly() = synchronized(writeLock) {
        clearMediaOnlyLocked()
    }

    fun clearThumbCache() = synchronized(writeLock) {
        clearThumbCacheLocked()
    }

    fun clearAll() = synchronized(writeLock) {
        clearAllLocked()
    }

    fun getStats(): MediaCacheStats = synchronized(writeLock) {
        val stdFiles = listDataFiles(standardDir)
        val vaultFiles = listDataFiles(vaultDir)
        val thumbStdFiles = listDataFiles(thumbsDir)
        val thumbVaultFiles = listDataFiles(thumbsVaultDir)
        val thumbCipherFiles = listDataFiles(thumbsCipherDir)

        val stdBytes = stdFiles.sumOf { it.length() }
        val vaultBytes = vaultFiles.sumOf { it.length() }
        val thumbStdBytes = thumbStdFiles.sumOf { it.length() }
        val thumbVaultBytes = thumbVaultFiles.sumOf { it.length() }
        val thumbCipherBytes = thumbCipherFiles.sumOf { it.length() }
        val thumbTotalBytes = thumbStdBytes + thumbVaultBytes + thumbCipherBytes

        approxMediaBytes.set(stdBytes + vaultBytes)
        approxThumbBytes.set(thumbTotalBytes)
        sizeInitialized.set(true)

        MediaCacheStats(
            usedBytes = stdBytes + vaultBytes,
            vaultBytes = vaultBytes,
            fileCount = stdFiles.size + vaultFiles.size,
            thumbUsedBytes = thumbTotalBytes,
            thumbCipherBytes = thumbCipherBytes,
            thumbFileCount = thumbStdFiles.size + thumbVaultFiles.size + thumbCipherFiles.size,
        )
    }

    private fun ensureSizeInitialized() {
        if (sizeInitialized.compareAndSet(false, true)) {
            synchronized(writeLock) {
                recomputeApproxSizesLocked()
            }
        }
    }

    private fun recomputeApproxSizesLocked() {
        val mediaTotal = (listDataFiles(standardDir) + listDataFiles(vaultDir)).sumOf { it.length() }
        val thumbTotal = (listDataFiles(thumbsDir) + listDataFiles(thumbsVaultDir) + listDataFiles(thumbsCipherDir))
            .sumOf { it.length() }
        approxMediaBytes.set(mediaTotal)
        approxThumbBytes.set(thumbTotal)
        sizeInitialized.set(true)
    }

    private fun dirFor(key: String, vault: Boolean): File = when {
        isThumbKey(key) && vault -> thumbsVaultDir
        isThumbKey(key) -> thumbsDir
        vault -> vaultDir
        else -> standardDir
    }

    private fun fileFor(key: String, vault: Boolean): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dirFor(key, vault), safe)
    }

    private fun thumbCipherFileFor(mediaId: String): File {
        val safe = "tc_$mediaId".replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(thumbsCipherDir, safe)
    }

    private fun clearMediaOnlyLocked() {
        vaultClearGeneration.incrementAndGet()
        val it = pendingWrites.entries.iterator()
        while (it.hasNext()) {
            val k = it.next().key
            if (k.startsWith("s:") || k.startsWith("v:")) it.remove()
        }
        deleteDirContents(standardDir)
        deleteDirContents(vaultDir)
        approxMediaBytes.set(0L)
        sizeInitialized.set(true)
    }

    private fun clearThumbCacheLocked() {
        val it = pendingWrites.entries.iterator()
        while (it.hasNext()) {
            val k = it.next().key
            if (k.startsWith("ts:") || k.startsWith("tv:") || k.startsWith("tc:")) it.remove()
        }
        deleteDirContents(thumbsDir)
        deleteDirContents(thumbsVaultDir)
        deleteDirContents(thumbsCipherDir)
        approxThumbBytes.set(0L)
        sizeInitialized.set(true)
    }

    private fun clearAllLocked() {
        vaultClearGeneration.incrementAndGet()
        pendingWrites.clear()
        deleteDirContents(standardDir)
        deleteDirContents(vaultDir)
        deleteDirContents(thumbsDir)
        deleteDirContents(thumbsVaultDir)
        deleteDirContents(thumbsCipherDir)
        accessTimes.clear()
        approxMediaBytes.set(0L)
        approxThumbBytes.set(0L)
        sizeInitialized.set(true)
    }

    private fun trimMediaLocked(targetBytes: Long) {
        val all = (listDataFiles(standardDir) + listDataFiles(vaultDir))
            .sortedBy { accessTimes[it.absolutePath] ?: it.lastModified() }
        var total = all.sumOf { it.length() }
        if (total <= targetBytes) {
            approxMediaBytes.set(total)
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
        approxMediaBytes.set(total.coerceAtLeast(0L))
    }

    private fun trimThumbsLocked(targetBytes: Long) {
        val all = (listDataFiles(thumbsDir) + listDataFiles(thumbsVaultDir) + listDataFiles(thumbsCipherDir))
            .sortedBy { accessTimes[it.absolutePath] ?: it.lastModified() }
        var total = all.sumOf { it.length() }
        if (total <= targetBytes) {
            approxThumbBytes.set(total)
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
        approxThumbBytes.set(total.coerceAtLeast(0L))
    }

    private fun listDataFiles(dir: File): List<File> {
        val files = dir.listFiles() ?: return emptyList()
        return files.filter { it.isFile && !it.name.endsWith(".tmp") }
    }

    private fun deleteDirContents(dir: File) {
        dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    companion object {
        private const val DEFAULT_MAX_THUMB_BYTES = 500L * 1024L * 1024L

        fun photoKey(mediaId: String): String = "photo_$mediaId"
        fun thumbKey(mediaId: String): String = "thumb_$mediaId"
        fun videoHeaderKey(mediaId: String): String = "vhead_$mediaId"
        fun videoChunkKey(mediaId: String, chunkIndex: Int): String = "vchunk_${mediaId}_$chunkIndex"
        fun stdVideoBlockKey(mediaId: String, blockIndex: Int): String = "svblk_${mediaId}_$blockIndex"
    }
}
