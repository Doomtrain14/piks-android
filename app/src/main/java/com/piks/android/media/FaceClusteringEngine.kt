package com.piks.android.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.piks.android.data.api.MediaItem
import com.piks.android.data.api.PiksApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Serializable
data class PersonCluster(
    val id: String,
    val name: String = "",
    val cropPath: String,
    val mediaIds: List<String>,
    val embedding: List<Float>,
    val embeddingKind: String = "clip", // "clip" (512-d) or "desc" (64-d)
) {
    val photoCount: Int get() = mediaIds.size
}

@Serializable
private data class PersistedPeopleStore(
    val version: Int = 1,
    val scannedMediaIds: List<String> = emptyList(),
    val clusters: List<PersonCluster> = emptyList(),
)

data class PeopleUiState(
    val people: List<PersonCluster> = emptyList(),
    val scanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalToScan: Int = 0,
)

data class DuplicateGroupUi(
    val id: String,
    val reason: String, // "exact" | "ml" | "visual"
    val similarity: Float,
    val items: List<MediaItem>,
)

/**
 * On-device ML Face Detection + Clustering (for Library -> People) and ML Duplicate Photo Detection.
 * 100% private: runs ML Kit Face Detection + MobileCLIP-S0 embeddings completely locally on device.
 */
