package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track

/** Что нужно сделать с индексом, чтобы он соответствовал библиотеке. */
data class IndexPlan(
    val toEncode: List<Track>,       // нет в индексе или отпечаток протух
    val toRemove: Set<TrackId>,      // удалены из библиотеки
    val modelChanged: Boolean,       // модель сменилась — пространство несовместимо
)

/**
 * Write-сторона индекса. Реализация — DefaultCandidateSource,
 * потребитель — StreamingIndexer.
 *
 * Инварианты реализации:
 *  - merge/prune атомарны относительно друг друга (мьютекс внутри);
 *  - смена модели детектится в merge по отпечаткам — сброс пространства
 *    происходит в момент первого мержа новых векторов;
 *  - чтение (nearest/centroid) мьютекс не берёт: снапшот — @Volatile
 *    ссылка на иммутабельный Index.
 */
interface CandidateIndexWriter {
    fun planFor(library: List<Track>): IndexPlan
    suspend fun merge(fresh: List<EncodedTrack>)
    suspend fun prune(ids: Set<TrackId>)
}
