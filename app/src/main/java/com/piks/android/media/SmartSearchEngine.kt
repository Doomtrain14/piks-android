package com.piks.android.media

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
import com.piks.android.data.DiagnosticLogger
import com.piks.android.data.api.DecryptedSearchPayload
import com.piks.android.data.api.EncryptedSearchIndexEntry
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.db.LocalSearchIndexEntity
import com.piks.android.data.db.PiksDatabase
import com.piks.android.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

sealed class SmartSearchModelState {
    data object NotDownloaded : SmartSearchModelState()
    data class Downloading(val progress: Float, val stage: String) : SmartSearchModelState()
    data object Ready : SmartSearchModelState()
    data class Failed(val message: String) : SmartSearchModelState()
}

data class SmartSearchHit(
    val mediaId: String,
    val score: Float,
    val matchedOcr: Boolean,
)

data class SmartSearchUiState(
    val modelState: SmartSearchModelState = SmartSearchModelState.NotDownloaded,
    val indexedCount: Int = 0,
    val vectorIndexedCount: Int = 0,
    val indexSizeBytes: Long = 0L,
    val indexingActive: Boolean = false,
    val indexingCompleted: Int = 0,
    val indexingTotal: Int = 0,
    val diskUsageBytes: Long = 0L,
    val lastError: String? = null,
    val lastQuerySummary: String? = null,
)

/**
 * On-device uncensored Smart Search engine powered by MobileCLIP-S0 ONNX Runtime
 * (`vision_model.onnx` FP32 + `text_model_uint8.onnx`) + offline ML Kit Text Recognition & Barcode/QR
 * + zero-knowledge AES-256-GCM cross-device encrypted embedding sync.
 */
class SmartSearchEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
    private val mediaCache: PiksMediaCache,
    private val db: PiksDatabase,
    private val settings: SettingsStore,
    private val diagnostics: DiagnosticLogger? = null,
    private val scope: CoroutineScope,
) {
    private val modelDir = File(context.filesDir, "smart_search/mobileclip-s0")
    private val visionFile = File(modelDir, "vision_model.onnx")
    private val textFile = File(modelDir, "text_model_uint8.onnx")
    private val tokenizerFile = File(modelDir, "tokenizer.json")

    @Volatile var onModelReady: (() -> Unit)? = null

    private val _uiState = MutableStateFlow(SmartSearchUiState())
    val uiState: StateFlow<SmartSearchUiState> = _uiState.asStateFlow()

    @Volatile private var ortEnv: OrtEnvironment? = null
    @Volatile private var visionSession: OrtSession? = null
    @Volatile private var textSession: OrtSession? = null
    @Volatile private var tokenizer: ClipBpeTokenizer? = null
    @Volatile private var cachedEntries: List<LocalSearchIndexEntity>? = null
    @Volatile private var humanFaceProtoVecs: Pair<List<FloatArray>, List<FloatArray>>? = null

    private val lock = Any()
    private val visionInferenceMutex = Mutex()
    private val textInferenceMutex = Mutex()
    private var downloadJob: Job? = null
    private var indexingJob: Job? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    init {
        scope.launch(Dispatchers.IO) {
            // Remove legacy *_int8.onnx and vision_model_fp16.onnx (FP16 Conv kernels can fail on baseline Android ARM64 CPUs)
            runCatching { File(modelDir, "vision_model_int8.onnx").delete() }
            runCatching { File(modelDir, "text_model_int8.onnx").delete() }
            val legacyFp16 = File(modelDir, "vision_model_fp16.onnx")
            if (legacyFp16.exists()) {
                runCatching { legacyFp16.delete() }
                // Clear local index entries built under legacy fp16 so upright FP32 vectors replace them cleanly
                runCatching { db.searchIndexDao().clearAll() }
                runCatching { settings.setSmartSearchLastSyncIso("") }
            }
            val count = runCatching { db.searchIndexDao().count() }.getOrDefault(0)
            val vecCount = runCatching { db.searchIndexDao().countWithEmbeddings(MODEL_ID) }.getOrDefault(0)
            val idxBytes = runCatching { db.searchIndexDao().estimatedSizeBytes() }.getOrDefault(0L)
            val ready = areModelsPresent()
            _uiState.value = _uiState.value.copy(
                modelState = if (ready) SmartSearchModelState.Ready else SmartSearchModelState.NotDownloaded,
                indexedCount = count,
                vectorIndexedCount = vecCount,
                indexSizeBytes = idxBytes,
                diskUsageBytes = computeDiskUsageBytes(),
            )
            // If user already had Smart Search ON and we just migrated off fp16 -> fp32, auto-download vision_model.onnx!
            if (!ready && runCatching { settings.getSmartSearchEnabled() }.getOrDefault(false)) {
                startModelDownloadIfNeeded()
            }
        }
    }

    suspend fun refreshIndexStats() = withContext(Dispatchers.IO) {
        val count = runCatching { db.searchIndexDao().count() }.getOrDefault(0)
        val vec = runCatching { db.searchIndexDao().countWithEmbeddings(MODEL_ID) }.getOrDefault(0)
        val idxBytes = runCatching { db.searchIndexDao().estimatedSizeBytes() }.getOrDefault(0L)
        _uiState.value = _uiState.value.copy(
            indexedCount = count,
            vectorIndexedCount = vec,
            indexSizeBytes = idxBytes,
            diskUsageBytes = computeDiskUsageBytes(),
        )
    }

    suspend fun enforceIndexStorageLimit() = withContext(Dispatchers.IO) {
        val capMb = settings.getMaxSearchIndexSizeMb()
        val maxBytes = capMb.toLong() * 1024L * 1024L
        if (maxBytes > 0L) {
            var removedAny = false
            while (db.searchIndexDao().estimatedSizeBytes() > maxBytes) {
                val removed = db.searchIndexDao().deleteOldest(50)
                if (removed <= 0) break
                removedAny = true
            }
            if (removedAny) cachedEntries = null
        }
        refreshIndexStats()
    }

    fun areModelsPresent(): Boolean =
        visionFile.exists() && visionFile.length() > 1_000_000L &&
            textFile.exists() && textFile.length() > 1_000_000L &&
            tokenizerFile.exists() && tokenizerFile.length() > 100_000L

    fun computeDiskUsageBytes(): Long {
        if (!modelDir.exists()) return 0L
        return modelDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun startModelDownloadIfNeeded(forceOnCellular: Boolean = false) {
        if (areModelsPresent()) {
            _uiState.value = _uiState.value.copy(
                modelState = SmartSearchModelState.Ready,
                diskUsageBytes = computeDiskUsageBytes(),
            )
            return
        }
        synchronized(lock) {
            if (downloadJob?.isActive == true) return
            downloadJob = scope.launch(Dispatchers.IO) {
                downloadModelsInternal(forceOnCellular)
            }
        }
    }

    private suspend fun downloadModelsInternal(forceOnCellular: Boolean) {
        val wifiOnly = settings.getSmartSearchWifiOnly()
        if (wifiOnly && !forceOnCellular && !isOnWifi()) {
            _uiState.value = _uiState.value.copy(
                modelState = SmartSearchModelState.Failed("Waiting for Wi-Fi (or disable Wi-Fi only)"),
            )
            return
        }

        val specs = listOf(
            Triple(VISION_URL, visionFile, 45_540_000L),
            Triple(TEXT_URL, textFile, 42_800_000L),
            Triple(TOKENIZER_URL, tokenizerFile, 2_330_000L),
        )
        val totalApprox = specs.sumOf { it.third }
        var completedBytes = 0L

        try {
            modelDir.mkdirs()
            for ((idx, spec) in specs.withIndex()) {
                val (url, target, approxSize) = spec
                if (target.exists() && target.length() > 100_000L) {
                    completedBytes += approxSize
                    val p = (completedBytes.toFloat() / totalApprox.toFloat()).coerceIn(0f, 0.98f)
                    _uiState.value = _uiState.value.copy(
                        modelState = SmartSearchModelState.Downloading(p, "Downloading model (${idx + 1}/${specs.size})…"),
                    )
                    continue
                }

                val tmp = File(modelDir, "${target.name}.part")
                val req = Request.Builder().url(url).get().build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty download response")
                    val contentLen = body.contentLength().takeIf { it > 0L } ?: approxSize
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var fileRead = 0L
                            var lastEmit = 0L
                            while (true) {
                                val r = input.read(buf)
                                if (r < 0) break
                                output.write(buf, 0, r)
                                fileRead += r
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 160L) {
                                    lastEmit = now
                                    val p = ((completedBytes + min(fileRead, contentLen)).toFloat() / totalApprox.toFloat())
                                        .coerceIn(0f, 0.99f)
                                    _uiState.value = _uiState.value.copy(
                                        modelState = SmartSearchModelState.Downloading(
                                            p,
                                            "Downloading model (${idx + 1}/${specs.size})…",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                completedBytes += approxSize
            }

            _uiState.value = _uiState.value.copy(
                modelState = SmartSearchModelState.Ready,
                diskUsageBytes = computeDiskUsageBytes(),
                lastError = null,
            )
            diagnostics?.log("SmartSearch", "ONNX MobileCLIP-S0 models ready")
            onModelReady?.invoke()
        } catch (t: Throwable) {
            diagnostics?.log("SmartSearch", "Model download failed: ${t.message ?: t::class.simpleName}")
            _uiState.value = _uiState.value.copy(
                modelState = SmartSearchModelState.Failed(t.message ?: "Model download failed"),
                diskUsageBytes = computeDiskUsageBytes(),
                lastError = t.message,
            )
        }
    }

    private fun ensureSessionsLoaded(): Triple<OrtEnvironment, OrtSession, OrtSession> {
        val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
        val vs = visionSession
        val ts = textSession
        if (vs != null && ts != null && tokenizer != null) {
            return Triple(env, vs, ts)
        }
        synchronized(lock) {
            val existingVs = visionSession
            val existingTs = textSession
            if (existingVs != null && existingTs != null && tokenizer != null) {
                return Triple(env, existingVs, existingTs)
            }
            if (!areModelsPresent()) {
                throw IllegalStateException("Smart Search model is not downloaded")
            }
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(max(1, min(4, Runtime.getRuntime().availableProcessors() / 2)))
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            val newVs = env.createSession(visionFile.absolutePath, opts)
            val newTs = env.createSession(textFile.absolutePath, opts)
            val newTok = ClipBpeTokenizer(tokenizerFile)
            visionSession = newVs
            textSession = newTs
            tokenizer = newTok
            _uiState.value = _uiState.value.copy(lastError = null)
            return Triple(env, newVs, newTs)
        }
    }

    fun indexLibrary(items: List<MediaItem>) {
        if (items.isEmpty()) return
        synchronized(lock) {
            if (indexingJob?.isActive == true) return
            indexingJob = scope.launch(Dispatchers.IO) {
                try {
                    if (!settings.getSmartSearchEnabled()) return@launch
                    syncEncryptedIndexFromServer()

                    val useClip = areModelsPresent()
                    val alreadyIndexed = db.searchIndexDao().getIndexedMediaIdsForModel(MODEL_ID).toHashSet()
                    // Index BOTH photos and videos (videos use their poster thumbnail — zero full-video download!)
                    val pending = items.filter { (!it.isVideo || it.hasThumb) && it.id !in alreadyIndexed }
                    if (pending.isEmpty()) {
                        enforceIndexStorageLimit()
                        pushUnsyncedEntriesToServer()
                        return@launch
                    }

                    _uiState.value = _uiState.value.copy(
                        indexingActive = true,
                        indexingTotal = pending.size,
                        indexingCompleted = 0,
                    )

                    val sessions = if (useClip) {
                        try {
                            ensureSessionsLoaded()
                        } catch (t: Throwable) {
                            diagnostics?.log("SmartSearch", "ONNX load failed: ${t.message}")
                            _uiState.value = _uiState.value.copy(lastError = "Model load failed: ${t.message}")
                            null
                        }
                    } else {
                        null
                    }
                    var done = 0
                    var loggedEncodeErr = false
                    for (item in pending) {
                        if (!isActive || !settings.getSmartSearchEnabled()) break
                        if (item.isEncrypted && !vaultManager.isUnlocked()) break

                        val bmp = loadThumbnailBitmap(item)
                        if (bmp != null) {
                            try {
                                val vec = sessions?.let { (env, vs, _) ->
                                    visionInferenceMutex.withLock {
                                        try {
                                            encodeImage(bmp, env, vs)
                                        } catch (t: Throwable) {
                                            if (!loggedEncodeErr) {
                                                loggedEncodeErr = true
                                                diagnostics?.log("SmartSearch", "Image encode failed: ${t.message}")
                                                _uiState.value = _uiState.value.copy(lastError = "Encode failed: ${t.message}")
                                            }
                                            null
                                        }
                                    }
                                }
                                val ocr = runCatching { extractOcrAndBarcodeText(bmp) }.getOrDefault("")
                                val entry = LocalSearchIndexEntity(
                                    mediaId = item.id,
                                    modelId = if (vec != null && vec.size == 512) MODEL_ID else OCR_ONLY_MODEL_ID,
                                    embeddingInt8 = vec,
                                    ocrText = ocr,
                                    updatedAt = Instant.now().toString(),
                                    syncedToServer = false,
                                )
                                db.searchIndexDao().upsert(entry)
                                cachedEntries = null
                            } finally {
                                bmp.recycle()
                            }
                        }

                        done++
                        val totalCount = db.searchIndexDao().count()
                        val vecCount = db.searchIndexDao().countWithEmbeddings(MODEL_ID)
                        val idxBytes = db.searchIndexDao().estimatedSizeBytes()
                        _uiState.value = _uiState.value.copy(
                            indexingCompleted = done,
                            indexedCount = totalCount,
                            vectorIndexedCount = vecCount,
                            indexSizeBytes = idxBytes,
                        )
                        if (done % 25 == 0) {
                            enforceIndexStorageLimit()
                            pushUnsyncedEntriesToServer()
                        }
                    }
                    enforceIndexStorageLimit()
                    pushUnsyncedEntriesToServer()
                } finally {
                    _uiState.value = _uiState.value.copy(indexingActive = false)
                }
            }
        }
    }

    fun stopIndexing() {
        synchronized(lock) {
            indexingJob?.cancel()
            indexingJob = null
        }
        _uiState.value = _uiState.value.copy(indexingActive = false)
    }

    suspend fun syncEncryptedIndexFromServer() = withContext(Dispatchers.IO) {
        if (!settings.getSmartSearchEnabled()) return@withContext
        val mk = vaultManager.getMasterKeyCopy() ?: return@withContext
        val searchKey = PiksCryptoEngine.deriveSearchSubkey(mk)
        mk.fill(0)
        try {
            var cursor = settings.getSmartSearchLastSyncIso()
            var pages = 0
            while (pages < 10) {
                pages++
                val resp = runCatching {
                    api.getSearchIndex(since = cursor.ifBlank { null }, limit = 500)
                }.getOrNull() ?: break
                if (resp.entries.isEmpty()) {
                    if (resp.serverTime.isNotBlank()) settings.setSmartSearchLastSyncIso(resp.serverTime)
                    break
                }
                for (enc in resp.entries) {
                    val dec = runCatching {
                        PiksCryptoEngine.decryptSearchPayload(searchKey, enc.encryptedBlobB64, enc.ivB64)
                    }.getOrNull() ?: continue
                    val vec = dec.vecB64?.let { runCatching { PiksCryptoEngine.fromBase64(it) }.getOrNull() }
                    db.searchIndexDao().upsert(
                        LocalSearchIndexEntity(
                            mediaId = enc.mediaId,
                            modelId = dec.model,
                            embeddingInt8 = vec,
                            ocrText = dec.ocr.orEmpty(),
                            updatedAt = enc.updatedAt,
                            syncedToServer = true,
                        ),
                    )
                    if (enc.updatedAt.isNotBlank()) cursor = enc.updatedAt
                }
                cachedEntries = null
                enforceIndexStorageLimit()
                settings.setSmartSearchLastSyncIso(if (resp.hasMore) cursor else resp.serverTime)
                if (!resp.hasMore) break
            }
        } finally {
            searchKey.fill(0)
        }
    }

    suspend fun pushUnsyncedEntriesToServer() = withContext(Dispatchers.IO) {
        if (!settings.getSmartSearchEnabled()) return@withContext
        val mk = vaultManager.getMasterKeyCopy() ?: return@withContext
        val searchKey = PiksCryptoEngine.deriveSearchSubkey(mk)
        mk.fill(0)
        try {
            while (true) {
                val batch = db.searchIndexDao().getUnsynced(limit = 50)
                if (batch.isEmpty()) break
                val encrypted = ArrayList<EncryptedSearchIndexEntry>(batch.size)
                for (row in batch) {
                    val payload = DecryptedSearchPayload(
                        v = 1,
                        model = row.modelId,
                        vecB64 = row.embeddingInt8?.let { PiksCryptoEngine.toBase64(it) },
                        ocr = row.ocrText.ifBlank { null },
                    )
                    val pair = runCatching {
                        PiksCryptoEngine.encryptSearchPayload(searchKey, payload)
                    }.getOrNull() ?: continue
                    encrypted.add(
                        EncryptedSearchIndexEntry(
                            mediaId = row.mediaId,
                            modelId = row.modelId,
                            encryptedBlobB64 = pair.first,
                            ivB64 = pair.second,
                            updatedAt = row.updatedAt,
                        ),
                    )
                }
                if (encrypted.isEmpty()) break
                try {
                    api.putSearchIndexBatch(encrypted)
                    db.searchIndexDao().markSynced(batch.map { it.mediaId })
                } catch (_: Throwable) {
                    break
                }
            }
        } finally {
            searchKey.fill(0)
        }
    }

    suspend fun search(query: String, limit: Int = 80): List<SmartSearchHit> = withContext(Dispatchers.Default) {
        val trimmed = query.trim()
        if (!settings.getSmartSearchEnabled() || trimmed.isEmpty()) return@withContext emptyList()

        val entries = cachedEntries ?: withContext(Dispatchers.IO) {
            db.searchIndexDao().getAll().also { cachedEntries = it }
        }
        if (entries.isEmpty()) return@withContext emptyList()

        val queryUnit: FloatArray? = if (areModelsPresent()) {
            textInferenceMutex.withLock {
                try {
                    val (env, _, ts) = ensureSessionsLoaded()
                    val tok = tokenizer ?: return@withLock null
                    encodeEnsembledText(trimmed, env, ts, tok)
                } catch (t: Throwable) {
                    diagnostics?.log("SmartSearch", "Text search encode failed: ${t.message}")
                    _uiState.value = _uiState.value.copy(lastError = "Search encode failed: ${t.message}")
                    null
                }
            }
        } else {
            null
        }

        val lowerQuery = trimmed.lowercase()
        val queryWords = lowerQuery.split(' ').filter { it.length >= 2 }

        val allVisual = ArrayList<Pair<String, Float>>()
        val ocrScores = HashMap<String, Float>()
        for (entry in entries) {
            val emb = entry.embeddingInt8
            if (queryUnit != null && emb != null && emb.size == 512) {
                val sim = PiksCryptoEngine.cosineSimilarityInt8(queryUnit, emb)
                allVisual.add(entry.mediaId to sim)
            }

            if (entry.ocrText.isNotBlank()) {
                val lowerOcr = entry.ocrText.lowercase()
                if (lowerOcr.contains(lowerQuery)) {
                    ocrScores[entry.mediaId] = 0.80f
                } else if (queryWords.isNotEmpty() && queryWords.all { lowerOcr.contains(it) }) {
                    ocrScores[entry.mediaId] = 0.60f
                }
            }
        }

        // Primary visual cutoff + adaptive z-score fallback for subjective/adjective queries
        // (e.g. "sexy", "cozy", "aesthetic") whose raw CLIP cosine peaks below 0.175.
        val topVisual = allVisual.maxOfOrNull { it.second } ?: 0f
        val merged = HashMap<String, Pair<Float, Boolean>>()
        if (topVisual >= 0.175f) {
            val adaptiveFloor = max(0.175f, topVisual - 0.10f)
            for ((mid, sim) in allVisual) {
                if (sim >= adaptiveFloor) merged[mid] = sim to false
            }
        } else if (topVisual >= 0.10f && allVisual.size >= 5) {
            val countF = allVisual.size.toFloat()
            val mean = allVisual.fold(0f) { acc, p -> acc + p.second } / countF
            val variance = allVisual.fold(0f) { acc, p ->
                val d = p.second - mean
                acc + d * d
            } / countF
            val std = max(sqrt(variance.toDouble()).toFloat(), 0.012f)
            val zFloor = max(0.10f, min(topVisual - 0.004f, max(mean + 1.8f * std, topVisual - 0.045f)))
            allVisual
                .filter { it.second >= zFloor }
                .sortedByDescending { it.second }
                .take(25)
                .forEach { (mid, sim) -> merged[mid] = sim to false }
        }
        for ((mid, boost) in ocrScores) {
            val cur = merged[mid]?.first ?: 0f
            merged[mid] = (max(cur, 0.25f) + boost) to true
        }
        val hits = merged.entries
            .map { SmartSearchHit(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.score }
        val summary = "'$trimmed' → ${hits.size} hits (top ${"%.2f".format(topVisual)}, ${allVisual.size} vectors)"
        diagnostics?.log("SmartSearch", "Query $summary")
        _uiState.value = _uiState.value.copy(lastQuerySummary = summary)
        hits.take(limit)
    }

    suspend fun clearLocalIndexOnly() = withContext(Dispatchers.IO) {
        stopIndexing()
        cachedEntries = null
        db.searchIndexDao().clearAll()
        settings.setSmartSearchLastSyncIso("")
        refreshIndexStats()
    }

    suspend fun deleteModelAndIndex(alsoClearServer: Boolean = true) = withContext(Dispatchers.IO) {
        stopIndexing()
        visionInferenceMutex.withLock {
            textInferenceMutex.withLock {
                synchronized(lock) {
                    downloadJob?.cancel()
                    downloadJob = null
                    runCatching { visionSession?.close() }
                    runCatching { textSession?.close() }
                    visionSession = null
                    textSession = null
                    tokenizer = null
                    cachedEntries = null
                    humanFaceProtoVecs = null
                }
            }
        }
        runCatching { modelDir.deleteRecursively() }
        db.searchIndexDao().clearAll()
        settings.setSmartSearchLastSyncIso("")
        if (alsoClearServer) {
            runCatching { api.deleteSearchIndex() }
        }
        _uiState.value = SmartSearchUiState(
            modelState = SmartSearchModelState.NotDownloaded,
            indexedCount = 0,
            indexingActive = false,
            indexingCompleted = 0,
            indexingTotal = 0,
            diskUsageBytes = 0L,
        )
    }

    // --- Public Helpers for People (Face Clustering) & ML Duplicate Detection ---

    suspend fun loadDecryptedThumbnail(item: MediaItem): Bitmap? = loadThumbnailBitmap(item)

    /**
     * Zero-shot on-device MobileCLIP-S0 verifier that distinguishes real human photographs
     * from plastic action figures, collectible figurines, dolls, statues, mannequins, and cartoons.
     * Returns true when MobileCLIP is not downloaded (letting geometric/landmark checks decide).
     */
    suspend fun isRealHumanFace(faceVec: FloatArray, contextCrop: Bitmap): Boolean = withContext(Dispatchers.Default) {
        if (!areModelsPresent() || faceVec.size != 512) return@withContext true
        val protos = getOrComputeHumanFacePrototypes() ?: return@withContext true
        val ctxVec = encodeFaceCropEmbedding(contextCrop) ?: faceVec

        val (posProtos, negProtos) = protos
        fun maxDot(v: FloatArray, list: List<FloatArray>): Float {
            var best = -1f
            for (p in list) {
                var d = 0f
                for (i in 0 until 512) d += v[i] * p[i]
                if (d > best) best = d
            }
            return best
        }

        val posFace = maxDot(faceVec, posProtos)
        val negFace = maxDot(faceVec, negProtos)
        val posCtx = maxDot(ctxVec, posProtos)
        val negCtx = maxDot(ctxVec, negProtos)

        val humanScore = 0.45f * posFace + 0.55f * posCtx
        val nonHumanScore = 0.45f * negFace + 0.55f * negCtx

        // Reject if toy/action-figure/statue/cartoon scores higher than real human
        if (nonHumanScore > humanScore) return@withContext false
        if (negCtx > posCtx + 0.012f) return@withContext false
        true
    }

    private suspend fun getOrComputeHumanFacePrototypes(): Pair<List<FloatArray>, List<FloatArray>>? {
        humanFaceProtoVecs?.let { return it }
        return textInferenceMutex.withLock {
            humanFaceProtoVecs?.let { return@withLock it }
            runCatching {
                val (env, _, ts) = ensureSessionsLoaded()
                val tok = tokenizer ?: return@runCatching null
                val posPrompts = listOf(
                    "a real photograph of a human person",
                    "a candid photo of a real person's face",
                    "a real human portrait photograph",
                )
                val negPrompts = listOf(
                    "a plastic action figure toy",
                    "a collectible anime figurine or doll",
                    "a statue sculpture or mannequin",
                    "a cartoon drawing anime illustration or poster",
                    "a stuffed toy plush doll or pet animal",
                )
                val pos = posPrompts.map { encodeText(it, env, ts, tok) }.filter { it.size == 512 }
                val neg = negPrompts.map { encodeText(it, env, ts, tok) }.filter { it.size == 512 }
                if (pos.isEmpty() || neg.isEmpty()) return@runCatching null
                (pos to neg).also { humanFaceProtoVecs = it }
            }.getOrNull()
        }
    }

    /** Encodes a face crop bitmap via the local MobileCLIP-S0 vision model if downloaded; returns L2-normalized vector. */
    suspend fun encodeFaceCropEmbedding(bitmap: Bitmap): FloatArray? = withContext(Dispatchers.Default) {
        if (!areModelsPresent()) return@withContext null
        visionInferenceMutex.withLock {
            runCatching {
                val (env, session, _) = ensureSessionsLoaded()
                val sq = makeCenterCropBitmap(bitmap, 256)
                try {
                    val pixels = IntArray(256 * 256)
                    sq.getPixels(pixels, 0, 256, 0, 0, 256, 256)
                    val planeSize = 256 * 256
                    val nchw = FloatArray(3 * planeSize)
                    val inv255 = 1f / 255f
                    for (i in 0 until planeSize) {
                        val px = pixels[i]
                        nchw[i] = ((px shr 16) and 0xFF) * inv255
                        nchw[planeSize + i] = ((px shr 8) and 0xFF) * inv255
                        nchw[2 * planeSize + i] = (px and 0xFF) * inv255
                    }
                    val inputName = session.inputNames.firstOrNull { it == "pixel_values" } ?: session.inputNames.first()
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), longArrayOf(1, 3, 256, 256)).use { tensor ->
                        session.run(mapOf(inputName to tensor)).use { result ->
                            val outVal = (result.get("image_embeds").orElse(null) ?: result[0]).value
                            val raw = flattenEmbedding(outVal)
                            if (raw.size != 512) return@runCatching null
                            var sumSq = 0.0
                            for (v in raw) sumSq += v.toDouble() * v.toDouble()
                            val norm = max(sqrt(sumSq), 1e-8).toFloat()
                            FloatArray(512) { i -> raw[i] / norm }
                        }
                    }
                } finally {
                    if (sq !== bitmap) sq.recycle()
                }
            }.getOrNull()
        }
    }

    /** Finds visually near-duplicate photo pairs using MobileCLIP-S0 embeddings in local search_index. */
    suspend fun findMlDuplicatePairs(minCosine: Float = 0.945f): List<Triple<String, String, Float>> =
        withContext(Dispatchers.Default) {
            val entries = (cachedEntries ?: db.searchIndexDao().getAll().also { cachedEntries = it })
                .filter { it.modelId == MODEL_ID && it.embeddingInt8 != null && it.embeddingInt8.size == 512 }
            if (entries.size < 2) return@withContext emptyList()
            val floatVecs = entries.map { e ->
                val b = e.embeddingInt8!!
                val f = FloatArray(512)
                var sumSq = 0f
                for (i in 0 until 512) {
                    val v = b[i].toFloat()
                    f[i] = v
                    sumSq += v * v
                }
                val inv = if (sumSq > 1e-6f) 1f / sqrt(sumSq.toDouble()).toFloat() else 0f
                for (i in 0 until 512) f[i] *= inv
                e.mediaId to f
            }
            val pairs = ArrayList<Triple<String, String, Float>>()
            for (i in floatVecs.indices) {
                val (idA, vecA) = floatVecs[i]
                for (j in i + 1 until floatVecs.size) {
                    val (idB, vecB) = floatVecs[j]
                    var dot = 0f
                    for (k in 0 until 512) dot += vecA[k] * vecB[k]
                    if (dot >= minCosine) {
                        pairs += Triple(idA, idB, dot.coerceAtMost(1f))
                        if (pairs.size >= 200) return@withContext pairs
                    }
                }
            }
            pairs
        }

    // --- Inference & Thumbnail Helpers ---

    private suspend fun loadThumbnailBitmap(item: MediaItem): Bitmap? {
        if (item.isVideo && !item.hasThumb) return null
        val useThumb = item.hasThumb || item.isVideo
        val diskKey = if (useThumb) PiksMediaCache.thumbKey(item.id) else PiksMediaCache.photoKey(item.id)
        val url = if (useThumb) api.mediaThumbUrl(item.id) else api.mediaBlobUrl(item.id)

        val imageBytes: ByteArray = if (!item.isEncrypted) {
            mediaCache.get(diskKey, vault = false)
                ?: runCatching { api.fetchBytes(url) }.getOrNull()?.also {
                    mediaCache.putAsync(diskKey, it, vault = false)
                }
                ?: return null
        } else {
            vaultManager.getCachedDecryptedThumb(item.id)
                ?: mediaCache.get(diskKey, vault = true)
                ?: run {
                    val cipher = mediaCache.getThumbCipher(item.id)
                        ?: runCatching { api.fetchBytes(url) }.getOrNull()
                        ?: return null
                    val fk = vaultManager.unwrapItemFileKey(item) ?: return null
                    try {
                        PiksCryptoEngine.decryptBufferPiks1(cipher, fk).also {
                            mediaCache.putAsync(diskKey, it, vault = true)
                        }
                    } catch (_: Throwable) {
                        return null
                    } finally {
                        fk.fill(0)
                    }
                }
        }

        // Apply EXIF orientation so portrait Android camera photos are upright before MobileCLIP + OCR/QR!
        return MediaPrefetcher.decodeFullResOrientedBitmap(imageBytes, maxDimension = 1024)
            ?: BitmapFactory.decodeByteArray(
                imageBytes,
                0,
                imageBytes.size,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
            )
    }

    /**
     * Multi-crop CLIP encoder: for non-square photos & tall screenshots, encodes BOTH a full
     * aspect-fit letterboxed frame (so off-center QR codes & subjects are never chopped off)
     * AND the center crop, then averages & normalizes the 512-dim embedding.
     */
    private fun encodeImage(bitmap: Bitmap, env: OrtEnvironment, session: OrtSession): ByteArray {
        val ratio = max(bitmap.width, bitmap.height).toFloat() / max(1, min(bitmap.width, bitmap.height)).toFloat()
        val crops = if (ratio > 1.15f) {
            listOf(makeAspectFitBitmap(bitmap, 256), makeCenterCropBitmap(bitmap, 256))
        } else {
            listOf(makeCenterCropBitmap(bitmap, 256))
        }
        val accum = FloatArray(512)
        var used = 0
        val inputName = session.inputNames.firstOrNull { it == "pixel_values" } ?: session.inputNames.first()
        for (sq in crops) {
            try {
                val pixels = IntArray(256 * 256)
                sq.getPixels(pixels, 0, 256, 0, 0, 256, 256)
                val planeSize = 256 * 256
                val nchw = FloatArray(3 * planeSize)
                val inv255 = 1f / 255f
                for (i in 0 until planeSize) {
                    val px = pixels[i]
                    nchw[i] = ((px shr 16) and 0xFF) * inv255
                    nchw[planeSize + i] = ((px shr 8) and 0xFF) * inv255
                    nchw[2 * planeSize + i] = (px and 0xFF) * inv255
                }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), longArrayOf(1, 3, 256, 256)).use { tensor ->
                    session.run(mapOf(inputName to tensor)).use { result ->
                        val outVal = (result.get("image_embeds").orElse(null) ?: result[0]).value
                        val raw = flattenEmbedding(outVal)
                        if (raw.size == 512) {
                            var sumSq = 0.0
                            for (v in raw) sumSq += v.toDouble() * v.toDouble()
                            val norm = max(sqrt(sumSq), 1e-8).toFloat()
                            for (i in 0 until 512) accum[i] += raw[i] / norm
                            used++
                        }
                    }
                }
            } finally {
                if (sq !== bitmap) sq.recycle()
            }
        }
        if (used == 0) throw IllegalStateException("Missing image embedding output")
        return PiksCryptoEngine.quantizeEmbeddingToInt8(accum)
    }

    private fun makeCenterCropBitmap(bitmap: Bitmap, size: Int): Bitmap {
        val side = min(bitmap.width, bitmap.height)
        val x = (bitmap.width - side) / 2
        val y = (bitmap.height - side) / 2
        val cropped = if (bitmap.width == bitmap.height) bitmap else Bitmap.createBitmap(bitmap, x, y, side, side)
        val scaled = if (cropped.width == size && cropped.height == size) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, size, size, true)
        }
        if (cropped !== bitmap && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun makeAspectFitBitmap(bitmap: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val scale = min(size.toFloat() / max(1, bitmap.width), size.toFloat() / max(1, bitmap.height))
        val dstW = bitmap.width * scale
        val dstH = bitmap.height * scale
        val left = (size - dstW) / 2f
        val top = (size - dstH) / 2f
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + dstW, top + dstH), paint)
        return out
    }

    private fun encodeEnsembledText(
        query: String,
        env: OrtEnvironment,
        session: OrtSession,
        tok: ClipBpeTokenizer,
    ): FloatArray {
        val words = query.split(' ').filter { it.isNotBlank() }
        val prompts = buildList {
            add(query)
            add("a photo of $query")
            if (words.size == 1) {
                add("a $query photo")
            } else if (words.size == 2) {
                add("a photo of a $query")
            }
        }
        val accum = FloatArray(512)
        var used = 0
        for (p in prompts) {
            val vec = encodeText(p, env, session, tok)
            if (vec.size == 512) {
                for (i in 0 until 512) accum[i] += vec[i]
                used++
            }
        }
        if (used == 0) throw IllegalStateException("Empty text embedding")
        var sumSq = 0.0
        for (v in accum) sumSq += v.toDouble() * v.toDouble()
        val norm = max(sqrt(sumSq), 1e-8).toFloat()
        return FloatArray(512) { i -> accum[i] / norm }
    }

    private fun encodeText(
        query: String,
        env: OrtEnvironment,
        session: OrtSession,
        tok: ClipBpeTokenizer,
    ): FloatArray {
        val (ids, mask) = tok.tokenize(query)
        val shape = longArrayOf(1, ClipBpeTokenizer.CONTEXT_LENGTH.toLong())
        val inputs = HashMap<String, OnnxTensor>(2)
        val idName = session.inputNames.firstOrNull { it == "input_ids" } ?: session.inputNames.first()
        val idTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape)
        inputs[idName] = idTensor
        var maskTensor: OnnxTensor? = null
        if ("attention_mask" in session.inputNames) {
            maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape)
            inputs["attention_mask"] = maskTensor
        }
        try {
            session.run(inputs).use { result ->
                val outVal = (result.get("text_embeds").orElse(null) ?: result[0]).value
                val floats = flattenEmbedding(outVal)
                var sumSq = 0.0
                for (v in floats) sumSq += v.toDouble() * v.toDouble()
                val norm = max(sqrt(sumSq), 1e-8).toFloat()
                return FloatArray(floats.size) { i -> floats[i] / norm }
            }
        } finally {
            idTensor.close()
            maskTensor?.close()
        }
    }

    private fun flattenEmbedding(raw: Any?): FloatArray = when (raw) {
        is FloatArray -> raw
        is Array<*> -> (raw.firstOrNull() as? FloatArray)
            ?: throw IllegalStateException("Unexpected ONNX embedding output shape")
        else -> throw IllegalStateException("Unexpected ONNX embedding output type")
    }

    private suspend fun extractOcrAndBarcodeText(bitmap: Bitmap): String {
        val parts = ArrayList<String>(3)
        val ocr = extractOcrText(bitmap)
        if (ocr.isNotBlank()) parts.add(ocr)

        var barcodes = detectBarcodes(bitmap)
        if (barcodes.isEmpty() && min(bitmap.width, bitmap.height) < 700) {
            val upscaled = Bitmap.createScaledBitmap(bitmap, bitmap.width * 2, bitmap.height * 2, true)
            try {
                barcodes = detectBarcodes(upscaled)
            } finally {
                if (upscaled !== bitmap) upscaled.recycle()
            }
        }
        if (barcodes.isNotEmpty()) {
            val hasQr = barcodes.any { it.format == Barcode.FORMAT_QR_CODE }
            parts.add(if (hasQr) "qr qrcode qr code barcode" else "barcode")
            val payloads = barcodes.mapNotNull { it.rawValue?.takeIf { v -> v.isNotBlank() } }
            if (payloads.isNotEmpty()) parts.add(payloads.joinToString(" "))
        }
        return parts.joinToString(" ").trim().take(1500)
    }

    private suspend fun detectBarcodes(bitmap: Bitmap): List<Barcode> = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        barcodeScanner.process(input)
            .addOnSuccessListener { list ->
                if (cont.isActive) cont.resume(list)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    private suspend fun extractOcrText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        textRecognizer.process(input)
            .addOnSuccessListener { result ->
                val text = result.text.replace(Regex("\\s+"), " ").trim()
                if (cont.isActive) cont.resume(text.take(1500))
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    companion object {
        const val MODEL_ID = "mobileclip-s0-v2"
        const val OCR_ONLY_MODEL_ID = "ocr-only-v1"

        private const val HF_BASE = "https://huggingface.co/Xenova/mobileclip_s0/resolve/main"
        private const val VISION_URL = "$HF_BASE/onnx/vision_model.onnx"
        private const val TEXT_URL = "$HF_BASE/onnx/text_model_uint8.onnx"
        private const val TOKENIZER_URL = "$HF_BASE/tokenizer.json"
    }
}
