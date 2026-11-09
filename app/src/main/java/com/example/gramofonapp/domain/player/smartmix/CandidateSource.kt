package com.example.gramofonapp.domain.player.smartmix

import android.util.Log
import com.example.gramofonapp.data.ml.AudioEncoder
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.random.Random


class DefaultCandidateSource(
    private val audioEncoder: AudioEncoder,
    private val batchSize: Int = 25,        // бюджет инференса на батч
    private val maxScanSize: Int = 2000,
    private val random: Random = Random.Default,
) : CandidateSource {

    private companion object {
        const val TAG = "CandidateSource"
        const val MODEL_DIM = 512
    }

    /** Отпечаток источника: изменился файл или модель — вектор протух. */
    private data class Fingerprint(
        val uri: String,
        val lastModified: Long,
        val size: Long,
        val modelVersion: String,
    )

    private data class Index(
        val tracks: Map<TrackId, Track> = emptyMap(),
        val vectors: Map<TrackId, Vec> = emptyMap(),
        val fingerprints: Map<TrackId, Fingerprint> = emptyMap(),
    ) {
        val ready: Boolean get() = vectors.isNotEmpty()
    }

    private data class Encoded(val id: TrackId, val track: Track, val fp: Fingerprint, val vec: Vec)

    @Volatile
    private var index = Index()
    private val indexMutex = Mutex()

    override val isReady: Boolean get() = index.ready

    override suspend fun indexCollection(tracks: List<Track>) = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            val snapshot = index
            val currentModel = audioEncoder.modelVersion

            val byId = tracks.associateBy { TrackId(it.id) }
            val desired = byId.mapValues { (_, t) ->
                Fingerprint(t.uri, t.lastModified, t.size, currentModel)
            }

            // modelVersion внутри fingerprint: смена модели сама делает все отпечатки stale.
            val stale = desired.filterKeys { id -> snapshot.fingerprints[id] != desired[id] }
            val removed = snapshot.fingerprints.keys - desired.keys
            val modelChanged = snapshot.fingerprints.values.any { it.modelVersion != currentModel }

            if (stale.isEmpty() && removed.isEmpty() && !modelChanged) {
                Log.v(TAG, "Index up to date: ${snapshot.vectors.size} tracks.")
                return@withLock
            }

            // Мерж в существующий индекс; при смене модели пространство несовместимо — с нуля.
            var merged = if (modelChanged) Index()
            else snapshot.copy(
                tracks = snapshot.tracks - removed,
                vectors = snapshot.vectors - removed,
                fingerprints = snapshot.fingerprints - removed,
            )

            var encoded = 0
            var failed = 0
            for (chunk in stale.entries.chunked(batchSize)) {
                val fresh = chunk.mapNotNull { (id, fp) ->
                    val track = byId.getValue(id)
                    val raw = try {
                        audioEncoder.getEmbedding(track.uri)
                    } catch (e: Exception) {
                        Log.w(TAG, "Encode failed: '${track.title}'", e)
                        null
                    }
                    if (raw == null || raw.size != MODEL_DIM) {
                        failed++
                        null
                    } else Encoded(id, track, fp, VectorMath.normalize(raw))
                }
                if (fresh.isNotEmpty()) {
                    merged = merged.copy(
                        tracks = merged.tracks + fresh.associate { it.id to it.track },
                        vectors = merged.vectors + fresh.associate { it.id to it.vec },
                        fingerprints = merged.fingerprints + fresh.associate { it.id to it.fp },
                    )
                    index = merged          // публикация после каждого батча: isReady поднимается рано
                    encoded += fresh.size
                }
                yield()                     // не монополизируем поток: плеер живёт параллельно
            }

            Log.d(TAG, "Index updated: +$encoded, -${removed.size}, failed=$failed, " +
                    "total=${merged.vectors.size}" + if (modelChanged) " (model reset)" else "")
        }
    }

    override suspend fun nearest(vector: Vec, exclude: Set<TrackId>, k: Int): List<ScoredTrack> {
        val snapshot = index                                    // консистентный снимок на весь вызов
        if (!snapshot.ready) return emptyList()

        val v = VectorMath.normalize(vector)
        // аппроксимация KNN: сканируем случайное подмножество — идея лимита.
        // Побочный бонус: подвыборка сама по себе добавляет вариативность.
        val pool = if (snapshot.vectors.size <= maxScanSize) snapshot.vectors.entries
        else snapshot.vectors.entries.shuffled(random).take(maxScanSize)
        val result = pool.asSequence()
            .filter { it.key !in exclude }
            .map { ScoredTrack(snapshot.tracks.getValue(it.key), VectorMath.dotProduct(v, it.value)) }
            .sortedByDescending { it.similarity }
            .take(k)
            .toList()

        result.firstOrNull()?.let {
            Log.d("CandidateSource", "Nearest found: '${it.track.title}' (Sim: ${String.format("%.4f", it.similarity)})")
        }
        return result
    }

    override suspend fun centroid(): Vec? {
        val snapshot = index
        if (!snapshot.ready) return null
        val dim = MODEL_DIM
        val sum = Vec(dim)
        snapshot.vectors.values.forEach { vec -> for (i in 0 until dim) sum[i] += vec[i] }
        return VectorMath.normalize(sum)
    }

    override fun getVector(trackId: TrackId): Vec? = index.vectors[trackId]
}
