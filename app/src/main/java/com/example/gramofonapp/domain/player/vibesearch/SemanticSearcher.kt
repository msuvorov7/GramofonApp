package com.example.gramofonapp.domain.player.vibesearch

/**
 * Семантический поиск: текст → вектор → KNN по CandidateSource.
 * Реализация применяет порог уверенности (0.15) внутри и нормализует вектор.
 */
interface SemanticSearcher {

    /**
     * @return SemanticResult, или null если семантика недоступна
     * (encoder не загрузился, CandidateSource не готов, сбой инференса).
     * Пустой список hits = модель «не узнала» запрос (после порога) — это НЕ сбой.
     */
    suspend fun search(query: String, k: Int): SemanticResult?
}
