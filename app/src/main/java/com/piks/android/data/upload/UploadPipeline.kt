package com.piks.android.data.upload

import android.content.Context
import android.net.Uri
import com.piks.android.crypto.Piks1Format
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
import com.piks.android.data.api.ApiException
import com.piks.android.data.api.EncryptedMediaMetadata
import com.piks.android.data.api.InitUploadPayload
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.db.BackedUpMediaEntity
import com.piks.android.data.db.MediaUploadMetaEntity
import com.piks.android.data.db.PiksDatabase
import com.piks.android.data.db.UploadTaskEntity
import com.piks.android.data.db.UploadTaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

sealed class UploadOutcome {
    data class Uploaded(val mediaId: String) : UploadOutcome()
    data class Duplicate(val existingId: String) : UploadOutcome()
    data object VaultLocked : UploadOutcome()
    data class RetryableError(val message: String) : UploadOutcome()
    data class PermanentError(val message: String) : UploadOutcome()
}

/**
 * Executes a single media upload end-to-end:
 * 1. Streaming SHA-256 (or keyed blind HMAC when encrypted) + server duplicate check
 * 2. Metadata & EXIF extraction (+ client thumbnail generation for encrypted items)
 * 3. Resumable chunked upload (standard 5 MiB chunks or streaming PIKS1 1 MiB AES-GCM chunks batched to 4-5 MiB)
 * 4. Completion & local backed-up ledger update
 */
