package com.example.gramofonapp.data.indexing

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.gramofonapp.data.media.PcmDecoder
import com.example.gramofonapp.data.ml.EmbeddingModel
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.smartmix.EncodedTrack
import com.example.gramofonapp.domain.player.smartmix.TrackFingerprint
import com.example.gramofonapp.domain.player.smartmix.TrackId
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Конвейер кодирования батча: N декодеров -> Channel -> 1 инференс.
 * Состояние только локальное — потокобезопасен, можно звать из любой корутины.
 * Инвариант EmbeddingModel (один потребитель) обеспечивается архитектурой:
 * инференс живёт ровно в одной корутине.
 */
class TrackEncoder(
    private val pcmDecoder: PcmDecoder,
    private val embeddingModel: EmbeddingModel,
) {
    private companion object {
        const val TAG = "TrackEncoder"
        const val DEFAULT_WORKERS = 4
        const val CHANNEL_CAPACITY = 4   // PCM в буфере: ~2 МБ * capacity, backpressure на декодеры
    }

    /** Кодирует батч. Треки, не давшие PCM или вектор не той размерности, тихо выпадают. */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun encode(chunk: List<Track>, workers: Int = DEFAULT_WORKERS): List<EncodedTrack> =
        coroutineScope {
            require(workers >= 1) { "workers must be >= 1" }
            val byId = chunk.associateBy { TrackId(it.id) }
            val pcmChannel = Channel<Pair<TrackId, FloatArray?>>(capacity = CHANNEL_CAPACITY)

            val fresh = mutableListOf<EncodedTrack>()

            // ПОТРЕБИТЕЛЬ — строго один: Interpreter не потокобезопасен.
            val inferenceJob = launch(Dispatchers.Default) {
                for ((id, pcm) in pcmChannel) {
                    if (pcm == null) continue                       // декодер не смог — уже залогировано
                    val raw = try {
                        embeddingModel.getEmbedding(pcm)
                    } catch (e: Exception) {
                        Log.w(TAG, "Encode failed: $id", e)
                        null
                    }
                    if (raw == null || raw.size != embeddingModel.dim) continue
                    val track = byId.getValue(id)
                    fresh += EncodedTrack(
                        id = id,
                        track = track,
                        fingerprint = TrackFingerprint(
                            uri = track.uri,
                            lastModified = track.lastModified,
                            size = track.size,
                            modelVersion = embeddingModel.modelVersion,
                        ),
                        vec = VectorMath.normalize(raw),
                    )
                }
            }

            // ПРОИЗВОДИТЕЛИ — round-robin по индексу.
            val decoderJobs = List(workers) { worker ->
                launch(Dispatchers.IO) {
                    chunk.forEachIndexed { i, track ->
                        if (i % workers != worker) return@forEachIndexed
                        val pcm = try {
                            pcmDecoder.extractAudioFeatures(track.uri)
                        } catch (e: Exception) {
                            Log.w(TAG, "Decode failed: '${track.title}'", e)
                            null
                        }
                        pcmChannel.send(TrackId(track.id) to pcm)
                    }
                }
            }

            // Декодеры закончились -> close() -> потребитель доразбирает буфер.
            decoderJobs.joinAll()
            pcmChannel.close()
            inferenceJob.join()
            fresh
        }
}
