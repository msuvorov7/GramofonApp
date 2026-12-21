package com.example.gramofonapp.data.indexing

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.smartmix.CandidateIndexWriter
import com.example.gramofonapp.domain.player.smartmix.IndexerPhase
import com.example.gramofonapp.domain.player.smartmix.IndexerPolicy
import com.example.gramofonapp.domain.player.smartmix.MixIndexer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

/**
 * Потоковый индексатор: за запуск кодирует случайную выборку библиотеки
 * (initialBudget), публикует батчами в CandidateIndexWriter и докачивает
 * остаток по требованию (expand — сигнал голода кандидатов из MixQuery).
 *
 * Диспетчеры не инжектятся намеренно: тяжёлая работа живёт в TrackEncoder
 * (свои IO/Default), этот класс только оркестрирует в application scope.
 */
class StreamingIndexer(
    private val writer: CandidateIndexWriter,
    private val encoder: TrackEncoder,
    private val isPlaying: StateFlow<Boolean>,
    private val currentTrack: Flow<Track?>,
    private val scope: CoroutineScope,          // application scope: переживает ViewModel
    private val policy: IndexerPolicy,
    private val minViable: Int,                 // из MixTuning — общий с сессией порог
    private val pumpDriver: PumpDriver = PumpDriver { step -> while (step()) yield() },
) : MixIndexer {

    private companion object {
        const val TAG = "StreamingIndexer"
    }

    private val _phase = MutableStateFlow<IndexerPhase>(IndexerPhase.Idle)
    override val phase: StateFlow<IndexerPhase> = _phase.asStateFlow()

    private val queue = IndexQueue()
    private val pumpMutex = Mutex()             // эксклюзивность pump-цикла

    // Счётчики сессии. Трогаются только из pump под pumpMutex.
    private var encodedTotal = 0
    private var failedTotal = 0
    @Volatile private var effectiveMinViable = minViable

    private var seedRequestedAt = 0L
    private var ttfmLogged = false

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun seed(library: List<Track>) {
        seedRequestedAt = android.os.SystemClock.elapsedRealtime()

        if (_phase.value is IndexerPhase.Idle) {
            // Синхронно, до launch: баннер гаснет немедленно, а не через delay с
            _phase.value = IndexerPhase.Queued
        }
        scope.launch {
            delay(policy.startDelayMs)          // в app-scope: смерть ViewModel не мешает

            val plan = writer.planFor(library)
            effectiveMinViable = minOf(minViable, library.size)
            writer.prune(plan.toRemove)         // сироты чистим сразу, дёшево

            if (plan.toEncode.isEmpty()) {
                Log.d(TAG, "seed: нечего кодировать (removed=${plan.toRemove.size})")
//                if (_phase.value !is IndexerPhase.Idle) launchPump()  // довести фазу до Paused
                launchPump()
                return@launch
            }

            val playing = currentTrack.first()  // null до подключения контроллера — ок
            queue.refill(plan.toEncode, playing, policy.initialBudget)
            Log.d(TAG, "seed: ${plan.toEncode.size} в очередь, playing-first=${playing?.title}, " +
                    "budget=${queue.currentBudget}")
            launchPump()
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun expand(extra: Int) {
        // ПРОТОКОЛ: бюджет повышается синхронно и только потом запускается pump.
        // Работающий pump пересчитывает nextBatch под мьютексом на каждой итерации
        // и сам увидит новый бюджет. Обратный порядок = потерянное пробуждение.
        if (!queue.expand(extra)) {
            Log.d(TAG, "expand: stale-библиотека исчерпана — дальше повторный круг в сессии")
            return
        }
        Log.d(TAG, "expand: budget -> ${queue.currentBudget}")
        launchPump()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun launchPump() {
        // Лишние запуски безопасны: pumpMutex сериализует, а пустой проход
        // просто завершит фазу корректным Paused.
        scope.launch { pump() }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun pump() = pumpMutex.withLock {
        val t0 = android.os.SystemClock.elapsedRealtime()

        pumpDriver.drive { step() }

        _phase.value = IndexerPhase.Paused(canExpand = !queue.isExhausted)
        Log.d(TAG, "paused: encoded=$encodedTotal, failed=$failedTotal, " +
                "canExpand=${!queue.isExhausted}, wall=${android.os.SystemClock.elapsedRealtime() - t0}ms")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun step(): Boolean {
        // Бутстрап-гарантия: до minViable идём вне бюджета.
        // Бюджет — ручка разнообразия, а не право фичи на существование.
        val bootstrapping = encodedTotal < effectiveMinViable
        val batch = queue.nextBatch(policy.batchSize, ignoreBudget = bootstrapping)
        if (batch.isEmpty()) return false

        updatePhase()   // Queued -> Bootstrapping: только когда есть реальная работа

        val workers = if (isPlaying.value) policy.workersPlaying else policy.workersIdle
        val fresh = encoder.encode(batch, workers)
        writer.merge(fresh)
        encodedTotal += fresh.size
        failedTotal += batch.size - fresh.size
        updatePhase()
        Log.d(TAG, "batch: +${fresh.size}, failed=${batch.size - fresh.size}, " +
                "encoded=$encodedTotal, budget=${queue.currentBudget}, workers=$workers")
        return true
    }

//    @RequiresApi(Build.VERSION_CODES.Q)
//    private suspend fun pump() = pumpMutex.withLock {
//        val t0 = android.os.SystemClock.elapsedRealtime()
//
//        while (true) {
//            // Бутстрап-гарантия: до minViable идём вне бюджета.
//            // Бюджет — ручка разнообразия, а не право фичи на существование.
//            val bootstrapping = encodedTotal < effectiveMinViable
//            val batch = queue.nextBatch(policy.batchSize, ignoreBudget = bootstrapping)
//            if (batch.isEmpty()) break
//
//            updatePhase()   // Queued -> Bootstrapping: только когда есть реальная работа
//
//            val workers = if (isPlaying.value) policy.workersPlaying else policy.workersIdle
//            val fresh = encoder.encode(batch, workers)
//            writer.merge(fresh)
//            encodedTotal += fresh.size
//            failedTotal += batch.size - fresh.size
//            updatePhase()
//            Log.d(TAG, "batch: +${fresh.size}, failed=${batch.size - fresh.size}, " +
//                    "encoded=$encodedTotal, budget=${queue.currentBudget}, workers=$workers")
//            yield()
//        }
//
//        _phase.value = IndexerPhase.Paused(canExpand = !queue.isExhausted)
//        Log.d(TAG, "paused: encoded=$encodedTotal, failed=$failedTotal, " +
//                "canExpand=${!queue.isExhausted}, wall=${android.os.SystemClock.elapsedRealtime() - t0}ms")
//    }




    private fun updatePhase() {
        _phase.value = if (encodedTotal < effectiveMinViable)
            IndexerPhase.Bootstrapping(encodedTotal, effectiveMinViable)
        else
            IndexerPhase.Running(encodedTotal, queue.currentBudget, failedTotal)

        if (!ttfmLogged && encodedTotal >= effectiveMinViable) {
            ttfmLogged = true
            val ttfm = android.os.SystemClock.elapsedRealtime() - seedRequestedAt
            Log.d(TAG, "TTFM: ${ttfm}ms (encoded=$encodedTotal/$effectiveMinViable)")
        }
    }
}
