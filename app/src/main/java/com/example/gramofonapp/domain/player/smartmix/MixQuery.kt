//package com.example.gramofonapp.domain.player.smartmix
//
//import android.util.Log
//import com.example.gramofonapp.domain.models.Track
//import kotlin.random.Random
//
//
//class MixQuery(
//    private val gateway: MixQueueGateway,
//    private val agent: SmartMixAgent,
//    private val candidates: CandidateSource,
//    private val onPoolExhausted: () -> Unit,
//    private val bufferMin: Int = 2,
//    private val topK: Int = 5,
//    private val random: Random = Random.Default,
//) {
//    // Треки, материализованные нами и ещё не начавшие играть.
//    // Контракт: ВСЕ вызовы MixQuery происходят из петли актора сессии —
//    // отсюда потокобезопасность без синхронизации.
//    private val ownTail = ArrayDeque<Track>()
//    val tail: List<Track> get() = ownTail.toList()
//
//    suspend fun seed(track: Track): List<TrackDecision> {
//        ownTail.clear()
//        gateway.seed(track)
//        // ФИКС: Передаем ID стартового трека в exclude,
//        // чтобы он не сгенерировался вторым в буфере!
//        return ensureBuffered(exclude = setOf(TrackId(track.id)))
//    }
//
//    suspend fun ensureBuffered(exclude: Set<TrackId>): List<TrackDecision> {
//        if (!candidates.isReady) return emptyList()
//        val decisions = mutableListOf<TrackDecision>()
//        val fresh = mutableListOf<Track>()
//
//        while (gateway.upcomingCount() + fresh.size < bufferMin) {
//            val target = agent.proposeTarget()
//            val freshIds = fresh.map { TrackId(it.id) }
//            val ownTailIds = ownTail.map { TrackId(it.id) }
//
//            // Ступень 1: строгий exclude — история сессии + дубли очереди
//            var pool = candidates.nearest(target.vector, exclude + ownTailIds + freshIds, topK)
//            // Ступень 2 (исчерпание пула): повторы разрешены, дубли очереди — нет
//            if (pool.isEmpty()) {
//                pool = candidates.nearest(target.vector, (ownTailIds + freshIds).toSet(), topK)
//            }
//
//            val chosen = pool.ifEmpty { null }?.random(random)
//            if (chosen == null) {
//                Log.d("MixQuery", "Strict pool exhausted! Triggering expand from ensureBuffered")
//                onPoolExhausted()
//                decisions.add(TrackDecision(target, null))
//                break
//            }
//
//            fresh.add(chosen.track)
//            decisions.add(TrackDecision(target, chosen.track))
//        }
//
//        if (fresh.isNotEmpty()) {
//            gateway.enqueueTail(fresh)
//            fresh.forEach { ownTail.addLast(it) }
//        }
//
//        if (fresh.isNotEmpty()) {
//            gateway.enqueueTail(fresh)
//            fresh.forEach { ownTail.addLast(it) }
//            Log.d("MixQuery", "buffer +${fresh.size}: [${fresh.joinToString { it.title }}], " +
//                    "upcoming=${gateway.upcomingCount()}")
//        }
//
//        return decisions
//    }
//
//    suspend fun replaceNext(exclude: Set<TrackId>): List<TrackDecision> {
//        val oldTailIds = ownTail.map { TrackId(it.id) }
//        val decisions = mutableListOf<TrackDecision>()
//        val fresh = mutableListOf<Track>()
//
//        var added = 0
//        while (added < bufferMin) {
//            val target = agent.proposeTarget()
//            val freshIds = fresh.map { TrackId(it.id) }
//
//            var pool = candidates.nearest(target.vector, exclude + oldTailIds + freshIds, topK)
//            if (pool.isEmpty()) {
//                pool = candidates.nearest(target.vector, (oldTailIds + freshIds).toSet(), topK)
//            }
//
//            val chosen = pool.ifEmpty { null }?.random(random)
//            if (chosen == null) {
//                Log.d("MixQuery", "Strict pool exhausted! Triggering expand from replaceNext")
//                onPoolExhausted()
//                decisions.add(TrackDecision(target, null))
//                break
//            }
//
//            fresh.add(chosen.track)
//            decisions.add(TrackDecision(target, chosen.track))
//            added++
//        }
//
//        gateway.dropTail()
//        if (fresh.isNotEmpty()) {
//            gateway.enqueueTail(fresh)
//        }
//
//        ownTail.clear()
//        fresh.forEach { ownTail.addLast(it) }
//
//        return decisions
//    }
//
//    suspend fun dropTail() {
//        gateway.dropTail()
//        ownTail.clear()
//    }
//
//    /** Сессия вызывает на каждом PlaybackEvent.Started. */
//    fun onTrackStarted(trackId: TrackId) {
//        // Удаляем трек из хвоста, так как он начал играть
//        ownTail.removeAll { it.id == trackId.value }
//    }
//
//    private fun List<Track>.ids() = this.map { it.id }
//}


package com.example.gramofonapp.domain.player.smartmix

import android.util.Log
import com.example.gramofonapp.domain.models.Track
import kotlin.random.Random