class FaceClusteringEngine(
    private val context: Context,
    private val api: PiksApiClient,
    private val smartSearch: SmartSearchEngine,
    private val scope: CoroutineScope,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val storeFile = File(context.filesDir, "piks_people_clusters_v1.json")
    private val cropsDir = File(context.filesDir, "piks_face_crops").apply { mkdirs() }

    private val _state = MutableStateFlow(PeopleUiState())
    val state: StateFlow<PeopleUiState> = _state.asStateFlow()

    private val scannedIds = LinkedHashSet<String>()
    private val clusters = ArrayList<PersonCluster>()
    private var scanJob: Job? = null

    private val faceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f)
            .build()
        FaceDetection.getClient(opts)
    }

    init {
        scope.launch(Dispatchers.IO) { loadPersistedStore() }
    }

    private fun loadPersistedStore() {
        if (!storeFile.exists()) return
        runCatching {
            val data = json.decodeFromString(PersistedPeopleStore.serializer(), storeFile.readText())
            synchronized(this) {
                scannedIds.clear()
                scannedIds.addAll(data.scannedMediaIds)
                clusters.clear()
                clusters.addAll(data.clusters.filter { File(it.cropPath).exists() && it.mediaIds.isNotEmpty() })
            }
            publishPeople()
        }
    }

    private fun savePersistedStore() {
        val snapshot = synchronized(this) {
            PersistedPeopleStore(
                version = 1,
                scannedMediaIds = scannedIds.toList(),
                clusters = clusters.toList(),
            )
        }
        runCatching {
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(json.encodeToString(snapshot))
            tmp.renameTo(storeFile)
        }
    }

    private fun publishPeople() {
        val sorted = synchronized(this) {
            clusters.sortedByDescending { it.mediaIds.size }
        }
        _state.update { it.copy(people = sorted) }
    }

    fun renamePerson(personId: String, newName: String) {
        scope.launch(Dispatchers.IO) {
            synchronized(this@FaceClusteringEngine) {
                val idx = clusters.indexOfFirst { it.id == personId }
                if (idx >= 0) {
                    clusters[idx] = clusters[idx].copy(name = newName.trim())
                }
            }
            savePersistedStore()
            publishPeople()
        }
    }

    fun clearAll() {
        scanJob?.cancel()
        scope.launch(Dispatchers.IO) {
            synchronized(this@FaceClusteringEngine) {
                scannedIds.clear()
                clusters.clear()
            }
            runCatching { storeFile.delete() }
            runCatching { cropsDir.listFiles()?.forEach { it.delete() } }
            _state.value = PeopleUiState()
        }
    }

    fun scanLibrary(items: List<MediaItem>, forceRescan: Boolean = false) {
        if (items.isEmpty()) return
        if (scanJob?.isActive == true && !forceRescan) return
        scanJob?.cancel()
        scanJob = scope.launch(Dispatchers.Default) {
            if (forceRescan) {
                synchronized(this@FaceClusteringEngine) {
                    scannedIds.clear()
                    clusters.clear()
                }
                runCatching { cropsDir.listFiles()?.forEach { it.delete() } }
            }
            val pending = synchronized(this@FaceClusteringEngine) {
                items.filter { !it.isVideo && it.id !in scannedIds }.take(400)
            }
            if (pending.isEmpty()) {
                publishPeople()
                return@launch
            }
            _state.update { it.copy(scanning = true, scannedCount = 0, totalToScan = pending.size) }
            try {
                var done = 0
                for (item in pending) {
                    val bmp = smartSearch.loadDecryptedThumbnail(item)
                    if (bmp != null) {
                        try {
                            val rects = detectFaceRects(bmp)
                            for ((fIdx, rect) in rects.take(6).withIndex()) {
                                val crop = cropFaceWithPadding(bmp, rect) ?: continue
                                try {
                                    val clipVec = smartSearch.encodeFaceCropEmbedding(crop)
                                    val kind = if (clipVec != null) "clip" else "desc"
                                    val vec = clipVec ?: computeColorStructureDescriptor(crop)
                                    val threshold = if (kind == "clip") 0.78f else 0.88f
                                    assignFaceToCluster(item.id, fIdx, crop, vec, kind, threshold)
                                } finally {
                                    crop.recycle()
                                }
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                    synchronized(this@FaceClusteringEngine) { scannedIds.add(item.id) }
                    done++
                    if (done % 4 == 0 || done == pending.size) {
                        publishPeople()
                        _state.update { it.copy(scannedCount = done) }
                    }
                    if (done % 12 == 0) savePersistedStore()
                }
                savePersistedStore()
            } finally {
                publishPeople()
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    private fun assignFaceToCluster(
        mediaId: String,
        faceIdx: Int,
        crop: Bitmap,
        vec: FloatArray,
        kind: String,
        threshold: Float,
    ) {
        var bestIdx = -1
        var bestSim = threshold
        synchronized(this) {
            for (i in clusters.indices) {
                val c = clusters[i]
                if (c.embeddingKind != kind || c.embedding.size != vec.size) continue
                val sim = cosine(vec, c.embedding)
                if (sim >= bestSim) {
                    bestSim = sim
                    bestIdx = i
                }
            }
            if (bestIdx >= 0) {
                val existing = clusters[bestIdx]
                val updatedMedia = if (mediaId in existing.mediaIds) existing.mediaIds else existing.mediaIds + mediaId
                val n = existing.mediaIds.size.coerceAtLeast(1).toFloat()
                val avg = FloatArray(vec.size) { k -> (existing.embedding[k] * n + vec[k]) / (n + 1f) }
                normalizeInPlace(avg)
                clusters[bestIdx] = existing.copy(mediaIds = updatedMedia, embedding = avg.toList())
                return
            }
        }
        val cropFile = File(cropsDir, "face_${mediaId.take(12)}_${faceIdx}_${UUID.randomUUID().toString().take(6)}.jpg")
        runCatching {
            FileOutputStream(cropFile).use { out ->
                crop.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
        }.onSuccess {
            synchronized(this) {
                clusters += PersonCluster(
                    id = "person_${UUID.randomUUID().toString().take(8)}",
                    name = "",
                    cropPath = cropFile.absolutePath,
                    mediaIds = listOf(mediaId),
                    embedding = vec.toList(),
                    embeddingKind = kind,
                )
            }
        }
    }

    private suspend fun detectFaceRects(bitmap: Bitmap): List<Rect> = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        faceDetector.process(input)
            .addOnSuccessListener { faces ->
                val rects = faces
                    .map { it.boundingBox }
                    .filter { it.width() >= 28 && it.height() >= 28 }
                if (cont.isActive) cont.resume(rects)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    private fun cropFaceWithPadding(bitmap: Bitmap, box: Rect): Bitmap? {
        val padW = (box.width() * 0.28f).toInt()
        val padH = (box.height() * 0.28f).toInt()
        val left = (box.left - padW).coerceIn(0, bitmap.width - 1)
        val top = (box.top - padH).coerceIn(0, bitmap.height - 1)
        val right = (box.right + padW).coerceIn(left + 1, bitmap.width)
        val bottom = (box.bottom + padH).coerceIn(top + 1, bitmap.height)
        val w = right - left
        val h = bottom - top
        if (w < 16 || h < 16) return null
        val sub = Bitmap.createBitmap(bitmap, left, top, w, h)
        val scaled = Bitmap.createScaledBitmap(sub, 160, 160, true)
        if (sub !== scaled) sub.recycle()
        return scaled
    }

    /** Lightweight 64-dim normalized spatial color/luma face descriptor fallback when CLIP model isn't downloaded. */
    private fun computeColorStructureDescriptor(crop: Bitmap): FloatArray {
        val small = Bitmap.createScaledBitmap(crop, 8, 8, true)
        val vec = FloatArray(64)
        try {
            val pixels = IntArray(64)
            small.getPixels(pixels, 0, 8, 0, 0, 8, 8)
            var mean = 0f
            for (i in 0 until 64) {
                val p = pixels[i]
                val luma = Color.red(p) * 0.299f + Color.green(p) * 0.587f + Color.blue(p) * 0.114f
                vec[i] = luma
                mean += luma
            }
            mean /= 64f
            for (i in 0 until 64) vec[i] -= mean
            normalizeInPlace(vec)
        } finally {
            if (small !== crop) small.recycle()
        }
        return vec
    }

    // --- ML Duplicate Photo Detection ---

    suspend fun scanDuplicates(knownItems: List<MediaItem>): List<DuplicateGroupUi> = withContext(Dispatchers.Default) {
        val itemMap = LinkedHashMap<String, MediaItem>()
        for (it in knownItems) itemMap[it.id] = it

        val groups = ArrayList<DuplicateGroupUi>()
        val usedIds = HashSet<String>()

        // 1. Server exact blind-index hash duplicates
        runCatching { api.getDuplicates().groups }.getOrDefault(emptyList()).forEach { dto ->
            if (dto.items.size > 1) {
                val sorted = dto.items.sortedByDescending { it.effectiveSizeBytes }
                sorted.forEach { itemMap[it.id] = it; usedIds.add(it.id) }
                groups += DuplicateGroupUi(
                    id = dto.id,
                    reason = "exact",
                    similarity = 1f,
                    items = sorted,
                )
            }
        }

        // 2. On-device MobileCLIP-S0 ML near-duplicate detection (cosine >= 0.945)
        val mlPairs = smartSearch.findMlDuplicatePairs(minCosine = 0.945f)
        if (mlPairs.isNotEmpty()) {
            val parent = HashMap<String, String>()
            val simMap = HashMap<String, Float>()
            fun find(x: String): String {
                var cur = x
                while (parent[cur] != null && parent[cur] != cur) cur = parent[cur]!!
                return cur
            }
            for ((a, b, sim) in mlPairs) {
                if (a in usedIds || b in usedIds) continue
                val ra = find(a)
                val rb = find(b)
                if (ra != rb) parent[rb] = ra
                simMap[ra] = max(simMap[ra] ?: sim, sim)
            }
            val buckets = HashMap<String, MutableList<String>>()
            for ((a, b, _) in mlPairs) {
                if (a in usedIds || b in usedIds) continue
                val r = find(a)
                val list = buckets.getOrPut(r) { ArrayList() }
                if (a !in list) list += a
                if (b !in list) list += b
            }
            for ((root, ids) in buckets) {
                if (ids.size < 2) continue
                val resolved = ids.mapNotNull { id ->
                    itemMap[id] ?: runCatching { api.getMedia(id) }.getOrNull()?.also { itemMap[id] = it }
                }.sortedByDescending { it.effectiveSizeBytes }
                if (resolved.size > 1) {
                    resolved.forEach { usedIds.add(it.id) }
                    groups += DuplicateGroupUi(
                        id = "ml_${resolved.first().id}",
                        reason = "ml",
                        similarity = simMap[root] ?: 0.95f,
                        items = resolved,
                    )
                }
            }
        }

        // 3. Perceptual dHash fallback across photos not yet matched (catches near-duplicates even without CLIP!)
        val remaining = knownItems.filter { !it.isVideo && it.id !in usedIds }.take(100)
        if (remaining.size >= 2) {
            val hashed = ArrayList<Pair<MediaItem, Long>>()
            for (item in remaining) {
                val bmp = smartSearch.loadDecryptedThumbnail(item) ?: continue
                try {
                    hashed += item to computeDHash64(bmp)
                } finally {
                    bmp.recycle()
                }
            }
            val localUsed = HashSet<String>()
            for (i in hashed.indices) {
                val (a, ha) = hashed[i]
                if (a.id in localUsed) continue
                val cluster = ArrayList<MediaItem>().apply { add(a) }
                var bestDist = 64
                for (j in i + 1 until hashed.size) {
                    val (b, hb) = hashed[j]
                    if (b.id in localUsed) continue
                    val dist = java.lang.Long.bitCount(ha xor hb)
                    if (dist <= 5) {
                        cluster += b
                        bestDist = min(bestDist, dist)
                    }
                }
                if (cluster.size > 1) {
                    val sorted = cluster.sortedByDescending { it.effectiveSizeBytes }
                    sorted.forEach { localUsed.add(it.id) }
                    groups += DuplicateGroupUi(
                        id = "vis_${sorted.first().id}",
                        reason = "visual",
                        similarity = (1f - bestDist / 64f).coerceIn(0.9f, 0.99f),
                        items = sorted,
                    )
                }
            }
        }

        groups.sortedByDescending { g -> g.items.drop(1).sumOf { it.effectiveSizeBytes } }
    }

    private fun computeDHash64(bitmap: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        try {
            val pixels = IntArray(9 * 8)
            small.getPixels(pixels, 0, 9, 0, 0, 9, 8)
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val p1 = pixels[y * 9 + x]
                    val p2 = pixels[y * 9 + x + 1]
                    val l1 = Color.red(p1) * 0.299f + Color.green(p1) * 0.587f + Color.blue(p1) * 0.114f
                    val l2 = Color.red(p2) * 0.299f + Color.green(p2) * 0.587f + Color.blue(p2) * 0.114f
                    if (l1 > l2) hash = hash or (1L shl bit)
                    bit++
                }
            }
        } finally {
            if (small !== bitmap) small.recycle()
        }
        return hash
    }

    private fun cosine(a: FloatArray, b: List<Float>): Float {
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    private fun normalizeInPlace(v: FloatArray) {
        var sumSq = 0f
        for (x in v) sumSq += x * x
        val norm = sqrt(sumSq.toDouble()).toFloat()
        if (norm > 1e-6f) {
            for (i in v.indices) v[i] /= norm
        }
    }
}
