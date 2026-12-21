package com.example.gramofonapp.data.thumbnails

import android.os.SystemClock
import android.util.Log
import com.example.gramofonapp.data.indexing.ProcessingQueue
import com.example.gramofonapp.domain.thumbnails.AlbumInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lane миниатюр: очередь альбомов + экстрактор.
 * burst() обрабатывает задачи, пока не исчерпан временной бюджет;
 * одна задача может превысить бюджет (проверка после каждой) — это ок.
 * Отказ одной задачи не прерывает lane (изоляция отказов).
 */
class ThumbnailLane(
    private val extractor: ThumbnailExtractor,
    private val clock: () -> Long = SystemClock::elapsedRealtime, // инжект для тестов
) {
    private companion object {
        const val TAG = "ThumbnailLane"
    }
    private val _cacheRevision = MutableStateFlow(0)
    val cacheRevision: StateFlow<Int> = _cacheRevision.asStateFlow()
    private val queue = ProcessingQueue<AlbumInfo>()

    val pending: Int get() = queue.pending

    fun enqueue(albums: List<AlbumInfo>) = queue.enqueue(albums)

    /** Обработать задачи в пределах бюджета. Возвращает число обработанных. */
    suspend fun burst(budgetMs: Long): Int {
        var processed = 0
        val start = clock()
        while (true) {
            val album = queue.poll() ?: break
            try {
                extractor.extract(album) // внутри сам ловит Throwable → Failed
            } catch (t: Throwable) {
                Log.w(TAG, "extract escaped: album=${album.albumId}", t)
            }
            processed++
            if (clock() - start >= budgetMs) break
        }
        if (processed > 0) {
            _cacheRevision.value++
            Log.i(TAG, "burst: $processed альбомов за ${clock() - start}мс, осталось=${queue.pending}")
        }
        return processed
    }
}
