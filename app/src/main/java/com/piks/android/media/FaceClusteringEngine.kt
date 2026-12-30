package com.piks.android.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.piks.android.crypto.PiksCryptoEngine
import com.piks.android.crypto.VaultManager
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
    /** Spatial per-face identifiers ("<mediaId>@<cx20>_<cy20>") so multi-person photos keep distinct faces separate. */
    val faceKeys: List<String> = emptyList(),
    /** Media IDs explicitly removed by the user ("Not this person") so they never re-attach wrongly. */
    val rejectedMediaIds: List<String> = emptyList(),
) {
    val photoCount: Int get() = mediaIds.size
}

@Serializable
private data class SyncedPersonRecord(
    val id: String,
    val name: String,
    val mediaIds: List<String>,
    val faceKeys: List<String> = emptyList(),
    val rejectedMediaIds: List<String> = emptyList(),
    val embedding: List<Float> = emptyList(),
    val embeddingKind: String = "clip",
    val exemplars: List<List<Float>> = emptyList(),
    val upperEmbedding: List<Float> = emptyList(),
    val customCover: Boolean = false,
    val cropJpegB64: String? = null,
)

@Serializable
private data class SyncedPeoplePayload(
    val version: Int = 1,
    val updatedAtMs: Long = 0L,
    val people: List<SyncedPersonRecord> = emptyList(),
)

@Serializable
private data class PersistedPeopleStore(
    val version: Int = 1,
    val scannedMediaIds: List<String> = emptyList(),
    val clusters: List<PersonCluster> = emptyList(),
)

data class SuggestedPersonMatch(
    val targetPersonId: String,
    val name: String,
    val cropPath: String,
    val similarityPct: Int,
)

data class PeopleUiState(
    val people: List<PersonCluster> = emptyList(),
    val suggestionsByUnnamedId: Map<String, SuggestedPersonMatch> = emptyMap(),
    val scanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalToScan: Int = 0,
    val syncedWithAccount: Boolean = false,
)

data class DuplicateGroupUi(
    val id: String,
    val reason: String, // "exact" | "ml" | "visual"
    val similarity: Float,
    val items: List<MediaItem>,
)

/**
 * On-device ML Face Detection + Clustering (for Library -> People) with Zero-Knowledge E2EE
 * per-user cross-device sync (encrypted client-side with the user's Vault SearchKey) and
 * ML Duplicate Photo Detection.
 */