class UploadPipeline(
    private val context: Context,
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val db: PiksDatabase,
) {
    private val queueDao = db.uploadQueueDao()
    private val backedUpDao = db.backedUpMediaDao()
    private val mediaUploadMetaDao = db.mediaUploadMetaDao()
    private val mediaCompressor = MediaCompressor(context)
    // Bound memory/hardware codec pressure while multiple uploads run in parallel
    private val photoCompressionSemaphore = Semaphore(2)
    private val videoCompressionSemaphore = Semaphore(1)

    suspend fun execute(
        task: UploadTaskEntity,
        onProgress: suspend (progress: Int, stage: String) -> Unit,
    ): UploadOutcome {
        val uri = Uri.parse(task.uriString)
        val resolver = context.contentResolver

        // Verify source is still readable
        val actualSize = resolveReadableSize(uri, task.fileSize)
        if (actualSize <= 0L) {
            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.FAILED,
                progress = 0,
                errorMessage = "Source file is no longer accessible",
            )
            return UploadOutcome.PermanentError("Source file not accessible")
        }

        val bgKeys = if (task.encrypt) {
            vaultManager.getBackgroundKeys() ?: run {
                queueDao.updateProgress(
                    id = task.id,
                    status = UploadTaskStatus.PAUSED_VAULT_LOCKED,
                    progress = 0,
                    errorMessage = "Unlock Vault or enable background encrypted backup",
                )
                return UploadOutcome.VaultLocked
            }
        } else {
            null
        }

        var compressedResult: CompressedMediaResult? = null
        try {
            // Step 1: Hash & Duplicate Check on original source file
            queueDao.updateProgress(task.id, UploadTaskStatus.HASHING, 5)
            onProgress(5, "Checking duplicates")

            val rawSha256 = resolver.openInputStream(uri)?.use { PiksCryptoEngine.sha256Hex(it) }
                ?: throw IOException("Unable to read source media")

            val contentHash = if (task.encrypt && bgKeys != null) {
                PiksCryptoEngine.computeBlindDedupHash(bgKeys.second, rawSha256)
            } else {
                rawSha256
            }

            val duplicate = api.checkDuplicate(contentHash)
            if (duplicate != null) {
                queueDao.updateProgress(
                    id = task.id,
                    status = UploadTaskStatus.DUPLICATE,
                    progress = 100,
                    contentHash = contentHash,
                    errorMessage = "Already in library",
                )
                recordBackedUp(task, contentHash, duplicate.id)
                cleanupCacheCopy(task)
                return UploadOutcome.Duplicate(duplicate.id)
            }

            // Step 2: Extract original EXIF / metadata before any compression
            val extractedOriginal = MediaMetadataExtractor.extract(
                context = context,
                uri = uri,
                mediaType = task.mediaType,
                generateThumbnail = task.encrypt,
                fallbackTimestampMs = if (task.dateModifiedSec > 0) task.dateModifiedSec * 1000L else task.createdAtMs,
            )

            // Step 3: Optional Storage Saver on-device compression
            var uploadUri = uri
            var uploadSize = actualSize
            var uploadDisplayName = task.displayName
            var uploadMimeType = task.mimeType
            var uploadExtracted = extractedOriginal
            var compressedUsed = false

            if (task.compress) {
                queueDao.updateProgress(task.id, UploadTaskStatus.COMPRESSING, 8, contentHash = contentHash)
                onProgress(8, "Compressing (Storage Saver)")
                val compressSemaphore = if (task.mediaType == "video") {
                    videoCompressionSemaphore
                } else {
                    photoCompressionSemaphore
                }
                compressedResult = compressSemaphore.withPermit {
                    mediaCompressor.compress(
                        uri = uri,
                        mediaType = task.mediaType,
                        displayName = task.displayName,
                        mimeType = task.mimeType,
                        originalSize = actualSize,
                    ) { pct ->
                        val scaled = (8 + (pct * 0.14).toInt()).coerceIn(8, 22)
                        queueDao.updateProgress(task.id, UploadTaskStatus.COMPRESSING, scaled, contentHash = contentHash)
                        onProgress(scaled, "Compressing ($pct%)")
                    }
                }
                if (compressedResult != null) {
                    uploadUri = Uri.fromFile(compressedResult.file)
                    uploadSize = compressedResult.file.length()
                    uploadDisplayName = compressedResult.displayName
                    uploadMimeType = compressedResult.mimeType
                    uploadExtracted = extractedOriginal.copy(
                        width = compressedResult.width ?: extractedOriginal.width,
                        height = compressedResult.height ?: extractedOriginal.height,
                    )
                    compressedUsed = true
                }
            }

            // Step 4: Encrypt + Upload OR Standard Upload
            val effectiveQuality = if (compressedUsed) "storage_saver" else "original"
            val uploadedMediaId = if (task.encrypt && bgKeys != null) {
                uploadEncrypted(
                    task = task,
                    uri = uploadUri,
                    displayName = uploadDisplayName,
                    mimeType = uploadMimeType,
                    actualSize = uploadSize,
                    contentHash = contentHash,
                    extracted = uploadExtracted,
                    uploadQuality = effectiveQuality,
                    savedBytes = compressedResult?.savedBytes,
                    masterKey = bgKeys.first,
                    onProgress = onProgress,
                )
            } else {
                uploadStandard(
                    task = task,
                    uri = uploadUri,
                    displayName = uploadDisplayName,
                    mimeType = uploadMimeType,
                    actualSize = uploadSize,
                    contentHash = contentHash,
                    extracted = uploadExtracted,
                    uploadQuality = effectiveQuality,
                    canResumePreviousSession = !compressedUsed,
                    onProgress = onProgress,
                )
            }

            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.DONE,
                progress = 100,
                uploadedBytes = uploadSize,
                totalBytes = uploadSize,
                contentHash = contentHash,
                errorMessage = null,
            )
            mediaUploadMetaDao.upsert(
                MediaUploadMetaEntity(
                    serverMediaId = uploadedMediaId,
                    uploadQuality = effectiveQuality,
                    originalSizeBytes = actualSize,
                    uploadedSizeBytes = uploadSize,
                ),
            )
            recordBackedUp(task, contentHash, uploadedMediaId)
            cleanupCacheCopy(task)
            onProgress(100, "Complete")
            return UploadOutcome.Uploaded(uploadedMediaId)
        } catch (e: ApiException) {
            val isPermanent = e.status in 400..499 && e.status != 408 && e.status != 429 && e.status != 401
            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.FAILED,
                progress = task.progress,
                errorMessage = e.message,
            )
            return if (isPermanent) {
                UploadOutcome.PermanentError(e.message)
            } else {
                UploadOutcome.RetryableError(e.message)
            }
        } catch (e: IOException) {
            val msg = e.message ?: "Network error during upload"
            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.FAILED,
                progress = task.progress,
                errorMessage = msg,
            )
            return UploadOutcome.RetryableError(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Upload failed"
            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.FAILED,
                progress = task.progress,
                errorMessage = msg,
            )
            return UploadOutcome.PermanentError(msg)
        } finally {
            compressedResult?.file?.delete()
            bgKeys?.first?.fill(0)
            bgKeys?.second?.fill(0)
        }
    }

    private suspend fun uploadEncrypted(
        task: UploadTaskEntity,
        uri: Uri,
        displayName: String,
        mimeType: String,
        actualSize: Long,
        contentHash: String,
        extracted: ExtractedMediaInfo,
        uploadQuality: String,
        savedBytes: Long?,
        masterKey: ByteArray,
        onProgress: suspend (Int, String) -> Unit,
    ): String {
        queueDao.updateProgress(task.id, UploadTaskStatus.ENCRYPTING, 24, contentHash = contentHash)
        onProgress(24, "Encrypting")

        val fileKey = PiksCryptoEngine.randomBytes(32)
        var uploadId: String? = null
        try {
            val (wrappedFekB64, fekIvB64) = PiksCryptoEngine.wrapFileKey(masterKey, fileKey)
            val meta = EncryptedMediaMetadata(
                filename = displayName,
                mimeType = mimeType,
                originalSize = actualSize,
                durationSec = extracted.durationSec,
                exif = extracted.exif,
                tags = emptyList(),
                uploadQuality = uploadQuality,
                savedBytes = savedBytes,
            )
            val (encMetaB64, metaIvB64) = PiksCryptoEngine.encryptMetadata(fileKey, meta)
            val encryptedTotalSize = Piks1Format.getEncryptedTotalSize(actualSize, Piks1Format.DEFAULT_CHUNK_SIZE)

            val targetAlbumId = task.albumId?.takeIf { it.isNotBlank() }
            val sharedWrap = targetAlbumId?.let { aid ->
                vaultManager.getCachedAlbumShareKey(aid)?.let { ask ->
                    try {
                        PiksCryptoEngine.wrapFileKeyForAlbum(ask, fileKey)
                    } finally {
                        ask.fill(0)
                    }
                }
            }

            val initRes = api.initUpload(
                InitUploadPayload(
                    isEncrypted = true,
                    mediaType = task.mediaType,
                    totalBytes = encryptedTotalSize,
                    originalSizeBytes = actualSize,
                    contentHash = contentHash,
                    width = extracted.width,
                    height = extracted.height,
                    durationSec = extracted.durationSec,
                    takenAt = extracted.takenAtIso,
                    encryptedFileKeyB64 = wrappedFekB64,
                    fileKeyIvB64 = fekIvB64,
                    encryptedMetadataB64 = encMetaB64,
                    metadataIvB64 = metaIvB64,
                    cryptoVersion = Piks1Format.CRYPTO_VERSION,
                    albumId = targetAlbumId,
                    uploadQuality = uploadQuality,
                    sharedEncryptedFileKeyB64 = sharedWrap?.first,
                    sharedFileKeyIvB64 = sharedWrap?.second,
                ),
            )
            uploadId = initRes.uploadId

            // Upload encrypted thumbnail if extracted
            val thumbBytes = extracted.thumbnailBytes
            if (thumbBytes != null && thumbBytes.isNotEmpty()) {
                val encThumb = PiksCryptoEngine.encryptBufferPiks1(thumbBytes, fileKey, Piks1Format.DEFAULT_CHUNK_SIZE)
                if (encThumb.size <= 2 * 1024 * 1024) {
                    api.uploadEncryptedThumb(uploadId, encThumb)
                }
            }

            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.UPLOADING,
                progress = 20,
                uploadedBytes = 0L,
                totalBytes = encryptedTotalSize,
                serverUploadId = uploadId,
            )
            onProgress(20, "Uploading encrypted")

            val batchTarget = maxOf(initRes.chunkSize, 4 * 1024 * 1024).coerceAtMost(8 * 1024 * 1024)
            val batchBuffer = ByteArrayOutputStream(batchTarget + 1024 * 1024)
            var uploadedOffset = 0L

            suspend fun flushBatch() {
                if (batchBuffer.size() == 0) return
                val payload = batchBuffer.toByteArray()
                batchBuffer.reset()
                api.uploadChunk(uploadId, uploadedOffset, payload)
                uploadedOffset += payload.size.toLong()
                val pct = (20 + ((uploadedOffset.toDouble() / encryptedTotalSize.toDouble()) * 78.0).toInt())
                    .coerceIn(20, 98)
                queueDao.updateProgress(
                    id = task.id,
                    status = UploadTaskStatus.UPLOADING,
                    progress = pct,
                    uploadedBytes = uploadedOffset,
                    totalBytes = encryptedTotalSize,
                )
                onProgress(pct, "Uploading encrypted")
            }

            context.contentResolver.openInputStream(uri)?.use { stream ->
                PiksCryptoEngine.encryptStreamPiks1(
                    input = stream,
                    plaintextSize = actualSize,
                    fileKey = fileKey,
                    chunkSize = Piks1Format.DEFAULT_CHUNK_SIZE,
                ) { segment ->
                    batchBuffer.write(segment)
                    if (batchBuffer.size() >= batchTarget) {
                        flushBatch()
                    }
                }
            } ?: throw IOException("Unable to open source stream for encryption")
            flushBatch()

            val created = api.completeUpload(uploadId)
            return created.id
        } catch (e: Exception) {
            uploadId?.let { id ->
                try {
                    api.abortUpload(id)
                } catch (_: Exception) {
                }
            }
            throw e
        } finally {
            fileKey.fill(0)
        }
    }

    private suspend fun uploadStandard(
        task: UploadTaskEntity,
        uri: Uri,
        displayName: String,
        mimeType: String,
        actualSize: Long,
        contentHash: String,
        extracted: ExtractedMediaInfo,
        uploadQuality: String,
        canResumePreviousSession: Boolean,
        onProgress: suspend (Int, String) -> Unit,
    ): String {
        var uploadId = if (canResumePreviousSession) task.serverUploadId else null
        var offset = if (canResumePreviousSession) task.uploadedBytes.coerceIn(0L, actualSize) else 0L
        var chunkSize = 5 * 1024 * 1024

        if (uploadId.isNullOrBlank()) {
            val initRes = api.initUpload(
                InitUploadPayload(
                    isEncrypted = false,
                    mediaType = task.mediaType,
                    filename = displayName,
                    mimeType = mimeType,
                    totalBytes = actualSize,
                    originalSizeBytes = actualSize,
                    contentHash = contentHash,
                    width = extracted.width,
                    height = extracted.height,
                    durationSec = extracted.durationSec,
                    takenAt = extracted.takenAtIso,
                    albumId = task.albumId?.takeIf { it.isNotBlank() },
                    uploadQuality = uploadQuality,
                ),
            )
            uploadId = initRes.uploadId
            chunkSize = initRes.chunkSize.coerceIn(256 * 1024, 8 * 1024 * 1024)
            offset = initRes.uploadedBytes
            queueDao.updateProgress(
                id = task.id,
                status = UploadTaskStatus.UPLOADING,
                progress = 24,
                uploadedBytes = offset,
                totalBytes = actualSize,
                serverUploadId = uploadId,
                contentHash = contentHash,
            )
        }

        // Stream remaining chunks with automatic offset resync if server returned 409/404
        try {
            streamStandardChunks(task.id, uri, actualSize, uploadId, offset, chunkSize, onProgress)
        } catch (e: ApiException) {
            if (e.status == 404) {
                // Previous session expired; initialize fresh upload session and stream from 0
                val fresh = api.initUpload(
                    InitUploadPayload(
                        isEncrypted = false,
                        mediaType = task.mediaType,
                        filename = displayName,
                        mimeType = mimeType,
                        totalBytes = actualSize,
                        originalSizeBytes = actualSize,
                        contentHash = contentHash,
                        width = extracted.width,
                        height = extracted.height,
                        durationSec = extracted.durationSec,
                        takenAt = extracted.takenAtIso,
                        albumId = task.albumId?.takeIf { it.isNotBlank() },
                        uploadQuality = uploadQuality,
                    ),
                )
                uploadId = fresh.uploadId
                chunkSize = fresh.chunkSize.coerceIn(256 * 1024, 8 * 1024 * 1024)
                queueDao.updateProgress(
                    id = task.id,
                    status = UploadTaskStatus.UPLOADING,
                    progress = 15,
                    uploadedBytes = 0L,
                    totalBytes = actualSize,
                    serverUploadId = uploadId,
                )
                streamStandardChunks(task.id, uri, actualSize, uploadId, 0L, chunkSize, onProgress)
            } else if (e.status == 409 && e.expectedOffset != null) {
                streamStandardChunks(task.id, uri, actualSize, uploadId, e.expectedOffset, chunkSize, onProgress)
            } else {
                throw e
            }
        }

        val created = api.completeUpload(uploadId)
        return created.id
    }

    private suspend fun streamStandardChunks(
        taskId: Long,
        uri: Uri,
        actualSize: Long,
        uploadId: String,
        startOffset: Long,
        chunkSize: Int,
        onProgress: suspend (Int, String) -> Unit,
    ) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            var skipped = 0L
            while (skipped < startOffset) {
                val s = stream.skip(startOffset - skipped)
                if (s <= 0L) {
                    if (stream.read() == -1) throw IOException("Unexpected EOF seeking to offset $startOffset")
                    skipped += 1
                } else {
                    skipped += s
                }
            }

            val buffer = ByteArray(chunkSize)
            var currentOffset = startOffset
            while (currentOffset < actualSize) {
                val want = minOf(chunkSize.toLong(), actualSize - currentOffset).toInt()
                var filled = 0
                while (filled < want) {
                    val read = stream.read(buffer, filled, want - filled)
                    if (read == -1) break
                    filled += read
                }
                if (filled <= 0) break

                val resp = api.uploadChunk(uploadId, currentOffset, buffer, filled)
                currentOffset = resp.uploadedBytes
                val pct = (15 + ((currentOffset.toDouble() / actualSize.toDouble()) * 83.0).toInt())
                    .coerceIn(15, 98)
                queueDao.updateProgress(
                    id = taskId,
                    status = UploadTaskStatus.UPLOADING,
                    progress = pct,
                    uploadedBytes = currentOffset,
                    totalBytes = actualSize,
                )
                onProgress(pct, "Uploading")
            }
        } ?: throw IOException("Unable to open source stream for upload")
    }

    private fun resolveReadableSize(uri: Uri, fallbackSize: Long): Long {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: return fallbackSize)
            return if (f.exists()) f.length() else -1L
        }
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length > 0L) afd.length else fallbackSize
            } ?: fallbackSize
        } catch (_: Exception) {
            -1L
        }
    }

    private suspend fun recordBackedUp(task: UploadTaskEntity, contentHash: String, serverMediaId: String?) {
        val msId = task.mediaStoreId ?: return
        backedUpDao.upsert(
            BackedUpMediaEntity(
                mediaStoreId = msId,
                contentHash = contentHash,
                serverMediaId = serverMediaId,
                fileSize = task.fileSize,
                dateModifiedSec = task.dateModifiedSec,
            ),
        )
    }

    private fun cleanupCacheCopy(task: UploadTaskEntity) {
        if (!task.isLocalCacheCopy) return
        val uri = Uri.parse(task.uriString)
        if (uri.scheme == "file" && uri.path != null) {
            File(uri.path!!).delete()
        }
    }
}
