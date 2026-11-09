package com.example.gramofonapp.domain.player.smartmix

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.gramofonapp.data.media.PcmDecoder
import com.example.gramofonapp.data.ml.EmbeddingModel
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.random.Random
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.joinAll


class DefaultCandidateSource(
    private val embeddingModel: EmbeddingModel,
    private val pcmDecoder: PcmDecoder,
    private val batchSize: Int = 25,        // бюджет инференса на батч
    private val maxScanSize: Int = 2000,
    private val random: Random = Random.Default,
) : CandidateSource {

    private companion object {
        const val TAG = "CandidateSource"
        const val MODEL_DIM = 512
        const val DECODERS = 4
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

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun indexCollection(tracks: List<Track>) = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            val snapshot = index
            val currentModel = embeddingModel.modelVersion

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
                val fresh = mutableListOf<Encoded>()
                val tBatchStart = System.currentTimeMillis()

                coroutineScope {
                    val pcmChannel = Channel<Pair<TrackId, FloatArray?>>(capacity = DECODERS)

                    // ПОТРЕБИТЕЛЬ — строго один: Interpreter не потокобезопасен.
                    val inferenceJob = launch(Dispatchers.Default) {
                        for ((id, pcm) in pcmChannel) {
                            if (pcm == null) { failed++; continue }
                            val raw = try { embeddingModel.getEmbedding(pcm) }
                            catch (e: Exception) { Log.w(TAG, "Encode failed: $id", e); null }
                            if (raw == null || raw.size != MODEL_DIM) { failed++; continue }
                            fresh += Encoded(id, byId.getValue(id), stale.getValue(id), VectorMath.normalize(raw))
                        }
                    }

                    // ПРОИЗВОДИТЕЛИ — N независимых декодеров, round-robin по индексу.
                    val decoderJobs = List(DECODERS) { worker ->
                        launch(Dispatchers.IO) {
                            chunk.forEachIndexed { i, (id, _) ->
                                if (i % DECODERS != worker) return@forEachIndexed
                                val track = byId.getValue(id)
                                val pcm = try { pcmDecoder.extractAudioFeatures(track.uri) }
                                catch (e: Exception) { Log.w(TAG, "Decode failed: '${track.title}'", e); null }
                                pcmChannel.send(id to pcm)
                            }
                        }
                    }

                    // Декодеры закончились -> close() -> потребитель доразбирает буфер.
                    decoderJobs.joinAll()
                    pcmChannel.close()
                    inferenceJob.join()
                }

                val tBatchEnd = System.currentTimeMillis()
                val batchDuration = tBatchEnd - tBatchStart
                val tracksPerSecond = if (batchDuration > 0) (chunk.size * 1000f / batchDuration) else 0f

                Log.d(TAG, """
                    Batch processed: ${chunk.size} tracks in ${batchDuration}ms.
                    Throughput: ${String.format("%.2f", tracksPerSecond)} tracks/sec.
                """.trimIndent())

                if (fresh.isNotEmpty()) {
                    merged = merged.copy(
                        tracks = merged.tracks + fresh.associate { it.id to it.track },
                        vectors = merged.vectors + fresh.associate { it.id to it.vec },
                        fingerprints = merged.fingerprints + fresh.associate { it.id to it.fp },
                    )
                    index = merged
                    encoded += fresh.size
                }
                yield()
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