class FaceClusteringEngine(
    private val context: Context,
    private val api: PiksApiClient,
    private val vaultManager: VaultManager,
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
        // ACCURATE mode + landmarks filters out most non-human toy/figurine/cartoon false positives
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
        FaceDetection.getClient(opts)
    }

    init {
        scope.launch(Dispatchers.IO) { loadPersistedStore() }
    }

    /** Resolves a persisted crop path resiliently by filename inside `cropsDir` if the prefix changed. */
    private fun resolveExistingCropPath(rawPath: String): String? {
        val direct = File(rawPath)
        if (direct.exists()) return direct.absolutePath
        val byName = File(cropsDir, direct.name)
        if (byName.exists()) return byName.absolutePath
        return null
    }

    private fun loadPersistedStore() {
        if (!storeFile.exists()) return
        runCatching {
            val data = json.decodeFromString(PersistedPeopleStore.serializer(), storeFile.readText())
            var removedCrops: List<String> = emptyList()
            synchronized(this) {
                scannedIds.clear()
                scannedIds.addAll(data.scannedMediaIds)
                clusters.clear()
                for (cl in data.clusters) {
                    if (cl.mediaIds.isEmpty()) continue
                    val resolved = resolveExistingCropPath(cl.cropPath) ?: continue
                    clusters += if (resolved != cl.cropPath) cl.copy(cropPath = resolved) else cl
                }
                removedCrops = enforceNamedFaceExclusivityLocked()
            }
            removedCrops.forEach { safeDeleteUnusedCrop(it) }
            publishPeople()
        }
    }

    private fun safeDeleteUnusedCrop(path: String) {
        val targetName = File(path).name
        if (targetName.isBlank()) return
        val stillUsed = synchronized(this) {
            clusters.any { File(it.cropPath).name == targetName }
        }
        if (!stillUsed) {
            runCatching { File(path).delete() }
            runCatching { File(cropsDir, targetName).delete() }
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

    private fun computeSuggestionsLocked(sorted: List<PersonCluster>): Map<String, SuggestedPersonMatch> {
        val named = sorted.filter { it.name.isNotBlank() && it.embedding.isNotEmpty() }
        if (named.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, SuggestedPersonMatch>()
        for (u in sorted) {
            if (u.name.isNotBlank() || u.embedding.isEmpty()) continue
            val exU = u.exemplars.ifEmpty { listOf(u.embedding) }
            val minThresh = if (u.embeddingKind == "clip") 0.56f else 0.72f
            var bestTarget: PersonCluster? = null
            var bestSim = -1f
            for (n in named) {
                if (n.embeddingKind != u.embeddingKind || n.embedding.size != u.embedding.size) continue
                // Skip if user previously rejected all items of this unnamed cluster for this named person
                if (u.mediaIds.isNotEmpty() && u.mediaIds.all { it in n.rejectedMediaIds }) continue
                val exN = n.exemplars.ifEmpty { listOf(n.embedding) }
                var maxSim = cosineLists(u.embedding, n.embedding)
                for (vu in exU) {
                    for (vn in exN) {
                        if (vu.size == vn.size) {
                            val s = cosineLists(vu, vn)
                            if (s > maxSim) maxSim = s
                        }
                    }
                }
                if (u.upperEmbedding.isNotEmpty() && u.upperEmbedding.size == n.upperEmbedding.size) {
                    val uSim = cosineLists(u.upperEmbedding, n.upperEmbedding) * 0.94f
                    if (uSim > maxSim) maxSim = uSim
                }
                if (maxSim >= minThresh && maxSim > bestSim) {
                    bestSim = maxSim
                    bestTarget = n
                }
            }
            if (bestTarget != null) {
                val pct = (bestSim * 100f).roundToInt().coerceIn(50, 99)
                result[u.id] = SuggestedPersonMatch(
                    targetPersonId = bestTarget.id,
                    name = bestTarget.name,
                    cropPath = bestTarget.cropPath,
                    similarityPct = pct,
                )
            }
        }
        return result
    }

    /** Dismisses a "Probably <Name>?" suggestion so it won't be suggested again for that unnamed person. */
    fun dismissSuggestion(unnamedId: String, rejectedNamedId: String) {
        synchronized(this) {
            val u = clusters.firstOrNull { it.id == unnamedId } ?: return
            val nIdx = clusters.indexOfFirst { it.id == rejectedNamedId }
            if (nIdx < 0) return
            val n = clusters[nIdx]
            clusters[nIdx] = n.copy(rejectedMediaIds = (n.rejectedMediaIds + u.mediaIds).distinct())
        }
        scope.launch(Dispatchers.IO) {
            savePersistedStore()
            pushToServer()
        }
        publishPeople()
    }

    private fun publishPeople() {
        val (sorted, suggestions) = synchronized(this) {
            val s = clusters.sortedWith(
                compareByDescending<PersonCluster> { it.name.isNotBlank() }
                    .thenByDescending { it.mediaIds.size }
                    .thenBy { it.name.lowercase() },
            )
            s to computeSuggestionsLocked(s)
        }
        _state.update { it.copy(people = sorted, suggestionsByUnnamedId = suggestions) }
    }

    /**
     * Per-face exclusivity: guarantees that a specific detected face already assigned to a named
     * person is NEVER also listed as an unnamed person, while preserving OTHER distinct people
     * who appear in the exact same group photo or video!
     */
    private fun enforceNamedFaceExclusivityLocked(): List<String> {
        val namedClusters = clusters.filter { it.name.isNotBlank() }
        if (namedClusters.isEmpty()) return emptyList()

        val namedFaceKeys = HashSet<String>()
        for (nc in namedClusters) namedFaceKeys.addAll(nc.faceKeys)

        val cropsToDelete = ArrayList<String>()
        val it = clusters.listIterator()
        while (it.hasNext()) {
            val c = it.next()
            if (c.name.isNotBlank()) continue

            if (c.faceKeys.isNotEmpty()) {
                val remainingKeys = c.faceKeys.filterNot { fk -> fk in namedFaceKeys }
                if (remainingKeys.size != c.faceKeys.size) {
                    val remainingMediaIds = remainingKeys
                        .map { fk -> fk.substringBefore('@') }
                        .distinct()
                    if (remainingMediaIds.isEmpty()) {
                        cropsToDelete += c.cropPath
                        it.remove()
                    } else {
                        it.set(c.copy(mediaIds = remainingMediaIds, faceKeys = remainingKeys))
                    }
                }
            } else {
                // Legacy unnamed cluster without spatial faceKeys: only strip a shared photo if
                // this unnamed face's embedding actually resembles the named person on that photo.
                val exU = c.exemplars.ifEmpty { listOf(c.embedding) }
                val remainingMedia = c.mediaIds.filterNot { mid ->
                    namedClusters.any { nc ->
                        if (mid !in nc.mediaIds || nc.embeddingKind != c.embeddingKind || nc.embedding.size != c.embedding.size) {
                            false
                        } else {
                            val thresh = if (c.embeddingKind == "clip") 0.72f else 0.83f
                            val exN = nc.exemplars.ifEmpty { listOf(nc.embedding) }
                            var maxSim = 0f
                            for (vn in exN) {
                                for (vu in exU) {
                                    if (vn.size == vu.size) {
                                        val s = cosineLists(vn, vu)
                                        if (s > maxSim) maxSim = s
                                    }
                                }
                            }
                            maxSim >= thresh
                        }
                    }
                }
                if (remainingMedia.size != c.mediaIds.size) {
                    if (remainingMedia.isEmpty()) {
                        cropsToDelete += c.cropPath
                        it.remove()
                    } else {
                        it.set(c.copy(mediaIds = remainingMedia))
                    }
                }
            }
        }
        return cropsToDelete
    }

    /**
     * Uses a newly named (or merged) person's prototype exemplars to retroactively absorb
     * matching unnamed clusters, helping naming actively improve grouping across the library.
     */
    private fun pullMatchingUnnamedIntoNamedLocked(
        namedId: String,
        strictness: FaceGroupingStrictness,
        matchAccessories: Boolean,
    ): List<String> {
        val cropsToDelete = ArrayList<String>()
        val namedIdx = clusters.indexOfFirst { it.id == namedId }
        if (namedIdx < 0) return emptyList()
        var named = clusters[namedIdx]
        if (named.name.isBlank()) return emptyList()

        val kind = named.embeddingKind
        val baseFull = when (strictness) {
            FaceGroupingStrictness.STRICT -> if (kind == "clip") 0.83f else 0.91f
            FaceGroupingStrictness.BALANCED -> if (kind == "clip") 0.78f else 0.88f
            FaceGroupingStrictness.RELAXED -> if (kind == "clip") 0.73f else 0.84f
        }
        val guidedThresh = baseFull - 0.025f
        val overlapThresh = baseFull - 0.06f
        val allowUpper = matchAccessories || strictness == FaceGroupingStrictness.RELAXED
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

        val toRemove = ArrayList<Int>()
        for (i in clusters.indices) {
            val u = clusters[i]
            if (u.id == named.id || u.name.isNotBlank()) continue
            if (u.embeddingKind != named.embeddingKind || u.embedding.size != named.embedding.size) continue
            val exN = named.exemplars.ifEmpty { listOf(named.embedding) }
            val exU = u.exemplars.ifEmpty { listOf(u.embedding) }
            var maxSim = 0f
            for (vn in exN) {
                for (vu in exU) {
                    if (vn.size == vu.size) {
                        val s = cosineLists(vn, vu)
                        if (s > maxSim) maxSim = s
                    }
                }
            }
            val upperSim = if (allowUpper && named.upperEmbedding.size == u.upperEmbedding.size && named.upperEmbedding.isNotEmpty()) {
                cosineLists(named.upperEmbedding, u.upperEmbedding)
            } else {
                0f
            }
            val sharesPhoto = u.mediaIds.any { it in named.mediaIds }
            val matches = maxSim >= guidedThresh ||
                (sharesPhoto && maxSim >= overlapThresh) ||
                (allowUpper && upperSim >= upperThresh && maxSim >= maskFloor)
            if (matches) {
                named = named.copy(
                    mediaIds = (named.mediaIds + u.mediaIds).distinct(),
                    faceKeys = (named.faceKeys + u.faceKeys).distinct(),
                    embedding = averageNormalized(named.embedding, u.embedding),
                    exemplars = combineExemplars(exN, exU, sameKind = true, maxCount = 16),
                    upperEmbedding = if (named.upperEmbedding.size == u.upperEmbedding.size && named.upperEmbedding.isNotEmpty()) {
                        averageNormalized(named.upperEmbedding, u.upperEmbedding)
                    } else {
                        named.upperEmbedding.ifEmpty { u.upperEmbedding }
                    },
                )
                if (u.cropPath != named.cropPath) cropsToDelete += u.cropPath
                toRemove += i
            }
        }
        val curIdx = clusters.indexOfFirst { it.id == named.id }
        if (curIdx >= 0) clusters[curIdx] = named
        for (idx in toRemove.sortedDescending()) {
            clusters.removeAt(idx)
        }
        return cropsToDelete
    }

    /**
     * Renames a person cluster. If another cluster already has the same name (case-insensitive),
     * merges both into one (combining photos + up to 12 diverse face exemplars), pulls in
     * matching unnamed clusters using the newly named person's profile, and ensures none of
     * their photos remain listed under unnamed people.
     */
    fun renamePerson(personId: String, newName: String, knownLibraryItems: List<MediaItem> = emptyList()): PersonCluster? {
        val trimmed = newName.trim()
        var result: PersonCluster? = null
        val cropsToDelete = ArrayList<String>()
        val strictness = FaceGroupingStrictness.BALANCED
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
                    sameKind = target.embeddingKind == current.embeddingKind,
                    maxCount = 16,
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
                val preferCurrentCover = !target.customCover && current.customCover
                val chosenCrop = if (preferCurrentCover) current.cropPath else target.cropPath
                val droppedCrop = if (preferCurrentCover) target.cropPath else current.cropPath
                val merged = target.copy(
                    name = trimmed,
                    cropPath = chosenCrop,
                    customCover = target.customCover || current.customCover,
                    mediaIds = mergedMedia,
                    faceKeys = (target.faceKeys + current.faceKeys).distinct(),
                    rejectedMediaIds = (target.rejectedMediaIds + current.rejectedMediaIds)
                        .distinct()
                        .filterNot { it in mergedMedia },
                    embedding = mergedCentroid,
                    exemplars = mergedExemplars,
                    upperEmbedding = mergedUpper,
                )
                clusters[existingIdx] = merged
                clusters.removeAt(idx)
                if (droppedCrop != chosenCrop) cropsToDelete += droppedCrop
                result = merged
            } else {
                val updated = current.copy(name = trimmed)
                clusters[idx] = updated
                result = updated
            }
            val finalId = result?.id
            if (trimmed.isNotEmpty() && finalId != null) {
                cropsToDelete += pullMatchingUnnamedIntoNamedLocked(finalId, strictness, matchAccessories = false)
                cropsToDelete += enforceNamedFaceExclusivityLocked()
                result = clusters.firstOrNull { it.id == finalId } ?: result
            }
        }
        val namedIdForAsync = result?.id
        scope.launch(Dispatchers.IO) {
            // Automatically enrich & re-match unnamed faces using the updated named person's profile
            if (trimmed.isNotEmpty() && namedIdForAsync != null) {
                val userStrict = runCatching { settingsStore.faceGroupingStrictnessFlow.first() }.getOrDefault(FaceGroupingStrictness.BALANCED)
                val userAcc = runCatching { settingsStore.faceMatchAccessoriesFlow.first() }.getOrDefault(false)
                val extraCrops = synchronized(this@FaceClusteringEngine) {
                    val c1 = pullMatchingUnnamedIntoNamedLocked(namedIdForAsync, userStrict, userAcc)
                    val c2 = enforceNamedFaceExclusivityLocked()
                    c1 + c2
                }
                extraCrops.forEach { runCatching { File(it).delete() } }
                if (extraCrops.isNotEmpty()) publishPeople()
            }
            cropsToDelete.forEach { runCatching { File(it).delete() } }
            savePersistedStore()
            pushToServer()
            // Automatically scan any remaining unscanned photos/videos with the newly named person as anchor
            if (trimmed.isNotEmpty() && knownLibraryItems.isNotEmpty()) {
                scanLibrary(knownLibraryItems, forceRescan = false, preserveNamed = true)
            }
        }
        publishPeople()
        return result
    }

    /**
     * Fixes a wrongly detected photo/video inside a person's gallery:
     * - Moves it to an existing person (`targetPersonId`),
     * - Splits it out into a new named person (`newPersonName`), or
     * - Removes it from `fromPersonId` ("Not this person") and marks it rejected for that person so it won't re-attach.
     * Also extracts the face embedding to train the destination person's profile and pushes E2EE sync.
     */
    suspend fun reassignMediaFromPerson(
        fromPersonId: String,
        item: MediaItem,
        targetPersonId: String? = null,
        newPersonName: String? = null,
    ): PersonCluster? = withContext(Dispatchers.Default) {
        val mediaId = item.id
        val cleanNewName = newPersonName?.trim().orEmpty()
        val hasTarget = !targetPersonId.isNullOrBlank() || cleanNewName.isNotEmpty()

        // Extract face crop & embedding from the photo/video so the destination person learns from this correction
        var extractedCropFile: File? = null
        var extractedVec: List<Float>? = null
        var extractedKind = "clip"
        if (hasTarget) {
            val bmp = smartSearch.loadDecryptedThumbnail(item)
            if (bmp != null) {
                try {
                    val rects = detectFaceRects(bmp)
                    val chosen = if (rects.isNotEmpty()) {
                        cropFaceWithPadding(bmp, rects.maxBy { it.width() * it.height() }, padRatio = 0.28f)
                    } else {
                        null
                    } ?: centerSquare160(bmp)
                    try {
                        val clipVec = smartSearch.encodeFaceCropEmbedding(chosen)
                        extractedKind = if (clipVec != null) "clip" else "desc"
                        extractedVec = (clipVec ?: computeColorStructureDescriptor(chosen)).toList()
                        val f = File(cropsDir, "fix_${mediaId.take(12)}_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(f).use { out -> chosen.compress(Bitmap.CompressFormat.JPEG, 88, out) }
                        extractedCropFile = f
                    } finally {
                        if (chosen !== bmp) chosen.recycle()
                    }
                } finally {
                    bmp.recycle()
                }
            }
        }

        var updatedSource: PersonCluster? = null
        var removedSourceCrop: String? = null
        var usedCropFile = false

        synchronized(this@FaceClusteringEngine) {
            val srcIdx = clusters.indexOfFirst { it.id == fromPersonId }
            if (srcIdx < 0) return@synchronized
            val src = clusters[srcIdx]
            val movedKeys = src.faceKeys.filter { it.substringBefore('@') == mediaId }
            val remainingMedia = src.mediaIds.filterNot { it == mediaId }
            val remainingKeys = src.faceKeys.filterNot { it.substringBefore('@') == mediaId }
            val nextRejected = (src.rejectedMediaIds + mediaId).distinct()

            if (remainingMedia.isEmpty() && src.name.isBlank()) {
                removedSourceCrop = src.cropPath
                clusters.removeAt(srcIdx)
            } else {
                val nextSrc = src.copy(
                    mediaIds = remainingMedia,
                    faceKeys = remainingKeys,
                    rejectedMediaIds = nextRejected,
                )
                clusters[srcIdx] = nextSrc
                updatedSource = nextSrc
            }

            if (hasTarget) {
                val destIdx = when {
                    !targetPersonId.isNullOrBlank() -> clusters.indexOfFirst { it.id == targetPersonId }
                    cleanNewName.isNotEmpty() -> clusters.indexOfFirst { it.name.equals(cleanNewName, ignoreCase = true) }
                    else -> -1
                }
                if (destIdx >= 0) {
                    val dest = clusters[destIdx]
                    val nextMedia = if (mediaId in dest.mediaIds) dest.mediaIds else dest.mediaIds + mediaId
                    val nextKeys = (dest.faceKeys + movedKeys).distinct()
                    val nextRej = dest.rejectedMediaIds.filterNot { it == mediaId }
                    val vec = extractedVec
                    val nextExemplars = if (vec != null && dest.embeddingKind == extractedKind && dest.embedding.size == vec.size) {
                        combineExemplars(dest.exemplars.ifEmpty { listOf(dest.embedding) }, listOf(vec), sameKind = true, maxCount = 16)
                    } else {
                        dest.exemplars
                    }
                    val nextEmbedding = if (vec != null && dest.embeddingKind == extractedKind && dest.embedding.size == vec.size) {
                        averageNormalized(dest.embedding, vec)
                    } else {
                        dest.embedding
                    }
                    clusters[destIdx] = dest.copy(
                        mediaIds = nextMedia,
                        faceKeys = nextKeys,
                        rejectedMediaIds = nextRej,
                        embedding = nextEmbedding,
                        exemplars = nextExemplars,
                    )
                } else if (cleanNewName.isNotEmpty() && extractedCropFile != null) {
                    usedCropFile = true
                    val vec = extractedVec ?: src.embedding
                    clusters += PersonCluster(
                        id = "person_${UUID.randomUUID().toString().take(8)}",
                        name = cleanNewName,
                        cropPath = extractedCropFile!!.absolutePath,
                        mediaIds = listOf(mediaId),
                        faceKeys = movedKeys,
                        embedding = vec,
                        embeddingKind = if (extractedVec != null) extractedKind else src.embeddingKind,
                        exemplars = listOf(vec),
                    )
                }
            }
        }

        if (!usedCropFile) {
            extractedCropFile?.let { runCatching { it.delete() } }
        }
        removedSourceCrop?.let { runCatching { File(it).delete() } }
        savePersistedStore()
        publishPeople()
        pushToServer()
        updatedSource
    }

    /**
     * Zero-Knowledge E2EE People Sync (Pull): downloads the user's encrypted People blob from
     * `/api/media/people-sync`, decrypts locally with SearchKey = HKDF(MasterKey, "piks-search-index-v1"),
     * restores missing cover portrait JPEGs, and merges synced named people cleanly with local clusters.
     */
    suspend fun syncFromServer() = withContext(Dispatchers.IO) {
        val mk = vaultManager.getMasterKeyCopy() ?: return@withContext
        try {
            val searchKey = PiksCryptoEngine.deriveSearchSubkey(mk)
            val resp = runCatching { api.getPeopleSync() }.getOrNull() ?: return@withContext
            if (!resp.synced || resp.encryptedBlobB64.isNullOrBlank() || resp.ivB64.isNullOrBlank()) {
                // If this device already has named people, push them up so other devices get them
                val hasLocalNamed = synchronized(this@FaceClusteringEngine) { clusters.any { it.name.isNotBlank() } }
                if (hasLocalNamed) pushToServer()
                return@withContext
            }
            val iv = PiksCryptoEngine.fromBase64(resp.ivB64)
            val cipher = PiksCryptoEngine.fromBase64(resp.encryptedBlobB64)
            val plainBytes = PiksCryptoEngine.aesGcmDecrypt(searchKey, iv, cipher)
            val payload = json.decodeFromString(SyncedPeoplePayload.serializer(), plainBytes.toString(Charsets.UTF_8))
            var mergedAny = false
            synchronized(this@FaceClusteringEngine) {
                for (rec in payload.people) {
                    if (rec.name.isBlank() || rec.mediaIds.isEmpty()) continue
                    val existingIdx = clusters.indexOfFirst {
                        it.id == rec.id || (it.name.isNotBlank() && it.name.equals(rec.name, ignoreCase = true))
                    }
                    // Restore synced portrait JPEG locally if needed
                    fun restoreCropFile(): String? {
                        val b64 = rec.cropJpegB64 ?: return null
                        return runCatching {
                            val bytes = PiksCryptoEngine.fromBase64(b64)
                            val f = File(cropsDir, "sync_${rec.id.take(12)}_${bytes.size}.jpg")
                            if (!f.exists()) f.writeBytes(bytes)
                            f.absolutePath
                        }.getOrNull()
                    }
                    if (existingIdx >= 0) {
                        val local = clusters[existingIdx]
                        val mergedMedia = (local.mediaIds + rec.mediaIds).distinct()
                            .filterNot { it in local.rejectedMediaIds || it in rec.rejectedMediaIds }
                        val mergedKeys = (local.faceKeys + rec.faceKeys).distinct()
                        val mergedRej = (local.rejectedMediaIds + rec.rejectedMediaIds).distinct()
                        val sameKind = local.embeddingKind == rec.embeddingKind && local.embedding.size == rec.embedding.size && rec.embedding.isNotEmpty()
                        val mergedEx = if (sameKind) {
                            combineExemplars(
                                local.exemplars.ifEmpty { listOf(local.embedding) },
                                rec.exemplars.ifEmpty { listOf(rec.embedding) },
                                sameKind = true,
                                maxCount = 16,
                            )
                        } else {
                            local.exemplars
                        }
                        val nextCrop = if (!local.customCover && rec.customCover) {
                            restoreCropFile() ?: local.cropPath
                        } else if (!File(local.cropPath).exists()) {
                            restoreCropFile() ?: local.cropPath
                        } else {
                            local.cropPath
                        }
                        clusters[existingIdx] = local.copy(
                            name = local.name.ifBlank { rec.name },
                            cropPath = nextCrop,
                            customCover = local.customCover || rec.customCover,
                            mediaIds = mergedMedia,
                            faceKeys = mergedKeys,
                            rejectedMediaIds = mergedRej,
                            exemplars = mergedEx,
                        )
                        mergedAny = true
                    } else {
                        val restored = restoreCropFile() ?: continue
                        clusters += PersonCluster(
                            id = rec.id,
                            name = rec.name,
                            cropPath = restored,
                            mediaIds = rec.mediaIds,
                            faceKeys = rec.faceKeys,
                            rejectedMediaIds = rec.rejectedMediaIds,
                            embedding = rec.embedding,
                            embeddingKind = rec.embeddingKind,
                            exemplars = rec.exemplars.ifEmpty { if (rec.embedding.isNotEmpty()) listOf(rec.embedding) else emptyList() },
                            upperEmbedding = rec.upperEmbedding,
                            customCover = rec.customCover,
                        )
                        mergedAny = true
                    }
                }
                if (mergedAny) {
                    enforceNamedFaceExclusivityLocked()
                }
            }
            if (mergedAny) {
                savePersistedStore()
                publishPeople()
            }
            _state.update { it.copy(syncedWithAccount = true) }
        } catch (_: Exception) {
            // Non-fatal; stays local if offline or server predates people-sync
        } finally {
            mk.fill(0)
        }
    }

    /** Zero-Knowledge E2EE People Sync (Push): encrypts all named people + 160px cover portraits with SearchKey. */
    suspend fun pushToServer() = withContext(Dispatchers.IO) {
        val mk = vaultManager.getMasterKeyCopy() ?: return@withContext
        try {
            val namedSnapshot = synchronized(this@FaceClusteringEngine) {
                clusters.filter { it.name.isNotBlank() && it.mediaIds.isNotEmpty() }
            }
            val records = namedSnapshot.take(120).map { p ->
                val cropB64 = runCatching {
                    val f = File(p.cropPath)
                    if (f.exists() && f.length() in 1..120_000L) {
                        PiksCryptoEngine.toBase64(f.readBytes())
                    } else {
                        null
                    }
                }.getOrNull()
                SyncedPersonRecord(
                    id = p.id,
                    name = p.name,
                    mediaIds = p.mediaIds,
                    faceKeys = p.faceKeys,
                    rejectedMediaIds = p.rejectedMediaIds,
                    embedding = p.embedding,
                    embeddingKind = p.embeddingKind,
                    exemplars = p.exemplars.take(16),
                    upperEmbedding = p.upperEmbedding,
                    customCover = p.customCover,
                    cropJpegB64 = cropB64,
                )
            }
            val payload = SyncedPeoplePayload(
                version = 1,
                updatedAtMs = System.currentTimeMillis(),
                people = records,
            )
            val plainBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            val searchKey = PiksCryptoEngine.deriveSearchSubkey(mk)
            val iv = PiksCryptoEngine.randomBytes(12)
            val cipher = PiksCryptoEngine.aesGcmEncrypt(searchKey, iv, plainBytes)
            api.putPeopleSync(PiksCryptoEngine.toBase64(cipher), PiksCryptoEngine.toBase64(iv))
            _state.update { it.copy(syncedWithAccount = true) }
        } catch (_: Exception) {
            // Non-fatal; retries on next edit or scan
        } finally {
            mk.fill(0)
        }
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
            pushToServer()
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

    fun clearAll(alsoClearServer: Boolean = false) {
        scanJob?.cancel()
        scope.launch(Dispatchers.IO) {
            synchronized(this@FaceClusteringEngine) {
                scannedIds.clear()
                clusters.clear()
            }
            runCatching { storeFile.delete() }
            runCatching { cropsDir.listFiles()?.forEach { it.delete() } }
            if (alsoClearServer) {
                runCatching { api.deletePeopleSync() }
            }
            _state.value = PeopleUiState()
        }
    }

    fun scanLibrary(items: List<MediaItem>, forceRescan: Boolean = false, preserveNamed: Boolean = true) {
        if (items.isEmpty()) return
        if (scanJob?.isActive == true && !forceRescan) return
        scanJob?.cancel()
        scanJob = scope.launch(Dispatchers.Default) {
            // Pull any encrypted named people synced from the user's other devices before scanning
            if (!forceRescan || preserveNamed) {
                syncFromServer()
            }
            val strictness = runCatching { settingsStore.faceGroupingStrictnessFlow.first() }.getOrDefault(FaceGroupingStrictness.BALANCED)
            val matchAccessories = runCatching { settingsStore.faceMatchAccessoriesFlow.first() }.getOrDefault(false)

            if (forceRescan) {
                if (preserveNamed) {
                    // Keep user-named people (names, custom covers, verified photos/faces, and learned exemplars)
                    // as guiding anchors; compare kept files strictly by FILENAME (never raw path strings!)
                    // and NEVER delete custom `cover_*` portraits during a preserveNamed rescan!
                    val keptCropNames = HashSet<String>()
                    synchronized(this@FaceClusteringEngine) {
                        val namedAnchors = clusters.filter { it.name.isNotBlank() }
                        clusters.clear()
                        clusters.addAll(namedAnchors)
                        for (anchor in namedAnchors) {
                            keptCropNames.add(File(anchor.cropPath).name)
                        }
                        scannedIds.clear()
                    }
                    runCatching {
                        cropsDir.listFiles()?.forEach { f ->
                            if (f.name !in keptCropNames && !f.name.startsWith("cover_")) {
                                f.delete()
                            }
                        }
                    }
                } else {
                    // Start Fresh: clear all names, groups, and server sync blob, then re-detect from scratch
                    synchronized(this@FaceClusteringEngine) {
                        clusters.clear()
                        scannedIds.clear()
                    }
                    runCatching { cropsDir.listFiles()?.forEach { it.delete() } }
                    runCatching { api.deletePeopleSync() }
                }
            }
            // Include BOTH photos AND videos (excluding anything in Trash)
            val pending = synchronized(this@FaceClusteringEngine) {
                items.filter { it.deletedAt.isNullOrBlank() && it.id !in scannedIds }.take(400)
            }
            if (pending.isEmpty()) {
                val removed = synchronized(this@FaceClusteringEngine) { enforceNamedFaceExclusivityLocked() }
                removed.forEach { runCatching { File(it).delete() } }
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
                                val cx = ((rect.exactCenterX() / bmp.width.coerceAtLeast(1)) * 20f).toInt().coerceIn(0, 20)
                                val cy = ((rect.exactCenterY() / bmp.height.coerceAtLeast(1)) * 20f).toInt().coerceIn(0, 20)
                                val faceKey = "${item.id}@${cx}_${cy}"

                                val crop = cropFaceWithPadding(bmp, rect, padRatio = 0.28f) ?: continue
                                try {
                                    // Stage 1b: reject clearly unnatural bright neon plastic/toy faces even without CLIP
                                    if (hasUnnaturalNeonPlasticColors(crop)) continue

                                    val clipVec = smartSearch.encodeFaceCropEmbedding(crop)
                                    // Stage 2: zero-shot MobileCLIP Real-Human vs Action Figure/Toy/Statue/Cartoon verifier
                                    if (clipVec != null) {
                                        val ctxCrop = cropFaceWithPadding(bmp, rect, padRatio = 0.72f)
                                        val isHuman = try {
                                            smartSearch.isRealHumanFace(clipVec, ctxCrop ?: crop)
                                        } finally {
                                            if (ctxCrop != null && ctxCrop !== crop) ctxCrop.recycle()
                                        }
                                        if (!isHuman) continue
                                    }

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
                                    assignFaceToCluster(item.id, faceKey, fIdx, crop, vec, upperVec, kind, strictness, matchAccessories)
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
                val cleanupCrops = synchronized(this@FaceClusteringEngine) { enforceNamedFaceExclusivityLocked() }
                cleanupCrops.forEach { runCatching { File(it).delete() } }
                savePersistedStore()
                pushToServer()
            } finally {
                publishPeople()
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    private fun assignFaceToCluster(
        mediaId: String,
        faceKey: String,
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
        // User-named people have richer verified exemplars, so allow a gentle guided margin
        val namedFullThresh = fullThresh - 0.02f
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

        fun findBestMatchLocked(namedOnly: Boolean): Int {
            var bestIdx = -1
            var bestScore = -1f
            val activeFull = if (namedOnly) namedFullThresh else fullThresh
            for (i in clusters.indices) {
                val c = clusters[i]
                if (namedOnly && c.name.isBlank()) continue
                if (!namedOnly && c.name.isNotBlank()) continue
                if (mediaId in c.rejectedMediaIds) continue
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
                val matched = maxFull >= activeFull || (allowUpperMatch && upperSim >= upperThresh && maxFull >= maskFloor)
                val combined = max(maxFull, upperSim * 0.96f)
                if (matched && combined > bestScore) {
                    bestScore = combined
                    bestIdx = i
                }
            }
            return bestIdx
        }

        synchronized(this) {
            // If this exact face in this photo/video is already claimed by a named person, do not duplicate it
            val exactNamedOwnerIdx = clusters.indexOfFirst { it.name.isNotBlank() && faceKey in it.faceKeys }
            if (exactNamedOwnerIdx >= 0) return

            // Pass 1: Match against user-named people first so naming actively guides future grouping
            val namedIdx = findBestMatchLocked(namedOnly = true)
            val chosenIdx = if (namedIdx >= 0) {
                namedIdx
            } else {
                // Pass 2: Distinct other people in the same photo/video are still recognized as unnamed!
                findBestMatchLocked(namedOnly = false)
            }

            if (chosenIdx >= 0) {
                val existing = clusters[chosenIdx]
                val updatedMedia = if (mediaId in existing.mediaIds) existing.mediaIds else existing.mediaIds + mediaId
                val updatedKeys = if (faceKey in existing.faceKeys) existing.faceKeys else existing.faceKeys + faceKey
                val n = existing.mediaIds.size.coerceAtLeast(1).toFloat()
                val avg = FloatArray(vec.size) { k -> (existing.embedding[k] * n + vec[k]) / (n + 1f) }
                normalizeInPlace(avg)
                val maxEx = if (existing.name.isNotBlank()) 16 else 6
                val nextExemplars = existing.exemplars.ifEmpty { listOf(existing.embedding) }.toMutableList()
                if (nextExemplars.size < maxEx && nextExemplars.all { cosine(vec, it) < 0.90f }) {
                    nextExemplars.add(vec.toList())
                }
                val nextUpper = if (existing.upperEmbedding.size == upperVec.size && upperVec.isNotEmpty()) {
                    val u = FloatArray(upperVec.size) { k -> (existing.upperEmbedding[k] * n + upperVec[k]) / (n + 1f) }
                    normalizeInPlace(u)
                    u.toList()
                } else {
                    upperVec.toList()
                }
                clusters[chosenIdx] = existing.copy(
                    mediaIds = updatedMedia,
                    faceKeys = updatedKeys,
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
                if (clusters.any { it.name.isNotBlank() && faceKey in it.faceKeys }) {
                    runCatching { cropFile.delete() }
                    return@synchronized
                }
                clusters += PersonCluster(
                    id = "person_${UUID.randomUUID().toString().take(8)}",
                    name = "",
                    cropPath = cropFile.absolutePath,
                    mediaIds = listOf(mediaId),
                    faceKeys = listOf(faceKey),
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
                                faceKeys = (primary.faceKeys + secondary.faceKeys).distinct(),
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

    private fun combineExemplars(
        a: List<List<Float>>,
        b: List<List<Float>>,
        sameKind: Boolean,
        maxCount: Int = 6,
    ): List<List<Float>> {
        if (!sameKind) return a.take(maxCount)
        val out = a.take(maxCount).toMutableList()
        for (vec in b) {
            if (out.size >= maxCount) break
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
                    .filter { isPlausibleHumanFaceGeometry(it) }
                    .map { it.boundingBox }
                if (cont.isActive) cont.resume(rects)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(emptyList())
            }
    }

    /** Stage 1 real-human geometry gate using ML Kit ACCURATE landmarks and head-pose bounds. */
    private fun isPlausibleHumanFaceGeometry(face: Face): Boolean {
        val box = face.boundingBox
        if (box.width() < 36 || box.height() < 36) return false
        val aspect = box.width().toFloat() / box.height().toFloat()
        if (aspect < 0.55f || aspect > 1.65f) return false
        if (abs(face.headEulerAngleY) > 55f || abs(face.headEulerAngleZ) > 48f) return false

        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
            ?: face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
            ?: face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position

        val landmarkCount = listOfNotNull(leftEye, rightEye, nose, mouth).size
        if (landmarkCount < 3) return false

        if (leftEye != null && rightEye != null) {
            val eyeDist = abs(rightEye.x - leftEye.x)
            if (eyeDist < box.width() * 0.16f || eyeDist > box.width() * 0.72f) return false
            if (nose != null && (leftEye.y + rightEye.y) * 0.5f >= nose.y) return false
        }
        return true
    }

    /** Rejects brightly painted non-skin synthetic plastic faces (e.g., green/blue/purple action figures). */
    private fun hasUnnaturalNeonPlasticColors(crop: Bitmap): Boolean {
        val w = crop.width
        val h = crop.height
        val x0 = (w * 0.25f).toInt()
        val x1 = (w * 0.75f).toInt()
        val y0 = (h * 0.25f).toInt()
        val y1 = (h * 0.75f).toInt()
        if (x1 <= x0 || y1 <= y0) return false
        val hsv = FloatArray(3)
        var total = 0
        var neonNonSkin = 0
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                Color.colorToHSV(crop.getPixel(x, y), hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]
                total++
                val isHumanSkinHue = hue <= 55f || hue >= 330f
                if (sat >= 0.55f && value >= 0.22f && !isHumanSkinHue) {
                    neonNonSkin++
                }
                x += 4
            }
            y += 4
        }
        return total > 0 && (neonNonSkin.toFloat() / total.toFloat()) > 0.52f
    }

    private fun cropFaceWithPadding(bitmap: Bitmap, box: Rect, padRatio: Float = 0.28f): Bitmap? {
        val padW = (box.width() * padRatio).toInt()
        val padH = (box.height() * padRatio).toInt()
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

    // --- ML Duplicate Photo Detection (excludes all items currently in Trash) ---

    suspend fun scanDuplicates(knownItems: List<MediaItem>): List<DuplicateGroupUi> = withContext(Dispatchers.Default) {
        val trashedIds = HashSet<String>()
        val activeKnown = ArrayList<MediaItem>()
        val itemMap = LinkedHashMap<String, MediaItem>()
        for (it in knownItems) {
            if (!it.deletedAt.isNullOrBlank()) {
                trashedIds.add(it.id)
            } else {
                activeKnown += it
                itemMap[it.id] = it
            }
        }

        val groups = ArrayList<DuplicateGroupUi>()
        val usedIds = HashSet<String>()

        // 1. Server exact blind-index hash duplicates (server already filters deleted_at IS NULL; double-guard here)
        runCatching { api.getDuplicates().groups }.getOrDefault(emptyList()).forEach { dto ->
            val liveItems = dto.items.filter { it.deletedAt.isNullOrBlank() }
            if (liveItems.size > 1) {
                val sorted = liveItems.sortedByDescending { it.effectiveSizeBytes }
                sorted.forEach { itemMap[it.id] = it; usedIds.add(it.id) }
                groups += DuplicateGroupUi(
                    id = dto.id,
                    reason = "exact",
                    similarity = 1f,
                    items = sorted,
                )
            }
        }

        // 2. On-device MobileCLIP-S0 ML near-duplicate detection (cosine >= 0.945), strictly skipping trashed items
        val mlPairs = smartSearch.findMlDuplicatePairs(minCosine = 0.945f)
            .filter { (a, b, _) -> a !in trashedIds && b !in trashedIds }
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
                    if (id in trashedIds) return@mapNotNull null
                    val m = itemMap[id] ?: runCatching { api.getMedia(id) }.getOrNull()
                    if (m == null || !m.deletedAt.isNullOrBlank()) {
                        trashedIds.add(id)
                        null
                    } else {
                        itemMap[id] = m
                        m
                    }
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

        // 3. Perceptual dHash fallback across active non-trashed photos not yet matched
        val remaining = activeKnown.filter { !it.isVideo && it.id !in usedIds }.take(100)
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
