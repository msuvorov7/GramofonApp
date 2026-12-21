package com.example.gramofonapp.domain.player.vibesearch

import android.util.Log
import com.example.gramofonapp.domain.player.smartmix.CandidateSource

/**
 * Семантика: текст → LiteRT-эмбеддинг → KNN по CandidateSource.
 * Порог уверенности применён здесь (контракт: emptyList = «не узнала»,
 * null = недоступна), движок остаётся в Partial в обоих случаях.
 *
 * Нормализация запроса не нужна: CandidateSource.nearest нормализует сам.
 */
class DefaultSemanticSearcher(
    private val embedder: TextEmbedder,
    private val candidates: CandidateSource,
    private val minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
) : SemanticSearcher {

    override suspend fun search(query: String, k: Int): SemanticResult? {
        if (!candidates.isReady) {
            Log.d(TAG, "CandidateSource not ready, semantic skipped")
            return null
        }

        val embedding = embedder.embed(query)
            ?: return null.also { Log.w(TAG, "Embedding failed for '${query.take(32)}'") }

        val scored = candidates.nearest(embedding, exclude = emptySet(), k = k)

        val top = scored.firstOrNull()?.similarity
        if (top == null || top < minConfidence) {
            // Модель «не узнала» запрос — это валидный ответ, не сбой.
            Log.d(TAG, "Top similarity ${top ?: 0f} < $minConfidence → not recognized")
            return SemanticResult(emptyList(), embedding)
        }

        return SemanticResult(
            hits = scored.map { SearchHit(it.track, it.similarity, SearchOrigin.SEMANTIC) },
            embedding = embedding,
        )
    }

    private companion object {
        const val TAG = "SemanticSearcher"
        const val DEFAULT_MIN_CONFIDENCE = 0.15f
    }
}
