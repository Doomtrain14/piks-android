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
import com.piks.android.data.prefs.FaceGroupingStrictness
import com.piks.android.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    val exemplars: List<List<Float>> = emptyList(),
    val upperEmbedding: List<Float> = emptyList(),
    val customCover: Boolean = false,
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
    private val settingsStore: SettingsStore,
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

    /**
     * Renames a person cluster. If another cluster already has the same name (case-insensitive),
     * merges the two clusters into one (combining photos + face exemplars so masks/accessories
     * match even better on future scans!) and returns the resulting merged cluster.
     */
    fun renamePerson(personId: String, newName: String): PersonCluster? {
        val trimmed = newName.trim()
        var result: PersonCluster? = null
        var cropToDelete: String? = null
        synchronized(this@FaceClusteringEngine) {
            val idx = clusters.indexOfFirst { it.id == personId }
            if (idx < 0) return null
            val current = clusters[idx]
            val existingIdx = if (trimmed.isNotEmpty()) {
                clusters.indexOfFirst { it.id != personId && it.name.equals(trimmed, ignoreCase = true) }
            } else {
                -1
            }
            if (existingIdx >= 0) {
                val target = clusters[existingIdx]
                val mergedMedia = (target.mediaIds + current.mediaIds).distinct()
                val mergedExemplars = combineExemplars(
                    target.exemplars.ifEmpty { listOf(target.embedding) },
                    current.exemplars.ifEmpty { listOf(current.embedding) },
                    target.embeddingKind == current.embeddingKind,
                )
                val mergedUpper = if (target.upperEmbedding.size == current.upperEmbedding.size && target.upperEmbedding.isNotEmpty()) {
                    averageNormalized(target.upperEmbedding, current.upperEmbedding)
                } else {
                    target.upperEmbedding.ifEmpty { current.upperEmbedding }
                }
                val mergedCentroid = if (target.embedding.size == current.embedding.size && target.embeddingKind == current.embeddingKind) {
                    averageNormalized(target.embedding, current.embedding)
                } else {
                    target.embedding
                }
                val merged = target.copy(
                    name = trimmed,
                    mediaIds = mergedMedia,
                    embedding = mergedCentroid,
                    exemplars = mergedExemplars,
                    upperEmbedding = mergedUpper,
                )
                clusters[existingIdx] = merged
                clusters.removeAt(idx)
                if (current.cropPath != target.cropPath) cropToDelete = current.cropPath
                result = merged
            } else {
                val updated = current.copy(name = trimmed)
                clusters[idx] = updated
                result = updated
            }
        }
        scope.launch(Dispatchers.IO) {
            cropToDelete?.let { runCatching { File(it).delete() } }
            savePersistedStore()
        }
        publishPeople()
        return result
    }

    /**
     * Lets the user pick any photo of this person as their portrait cover photo
     * (shown in the Library People folder, People grid, Merge suggestions, and Search).
     */
    suspend fun setPersonCoverFromMedia(personId: String, item: MediaItem): PersonCluster? = withContext(Dispatchers.Default) {
        val bmp = smartSearch.loadDecryptedThumbnail(item) ?: return@withContext null
        try {
            val rects = detectFaceRects(bmp)
            val chosenCrop: Bitmap = if (rects.isNotEmpty()) {
                // Pick the largest detected face crop in the chosen photo
                val bestBox = rects.maxBy { it.width() * it.height() }
                cropFaceWithPadding(bmp, bestBox) ?: centerSquare160(bmp)
            } else {
                centerSquare160(bmp)
            }
            val newFile = File(cropsDir, "cover_${personId.take(12)}_${System.currentTimeMillis()}.jpg")
            try {
                FileOutputStream(newFile).use { out ->
                    chosenCrop.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
            } finally {
                if (chosenCrop !== bmp) chosenCrop.recycle()
            }
            var oldCropToDelete: String? = null
            var updated: PersonCluster? = null
            synchronized(this@FaceClusteringEngine) {
                val idx = clusters.indexOfFirst { it.id == personId }
                if (idx >= 0) {
                    val cur = clusters[idx]
                    oldCropToDelete = cur.cropPath
                    updated = cur.copy(cropPath = newFile.absolutePath, customCover = true)
                    clusters[idx] = updated!!
                }
            }
            if (oldCropToDelete != null && oldCropToDelete != newFile.absolutePath) {
                runCatching { File(oldCropToDelete!!).delete() }
            }
            savePersistedStore()
            publishPeople()
            updated
        } finally {
            bmp.recycle()
        }
    }

    private fun centerSquare160(bitmap: Bitmap): Bitmap {
        val side = min(bitmap.width, bitmap.height)
        val x = (bitmap.width - side) / 2
        val y = (bitmap.height - side) / 2
        val sq = Bitmap.createBitmap(bitmap, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(sq, 160, 160, true)
        if (sq !== scaled) sq.recycle()
        return scaled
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
            val strictness = runCatching { settingsStore.faceGroupingStrictnessFlow.first() }.getOrDefault(FaceGroupingStrictness.BALANCED)
            val matchAccessories = runCatching { settingsStore.faceMatchAccessoriesFlow.first() }.getOrDefault(false)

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
                                    val upperVec = if (matchAccessories || strictness == FaceGroupingStrictness.RELAXED) {
                                        val upperCrop = Bitmap.createBitmap(crop, 0, 0, crop.width, (crop.height * 0.58f).toInt().coerceAtLeast(16))
                                        try {
                                            if (kind == "clip") {
                                                smartSearch.encodeFaceCropEmbedding(upperCrop) ?: computeColorStructureDescriptor(upperCrop)
                                            } else {
                                                computeColorStructureDescriptor(upperCrop)
                                            }
                                        } finally {
                                            if (upperCrop !== crop) upperCrop.recycle()
                                        }
                                    } else {
                                        FloatArray(0)
                                    }
                                    assignFaceToCluster(item.id, fIdx, crop, vec, upperVec, kind, strictness, matchAccessories)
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
                if (strictness == FaceGroupingStrictness.RELAXED) {
                    consolidateSimilarClusters(matchAccessories)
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
        upperVec: FloatArray,
        kind: String,
        strictness: FaceGroupingStrictness,
        matchAccessories: Boolean,
    ) {
        val fullThresh = when (strictness) {
            FaceGroupingStrictness.STRICT -> if (kind == "clip") 0.83f else 0.91f
            FaceGroupingStrictness.BALANCED -> if (kind == "clip") 0.78f else 0.88f
            FaceGroupingStrictness.RELAXED -> if (kind == "clip") 0.73f else 0.84f
        }
        val upperThresh = when (strictness) {
            FaceGroupingStrictness.STRICT -> if (kind == "clip") 0.86f else 0.92f
            FaceGroupingStrictness.BALANCED -> if (kind == "clip") 0.82f else 0.89f
            FaceGroupingStrictness.RELAXED -> if (kind == "clip") 0.77f else 0.86f
        }
        val maskFloor = when (strictness) {
            FaceGroupingStrictness.STRICT -> if (kind == "clip") 0.72f else 0.80f
            FaceGroupingStrictness.BALANCED -> if (kind == "clip") 0.68f else 0.76f
            FaceGroupingStrictness.RELAXED -> if (kind == "clip") 0.63f else 0.72f
        }
        val allowUpperMatch = matchAccessories || strictness == FaceGroupingStrictness.RELAXED

        var bestIdx = -1
        var bestScore = -1f
        synchronized(this) {
            for (i in clusters.indices) {
                val c = clusters[i]
                if (c.embeddingKind != kind || c.embedding.size != vec.size) continue
                val exList = c.exemplars.ifEmpty { listOf(c.embedding) }
                var maxFull = cosine(vec, c.embedding)
                for (ex in exList) {
                    if (ex.size == vec.size) {
                        val s = cosine(vec, ex)
                        if (s > maxFull) maxFull = s
                    }
                }
                val upperSim = if (allowUpperMatch && c.upperEmbedding.size == upperVec.size && upperVec.isNotEmpty()) {
                    cosine(upperVec, c.upperEmbedding)
                } else {
                    0f
                }
                val matched = maxFull >= fullThresh || (allowUpperMatch && upperSim >= upperThresh && maxFull >= maskFloor)
                val combined = max(maxFull, upperSim * 0.96f)
                if (matched && combined > bestScore) {
                    bestScore = combined
                    bestIdx = i
                }
            }
            if (bestIdx >= 0) {
                val existing = clusters[bestIdx]
                val updatedMedia = if (mediaId in existing.mediaIds) existing.mediaIds else existing.mediaIds + mediaId
                val n = existing.mediaIds.size.coerceAtLeast(1).toFloat()
                val avg = FloatArray(vec.size) { k -> (existing.embedding[k] * n + vec[k]) / (n + 1f) }
                normalizeInPlace(avg)
                val nextExemplars = existing.exemplars.ifEmpty { listOf(existing.embedding) }.toMutableList()
                // Keep up to 6 diverse exemplars (e.g., with & without mask/glasses)
                if (nextExemplars.size < 6 && nextExemplars.all { cosine(vec, it) < 0.90f }) {
                    nextExemplars.add(vec.toList())
                }
                val nextUpper = if (existing.upperEmbedding.size == upperVec.size && upperVec.isNotEmpty()) {
                    val u = FloatArray(upperVec.size) { k -> (existing.upperEmbedding[k] * n + upperVec[k]) / (n + 1f) }
                    normalizeInPlace(u)
                    u.toList()
                } else {
                    upperVec.toList()
                }
                clusters[bestIdx] = existing.copy(
                    mediaIds = updatedMedia,
                    embedding = avg.toList(),
                    exemplars = nextExemplars,
                    upperEmbedding = nextUpper,
                )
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
                    exemplars = listOf(vec.toList()),
                    upperEmbedding = upperVec.toList(),
                )
            }
        }
    }

    /** Consolidates unnamed clusters in Relaxed mode only. */
    private fun consolidateSimilarClusters(allowUpperMatch: Boolean) {
        synchronized(this) {
            var changed = true
            var passes = 0
            while (changed && passes < 3) {
                changed = false
                passes++
                outer@ for (i in clusters.indices) {
                    for (j in i + 1 until clusters.size) {
                        val a = clusters[i]
                        val b = clusters[j]
                        if (a.embeddingKind != b.embeddingKind || a.embedding.size != b.embedding.size) continue
                        if (a.name.isNotBlank() && b.name.isNotBlank() && !a.name.equals(b.name, ignoreCase = true)) continue
                        val thresh = if (a.embeddingKind == "clip") 0.76f else 0.87f
                        val exA = a.exemplars.ifEmpty { listOf(a.embedding) }
                        val exB = b.exemplars.ifEmpty { listOf(b.embedding) }
                        var maxSim = 0f
                        for (va in exA) {
                            for (vb in exB) {
                                if (va.size == vb.size) {
                                    var d = 0f
                                    for (k in va.indices) d += va[k] * vb[k]
                                    if (d > maxSim) maxSim = d
                                }
                            }
                        }
                        val upperSim = if (allowUpperMatch && a.upperEmbedding.size == b.upperEmbedding.size && a.upperEmbedding.isNotEmpty()) {
                            var d = 0f
                            for (k in a.upperEmbedding.indices) d += a.upperEmbedding[k] * b.upperEmbedding[k]
                            d
                        } else {
                            0f
                        }
                        if (maxSim >= thresh || (allowUpperMatch && upperSim >= 0.81f && maxSim >= 0.67f)) {
                            val keepA = a.mediaIds.size >= b.mediaIds.size || (a.name.isNotBlank() && b.name.isBlank())
                            val primary = if (keepA) a else b
                            val secondary = if (keepA) b else a
                            val merged = primary.copy(
                                name = primary.name.ifBlank { secondary.name },
                                mediaIds = (primary.mediaIds + secondary.mediaIds).distinct(),
                                embedding = averageNormalized(primary.embedding, secondary.embedding),
                                exemplars = combineExemplars(exA, exB, true),
                                upperEmbedding = if (primary.upperEmbedding.size == secondary.upperEmbedding.size && primary.upperEmbedding.isNotEmpty()) {
                                    averageNormalized(primary.upperEmbedding, secondary.upperEmbedding)
                                } else {
                                    primary.upperEmbedding.ifEmpty { secondary.upperEmbedding }
                                },
                            )
                            clusters[i] = merged
                            clusters.removeAt(j)
                            changed = true
                            break@outer
                        }
                    }
                }
            }
        }
    }

    private fun combineExemplars(a: List<List<Float>>, b: List<List<Float>>, sameKind: Boolean): List<List<Float>> {
        if (!sameKind) return a.take(6)
        val out = a.take(6).toMutableList()
        for (vec in b) {
            if (out.size >= 6) break
            if (out.all { it.size == vec.size && cosineLists(it, vec) < 0.90f }) {
                out.add(vec)
            }
        }
        return out
    }

    private fun averageNormalized(a: List<Float>, b: List<Float>): List<Float> {
        val out = FloatArray(a.size) { i -> (a[i] + b[i]) * 0.5f }
        normalizeInPlace(out)
        return out.toList()
    }

    private fun cosineLists(a: List<Float>, b: List<Float>): Float {
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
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
