package com.example.gramofonapp.domain.player.smartmix

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.gramofonapp.data.indexing.TrackEncoder
import com.example.gramofonapp.data.ml.EmbeddingModel
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.random.Random


class DefaultCandidateSource(
    private val embeddingModel: EmbeddingModel,
    private val encoder: TrackEncoder,
    private val batchSize: Int = 25,        // бюджет инференса на батч
    private val maxScanSize: Int = 2000,
    private val random: Random = Random.Default,
) : CandidateSource, CandidateIndexWriter {

    private companion object {
        const val TAG = "CandidateSource"
    }

    private data class Index(
        val tracks: Map<TrackId, Track> = emptyMap(),
        val vectors: Map<TrackId, Vec> = emptyMap(),
        val fingerprints: Map<TrackId, TrackFingerprint> = emptyMap(),
    ) {
        val ready: Boolean get() = vectors.isNotEmpty()
    }

    @Volatile
    private var index = Index()
    private val indexMutex = Mutex()

    override val isReady: Boolean get() = index.ready
    override val size: Int get() = index.vectors.size

    // ---------- CandidateSource (чтение) — без изменений ----------

    override suspend fun nearest(vector: Vec, exclude: Set<TrackId>, k: Int): List<ScoredTrack> {
        val snapshot = index
        if (!snapshot.ready) return emptyList()

        val v = VectorMath.normalize(vector)
        val pool = if (snapshot.vectors.size <= maxScanSize) snapshot.vectors.entries
        else snapshot.vectors.entries.shuffled(random).take(maxScanSize)
        val result = pool.asSequence()
            .filter { it.key !in exclude }
            .map { ScoredTrack(snapshot.tracks.getValue(it.key), VectorMath.dotProduct(v, it.value)) }
            .sortedByDescending { it.similarity }
            .take(k)
            .toList()

        result.firstOrNull()?.let {
            Log.d(TAG, "Nearest found: '${it.track.title}' (Sim: ${String.format("%.4f", it.similarity)})")
        }
        return result
    }

    override suspend fun centroid(): Vec? {
        val snapshot = index
        if (!snapshot.ready) return null
        val dim = embeddingModel.dim                     // MODEL_DIM больше не дублируется
        val sum = Vec(dim)
        snapshot.vectors.values.forEach { vec -> for (i in 0 until dim) sum[i] += vec[i] }
        return VectorMath.normalize(sum)
    }

    override fun getVector(trackId: TrackId): Vec? = index.vectors[trackId]

    // ---------- CandidateIndexWriter (запись) ----------

    override fun planFor(library: List<Track>): IndexPlan {
        val snapshot = index                             // иммутабельный снапшот — мьютекс не нужен
        val currentModel = embeddingModel.modelVersion

        val byId = library.associateBy { TrackId(it.id) }
        val desired = byId.mapValues { (_, t) ->
            TrackFingerprint(t.uri, t.lastModified, t.size, currentModel)
        }

        // modelVersion внутри отпечатка: смена модели сама делает все треки stale.
        val staleIds = desired.filterKeys { id -> snapshot.fingerprints[id] != desired[id] }.keys
        val removed = snapshot.fingerprints.keys - desired.keys
        val modelChanged = snapshot.fingerprints.values.any { it.modelVersion != currentModel }

        return IndexPlan(
            toEncode = staleIds.mapNotNull(byId::get),
            toRemove = removed,
            modelChanged = modelChanged,
        )
    }

    override suspend fun merge(fresh: List<EncodedTrack>) {
        if (fresh.isEmpty()) return
        indexMutex.withLock {
            var m = index
            // Смена модели: пространство несовместимо — сброс.
            // Ровно та же логика, что была в indexCollection, но детект по факту мержа.
            if (m.fingerprints.values.any { it.modelVersion != fresh.first().fingerprint.modelVersion }) {
                m = Index()
            }
            index = m.copy(
                tracks = m.tracks + fresh.associate { it.id to it.track },
                vectors = m.vectors + fresh.associate { it.id to it.vec },
                fingerprints = m.fingerprints + fresh.associate { it.id to it.fingerprint },
            )
        }
    }

    override suspend fun prune(ids: Set<TrackId>) {
        if (ids.isEmpty()) return
        indexMutex.withLock {
            index = index.copy(
                tracks = index.tracks - ids,
                vectors = index.vectors - ids,
                fingerprints = index.fingerprints - ids,
            )
        }
    }

    // ---------- Старый путь (откат, живёт до шага 8) ----------

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun indexCollection(tracks: List<Track>) = withContext(Dispatchers.IO) {
        val plan = planFor(tracks)

        if (plan.toEncode.isEmpty() && plan.toRemove.isEmpty() && !plan.modelChanged) {
            Log.v(TAG, "Index up to date: ${index.vectors.size} tracks.")
            return@withContext
        }

        prune(plan.toRemove)

        var encoded = 0
        var failed = 0
        for (chunk in plan.toEncode.chunked(batchSize)) {
            val tBatchStart = System.currentTimeMillis()
            val fresh = encoder.encode(chunk)
            merge(fresh)
            val batchDuration = System.currentTimeMillis() - tBatchStart
            val tracksPerSecond = if (batchDuration > 0) chunk.size * 1000f / batchDuration else 0f
            Log.d(TAG, """
                Batch processed: ${chunk.size} tracks in ${batchDuration}ms.
                Throughput: ${String.format("%.2f", tracksPerSecond)} tracks/sec.
            """.trimIndent())
            encoded += fresh.size
            failed += chunk.size - fresh.size
            yield()
        }

        Log.d(TAG, "Index updated: +$encoded, -${plan.toRemove.size}, failed=$failed, " +
                "total=${index.vectors.size}" + if (plan.modelChanged) " (model reset)" else "")
    }
}
