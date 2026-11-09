package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track
import kotlin.random.Random


class MixQuery(
    private val gateway: MixQueueGateway,
    private val agent: SmartMixAgent,
    private val candidates: CandidateSource,
    private val bufferMin: Int = 2,
    private val topK: Int = 5,
    private val random: Random = Random.Default,
) {
    // Треки, материализованные нами и ещё не начавшие играть.
    // Контракт: ВСЕ вызовы MixQuery происходят из петли актора сессии —
    // отсюда потокобезопасность без синхронизации.
    private val ownTail = ArrayDeque<Track>()
    val tail: List<Track> get() = ownTail.toList()

    suspend fun seed(track: Track): List<TrackDecision> {
        ownTail.clear()
        gateway.seed(track)
        // ФИКС: Передаем ID стартового трека в exclude,
        // чтобы он не сгенерировался вторым в буфере!
        return ensureBuffered(exclude = setOf(TrackId(track.id)))
    }

    suspend fun ensureBuffered(exclude: Set<TrackId>): List<TrackDecision> {
        if (!candidates.isReady) return emptyList()
        val decisions = mutableListOf<TrackDecision>()
        val fresh = mutableListOf<Track>()

        while (gateway.upcomingCount() + fresh.size < bufferMin) {
            val target = agent.proposeTarget()
            val freshIds = fresh.map { TrackId(it.id) }
            val ownTailIds = ownTail.map { TrackId(it.id) }

            // Ступень 1: строгий exclude — история сессии + дубли очереди
            var pool = candidates.nearest(target.vector, exclude + ownTailIds + freshIds, topK)
            // Ступень 2 (исчерпание пула): повторы разрешены, дубли очереди — нет
            if (pool.isEmpty()) {
                pool = candidates.nearest(target.vector, (ownTailIds + freshIds).toSet(), topK)
            }

            val chosen = pool.ifEmpty { null }?.random(random) ?: break

            fresh.add(chosen.track)
            decisions.add(TrackDecision(target, chosen.track))
        }

        if (fresh.isNotEmpty()) {
            gateway.enqueueTail(fresh)
            fresh.forEach { ownTail.addLast(it) }
        }

        return decisions
    }

    suspend fun replaceNext(exclude: Set<TrackId>): List<TrackDecision> {
        val oldTailIds = ownTail.map { TrackId(it.id) }
        val decisions = mutableListOf<TrackDecision>()
        val fresh = mutableListOf<Track>()

        var added = 0
        while (added < bufferMin) {
            val target = agent.proposeTarget()
            val freshIds = fresh.map { TrackId(it.id) }

            var pool = candidates.nearest(target.vector, exclude + oldTailIds + freshIds, topK)
            if (pool.isEmpty()) {
                pool = candidates.nearest(target.vector, (oldTailIds + freshIds).toSet(), topK)
            }

            val chosen = pool.ifEmpty { null }?.random(random) ?: break

            fresh.add(chosen.track)
            decisions.add(TrackDecision(target, chosen.track))
            added++
        }

        gateway.dropTail()
        if (fresh.isNotEmpty()) {
            gateway.enqueueTail(fresh)
        }

        ownTail.clear()
        fresh.forEach { ownTail.addLast(it) }

        return decisions
    }

    suspend fun dropTail() {
        gateway.dropTail()
        ownTail.clear()
    }

    /** Сессия вызывает на каждом PlaybackEvent.Started. */
    fun onTrackStarted(trackId: TrackId) {
        // Удаляем трек из хвоста, так как он начал играть
        ownTail.removeAll { it.id == trackId.value }
    }

    private fun List<Track>.ids() = this.map { it.id }
}
