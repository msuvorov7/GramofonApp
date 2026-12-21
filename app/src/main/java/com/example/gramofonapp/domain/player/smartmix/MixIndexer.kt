package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.flow.StateFlow

/** Состояние потокового индексатора — читают UI (баннер) и телеметрия. */
sealed interface IndexerPhase {
    /** В этой сессии индексация ещё не запускалась. */
    data object Idle : IndexerPhase

    /** Принят в очередь, ждёт startDelayMs перед первым батчем. */
    data object Queued : IndexerPhase

    /** Векторов меньше minViable — старт умного микса заблокирован. */
    data class Bootstrapping(val encoded: Int, val minViable: Int) : IndexerPhase

    /** Микс доступен, индекс докачивается в фоне. */
    data class Running(val encoded: Int, val budget: Int, val failed: Int) : IndexerPhase

    /** Бюджет исчерпан или stale-библиотека кончилась. */
    data class Paused(val canExpand: Boolean) : IndexerPhase
}

/**
 * Механические ручки конвейера. minViable здесь НЕТ намеренно:
 * это продуктовая ручка «сколько векторов нужно для старта микса»,
 * она живёт в MixTuning и читается индексером и сессией из одного места.
 */
data class IndexerPolicy(
    val initialBudget: Int = 100,     // сколько треков индексируем за запуск
    val batchSize: Int = 10,          // публикация индекса + прогресс каждые N треков
    val workersIdle: Int = 4,         // декодеры, когда плеер молчит
    val workersPlaying: Int = 2,      // декодеры при активном playback (правило тишины)
    val startDelayMs: Long = 1_500,   // не накладываться на init плеера при холодном старте
)

/**
 * Write-сторона индекса. seed() не suspend: работа живёт в application scope,
 * переживает смерть ViewModel и гасится только с процессом.
 */
interface MixIndexer {
    val phase: StateFlow<IndexerPhase>

    /** Поставить библиотеку в очередь. Повторный вызов безопасен (stale-фильтр). */
    fun seed(library: List<Track>)

    /** Голод кандидатов: поднять бюджет и продолжить с курсора. */
    fun expand(extra: Int = 150)
}
