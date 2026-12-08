package com.piks.android.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
import com.piks.android.data.api.ApiException
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.OutputStream

data class PreparedShareFile(
    val uri: Uri,
    val mimeType: String,
    val filename: String,
)

/**
 * Downloads standard or zero-knowledge encrypted originals into Downloads/Piks
 * or prepares a FileProvider share URI using constant-memory streaming.
 */
class MediaDownloader(
    private val context: Context,
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val mediaCache: PiksMediaCache,
) {
    suspend fun downloadToDevice(
        item: MediaItem,
        onProgress: (stage: String, percent: Int?) -> Unit = { _, _ -> },
    ): String = withContext(Dispatchers.IO) {
        val (filename, mimeType) = resolveNameAndMime(item)
        streamIntoDownloads(filename, mimeType) { out ->
            streamMediaToOutput(item, out, onProgress)
        }
        onProgress("Saved", 100)
        filename
    }

    /**
     * Copies a local file (e.g., an edited photo export) cleanly into Downloads/Piks.
     */
    suspend fun saveLocalFileToDownloads(
        sourceFile: File,
        filename: String,
        mimeType: String = "image/jpeg",
    ): String = withContext(Dispatchers.IO) {
        streamIntoDownloads(filename, mimeType) { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out)
            }
            out.flush()
        }
        filename
    }

    /**
     * Prepares a temporary file in cacheDir/piks_share and returns a FileProvider content URI
     * so the user can share or open-with any photo or video directly from Lightbox.
     */
    suspend fun prepareShareFile(
        item: MediaItem,
        onProgress: (stage: String, percent: Int?) -> Unit = { _, _ -> },
    ): PreparedShareFile = withContext(Dispatchers.IO) {
        val (rawFilename, mimeType) = resolveNameAndMime(item)
        val safeName = rawFilename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "piks_share.bin" }
        val shareDir = File(context.cacheDir, "piks_share").apply { mkdirs() }
        pruneOldShareFiles(shareDir)

        val dest = File(shareDir, "${item.id.take(8)}_$safeName")
        val tmp = File(shareDir, "${item.id.take(8)}_$safeName.tmp")
        try {
            // Fast path: if photo is already cached decrypted in LRU disk cache, copy directly
            val cachedBytes = if (!item.isVideo) {
                mediaCache.get(PiksMediaCache.photoKey(item.id), vault = item.isEncrypted)
            } else {
                null
            }
            if (cachedBytes != null) {
                onProgress("Preparing share", 85)
                tmp.writeBytes(cachedBytes)
            } else {
                tmp.outputStream().use { out ->
                    streamMediaToOutput(item, out, onProgress)
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            onProgress("Ready", 100)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                dest,
            )
            PreparedShareFile(uri = uri, mimeType = mimeType, filename = rawFilename)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private suspend fun resolveNameAndMime(item: MediaItem): Pair<String, String> {
        val defaultName = if (item.isVideo) "piks_${item.id.take(8)}.mp4" else "piks_${item.id.take(8)}.jpg"
        val defaultMime = if (item.isVideo) "video/mp4" else "image/jpeg"
        return if (item.isEncrypted) {
            val meta = vaultManager.getDecryptedMetadata(item)
            Pair(meta?.filename ?: defaultName, meta?.mimeType ?: defaultMime)
        } else {
            Pair(item.filename ?: defaultName, item.mimeType ?: defaultMime)
        }
    }

    private fun streamMediaToOutput(
        item: MediaItem,
        out: OutputStream,
        onProgress: (stage: String, percent: Int?) -> Unit,
    ) {
        if (item.isEncrypted) {
            val fileKey = vaultManager.unwrapItemFileKey(item)
                ?: throw IllegalStateException("Unlock your Vault to access encrypted media")
            try {
                onProgress("Downloading & decrypting", 0)
                val req = Request.Builder().url(api.mediaBlobUrl(item.id)).get().build()
                api.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw ApiException(resp.code, "HTTP ${resp.code} downloading encrypted media")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty response body")
                    body.byteStream().use { input ->
                        PiksCryptoEngine.decryptStreamPiks1(input, out, fileKey) { written, total ->
                            val pct = if (total > 0L) ((written * 100L) / total).toInt().coerceIn(0, 100) else null
                            onProgress("Downloading & decrypting", pct)
                        }
                    }
                }
            } finally {
                fileKey.fill(0)
            }
        } else {
            onProgress("Downloading", 0)
            val req = Request.Builder().url(api.mediaBlobUrl(item.id, download = true)).get().build()
            api.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw ApiException(resp.code, "HTTP ${resp.code} downloading media")
                }
                val body = resp.body ?: throw IllegalStateException("Empty response body")
                val total = body.contentLength().let { if (it > 0L) it else item.sizeBytes }
                val buf = ByteArray(64 * 1024)
                var written = 0L
                var lastReport = 0L
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        written += read.toLong()
                        if (written - lastReport >= 64 * 1024 || (total > 0L && written >= total)) {
                            lastReport = written
                            val pct = if (total > 0L) ((written * 100L) / total).toInt().coerceIn(0, 100) else null
                            onProgress("Downloading", pct)
                        }
                    }
                }
                out.flush()
            }
        }
    }

    private fun pruneOldShareFiles(shareDir: File) {
        val now = System.currentTimeMillis()
        val files = shareDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.forEachIndexed { idx, file ->
            if (idx >= 5 || now - file.lastModified() > 30L * 60L * 1000L) {
                file.delete()
            }
        }
    }

    private fun streamIntoDownloads(
        filename: String,
        mimeType: String,
        writer: (OutputStream) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Piks")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create download entry")
            try {
                resolver.openOutputStream(uri)?.use(writer)
                    ?: throw IllegalStateException("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                // Clean up partial/corrupt pending download entry on failure
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Piks",
            ).apply { mkdirs() }
            val dest = File(dir, filename)
            val tmp = File(dir, "$filename.piks.tmp")
            try {
                tmp.outputStream().use(writer)
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        }
    }
}