class MixQuery(
    private val gateway: MixQueueGateway,
    private val agent: SmartMixAgent,
    private val candidates: CandidateSource,
    private val bufferMin: Int = 2,
    private val topK: Int = 5,
    private val diversityK: Int = 50,
    private val random: Random = Random.Default,
    private val onPoolExhausted: () -> Unit = {},
) {
    private companion object {
        const val TAG = "MixQuery"
    }

    // Контракт: ВСЕ вызовы MixQuery происходят из петли актора сессии —
    // отсюда потокобезопасность без синхронизации.
    private val ownTail = ArrayDeque<Track>()
    val tail: List<Track> get() = ownTail.toList()

    suspend fun seed(track: Track): List<TrackDecision> {
        ownTail.clear()
        gateway.seed(track)
        val seedId = setOf(TrackId(track.id))
        return ensureBuffered(exclude = seedId, softExclude = seedId)
    }

    suspend fun ensureBuffered(
        exclude: Set<TrackId>,
        softExclude: Set<TrackId>,
    ): List<TrackDecision> {
        if (!candidates.isReady) return emptyList()
        val decisions = mutableListOf<TrackDecision>()
        val fresh = mutableListOf<Track>()
        var signaled = false
        val tmp = gateway.upcomingCount()
        val onStarve = {
            if (!signaled) {
                signaled = true
                Log.d(TAG, "пул истончился/исчерпан -> expand (upcoming=${tmp})")
                onPoolExhausted()
            }
        }

        while (gateway.upcomingCount() + fresh.size < bufferMin) {
            val target = agent.proposeTarget()
            val chosen = selectCandidate(target, exclude, softExclude, fresh.ids(), onStarve) ?: break
            fresh.add(chosen)
            decisions.add(TrackDecision(target, chosen))
        }

        if (fresh.isNotEmpty()) {
            gateway.enqueueTail(fresh)
            fresh.forEach { ownTail.addLast(it) }
            Log.d(TAG, "buffer +${fresh.size}: " +
                    "[${fresh.joinToString { "#${it.id} '${it.title}'" }}], " +
                    "upcoming=${gateway.upcomingCount()}")
        }
        return decisions
    }

    suspend fun replaceNext(
        exclude: Set<TrackId>,
        softExclude: Set<TrackId>,
    ): List<TrackDecision> {
        val decisions = mutableListOf<TrackDecision>()
        val fresh = mutableListOf<Track>()
        var signaled = false
        val onStarve = {
            if (!signaled) {
                signaled = true
                Log.d(TAG, "пул истончился/исчерпан -> expand (replaceNext)")
                onPoolExhausted()
            }
        }

        while (fresh.size < bufferMin) {
            val target = agent.proposeTarget()
            val chosen = selectCandidate(target, exclude, softExclude, fresh.ids(), onStarve) ?: break
            fresh.add(chosen)
            decisions.add(TrackDecision(target, chosen))
        }

        gateway.dropTail()
        if (fresh.isNotEmpty()) gateway.enqueueTail(fresh)
        ownTail.clear()
        fresh.forEach { ownTail.addLast(it) }
        return decisions
    }

    suspend fun dropTail() {
        gateway.dropTail()
        ownTail.clear()
    }

    fun onTrackStarted(trackId: TrackId) {
        ownTail.removeAll { it.id == trackId.value }
    }

    /**
     * Лестница выбора кандидата. Каждая ступень логируется — по логам
     * сразу видно, до какой ступени сессия доходит.
     *
     * Ступень 1: строгая история (всё окно) + буфер. Запрашиваем
     * [diversityK] соседей — сам выбор делаем из top-[topK] (поведение
     * идентично прежнему), а размер выдачи служит датчиком толщины пула.
     * Ступень 2: исключаем только недавние (softExclude) — давние разрешены.
     * Ступень 3: исключаем только буфер — повторы всей истории разрешены.
     */
    private suspend fun selectCandidate(
        target: TargetVibe,
        sessionExclude: Set<TrackId>,
        softExclude: Set<TrackId>,
        freshIds: Set<TrackId>,
        onStarve: () -> Unit,
    ): Track? {
        val ownTailIds = ownTail.map { TrackId(it.id) }

        // --- Ступень 1: строгая ---
        val wide = candidates.nearest(
            target.vector, sessionExclude + ownTailIds + freshIds, diversityK
        )
        if (wide.isEmpty()) {
            Log.d(TAG, "stage 1 empty: весь индекс исключён")
            onStarve()                       // ранний сигнал: докачать бюджет
        } else {
            if (wide.size < topK) {
                Log.d(TAG, "stage 1 thin: pool=${wide.size} <$topK")
                onStarve()                   // пул истончился — упреждаем исчерпание
            }
            return wide.take(topK).random(random).track
        }

        // --- Ступень 2: радиус недавности ---
        val softened = candidates.nearest(
            target.vector, softExclude + ownTailIds + freshIds, topK
        )
        if (softened.isNotEmpty()) {
            val picked = softened.random(random).track
            Log.d(TAG, "stage 2: history softened (radius), picked #${picked.id}")
            return picked
        }

        // --- Ступень 3: индекс вычтен целиком — повторы разрешены ---
        val fallback = candidates.nearest(target.vector,
            (ownTailIds + freshIds) as Set<TrackId>, topK)
        if (fallback.isNotEmpty()) {
            val picked = fallback.random(random).track
            Log.d(TAG, "stage 3: index exhausted, repeats allowed, picked #${picked.id}")
            return picked
        }

        return null                          // даже буфер нечем заполнить
    }

    private fun List<Track>.ids(): Set<TrackId> = this.map { TrackId(it.id) }.toSet()
}
