package com.example.gramofonapp.data.thumbnails

import com.example.gramofonapp.data.indexing.PumpDriver
import kotlinx.coroutines.yield

/**
 * Чередование по приоритетам (единая концепция, без режимов):
 * каждый цикл — буст миниатюр в пределах бюджета, затем один embedding-батч.
 * Когда embedding'и кончились — дренирует остаток миниатюр и выходит.
 */
class ThumbnailInterleaveDriver(
    private val lane: ThumbnailLane,
    private val burstBudgetMs: Long = 200,
) : PumpDriver {

    override suspend fun drive(step: suspend () -> Boolean) {
        while (true) {
            lane.burst(burstBudgetMs)     // «5 альбомов» — в терминах времени
            val embedded = step()         // «1 эмбеддинг» — один батч индексера
            if (!embedded) {
                if (lane.pending == 0) break
                yield()                   // эмбеддингов нет — дожимаем миниатюры
            }
        }
    }
}
