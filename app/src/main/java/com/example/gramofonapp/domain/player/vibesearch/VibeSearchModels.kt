package com.example.gramofonapp.domain.player.vibesearch

import com.example.gramofonapp.domain.models.Track

/** Откуда взялся кандидат — основа «интерпретации» выдачи в UI. */
enum class SearchOrigin {
    LEXICAL_TITLE,
    LEXICAL_ARTIST,
    LEXICAL_ALBUM,
    SEMANTIC,
}

/**
 * Кандидат с оценкой и происхождением.
 * score — не абсолютная величина: для лексики это [0..1] по эвристике,
 * для семантики — косинус. Сравнивать cross-origin можно только в Fusion.
 */
data class SearchHit(
    val track: Track,
    val score: Float,
    val origin: SearchOrigin,
)

/** Результат семантического поиска. embedding — для Concept B: якорь будущей волны. */
class SemanticResult(
    val hits: List<SearchHit>,
    val embedding: FloatArray,
)

/** Якорь для SmartMixSession от поискового запроса. label — сырой текст запроса. */
class SearchAnchor(val embedding: FloatArray, val label: String)

/** Состояние поиска — то, что UI читает как «ответ собирается на глазах». */
sealed interface VibeSearchState {
    data object Idle : VibeSearchState

    /** Лексика готова (или семантика недоступна/не уверена). Финальное состояние для lexical-only. */
    data class Partial(val query: String, val hits: List<SearchHit>) : VibeSearchState

    /** Полный ответ: лексика + семантика слиты. anchor — готовый сид для волны (Фаза 3). */
    data class Fused(
        val query: String,
        val hits: List<SearchHit>,
        val anchor: SearchAnchor?,
    ) : VibeSearchState

    /** Резерв: encoder/index упал. hits — то, что успела дать лексика. */
    data class Degraded(val query: String, val hits: List<SearchHit>, val reason: String) : VibeSearchState
}
