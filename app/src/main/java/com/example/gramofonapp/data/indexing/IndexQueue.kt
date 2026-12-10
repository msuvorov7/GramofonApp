package com.example.gramofonapp.data.indexing

import com.example.gramofonapp.domain.models.Track
import kotlin.random.Random

/**
 * Очередь потоковой индексации: перемешанная stale-библиотека, курсор,
 * бюджет. Все методы синхронизированы — очередь мутирует из разных
 * корутин (pump-цикл, seed, actor сессии через expand).
 *
 * Инвариант разнообразия: бюджет ограничивает, СКОЛЬКО случайной библиотеки
 * берём за запуск; expand() его поднимает, когда кандидаты в миксе кончаются.
 */
class IndexQueue(private val random: Random = Random.Default) {

    private var master: List<Track> = emptyList()
    private var cursor = 0

    @Volatile private var budget = 0

    /** Вся stale-библиотека взята — expand бессилен, дальше только повторный круг. */
    val isExhausted: Boolean get() = synchronized(this) { cursor >= master.size }

    val currentBudget: Int get() = synchronized(this) { budget }

    /**
     * Пересобрать очередь. Вызывается и на старте, и при re-seed посреди сессии:
     * план строится заново по факту индекса (уже закодированное в него не входит),
     * поэтому сброс курсора безопасен. Уже поднятый бюджет сохраняется —
     * расширение было demand-driven, сбрасывать его при смене библиотеки неверно.
     */
    fun refill(stale: List<Track>, first: Track?, initialBudget: Int) = synchronized(this) {
        val ordered = if (first != null)
            listOf(first) + stale.filter { it.id != first.id }.shuffled(random)
        else stale.shuffled(random)
        master = ordered
        cursor = 0
        budget = maxOf(budget, initialBudget).coerceAtMost(ordered.size)
    }

    /**
     * Поднять бюджет. false — библиотека исчерпана, дальше только повторный круг.
     * Вызывается ДО запуска pump — это часть протокола от lost wakeup (см. StreamingIndexer).
     */
    fun expand(extra: Int): Boolean = synchronized(this) {
        if (cursor >= master.size) return false
        budget = (budget + extra).coerceAtMost(master.size)
        cursor < budget
    }

    /**
     * Следующий батч в пределах бюджета. Пустой список — бюджет исчерпан или очередь пуста.
     * @param ignoreBudget Если true, игнорируем бюджет (нужно для бутстрапа до minViable).
     * */
    fun nextBatch(maxSize: Int, ignoreBudget: Boolean = false): List<Track> = synchronized(this) {
        val limit = if (ignoreBudget) master.size else budget
        if (cursor >= limit) return emptyList()
        val end = minOf(cursor + maxSize, limit, master.size)
        master.subList(cursor, end).toList().also { cursor = end }
    }
}
