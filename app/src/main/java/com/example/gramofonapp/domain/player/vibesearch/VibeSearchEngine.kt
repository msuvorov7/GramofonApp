package com.example.gramofonapp.domain.player.vibesearch

import android.util.Log
import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/**
 * Оркестратор гибридного поиска. Владелец состояния поиска — единственный,
 * кто его пишет. ViewModel только форвардит ввод и читает [state].
 *
 * Модель владения: экземпляр движка создается вместе с ViewModel
 * (Koin-определение VM), корутина — в viewModelScope. Нет движка без VM — нет утечек.
 *
 * Таймлайн запроса:
 *   ввод → лексика мгновенно (каждый символ, без debounce)
 *        → delay(debounceMs) — новый ввод отменяет всё через collectLatest
 *        → семантика → Fusion → Fused
 *
 * semantic == null (Фаза 1): движок честно отрабатывает lexical-only —
 * это и есть поведение старого пути до TFLite-этапа.
 */
class VibeSearchEngine(
    private val lexical: LexicalSearcher,
    private val semantic: SemanticSearcher? = null,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
) {

    private val queries = MutableStateFlow("")
    private val library = MutableStateFlow<List<Track>>(emptyList())

    /** Вызывается на каждый символ из UI. Дешево: StateFlow + later lexical search <1мс. */
    fun onQueryChanged(query: String) {
        queries.value = query
    }

    /** VM пушит библиотеку после загрузки/обновления. */
    fun onLibraryUpdated(tracks: List<Track>) {
        library.value = tracks
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<VibeSearchState> = combine(queries, library, ::SearchInput)
        .map { it.copy(query = normalize(it.query)) }   // ключ дедупликации: «dark  » ≡ «dark»
        .distinctUntilChanged()
        .transformLatest { input ->
            if (input.query.isEmpty()) {
                emit(VibeSearchState.Idle)
                return@transformLatest
            }

            // 1. Лексика — мгновенно, каждый «тик» ввода
            val lexicalHits = lexical.search(input.query, input.tracks)
            emit(VibeSearchState.Partial(input.query, lexicalHits))

            // 2. Debounce — только дорогая часть; новый ввод отменяет всё ниже (transformLatest)
            val searcher = semantic ?: return@transformLatest
            delay(debounceMs)

            val result = searcher.search(input.query, SEMANTIC_K) ?: return@transformLatest
            if (result.hits.isEmpty()) return@transformLatest   // «не узнала» — остаёмся в Partial

            // 3. Полный ответ: «собирается на глазах» вторым эмитом
            emit(VibeSearchState.Fused(
                query = input.query,
                hits = fuse(lexicalHits, result.hits),
                anchor = SearchAnchor(result.embedding, input.query),
            ))
        }

    /** V1-фьюжн: лексика первой (внутренний ранг сохранен), семантика следом, лексика побеждает дубли.
     *  RRF — отдельным коммитом с тестами. */
    private fun fuse(lexicalHits: List<SearchHit>, semanticHits: List<SearchHit>): List<SearchHit> {
        val seen = HashSet<Long>(lexicalHits.size + semanticHits.size)
        return (lexicalHits + semanticHits).filter { seen.add(it.track.id) }
    }

    private data class SearchInput(val query: String, val tracks: List<Track>)

    private fun normalize(q: String) = q.trim().replace(WHITESPACE, " ")

    private companion object {
        val WHITESPACE = Regex("\\s+")
        const val TAG = "VibeSearchEngine"
        const val DEFAULT_DEBOUNCE_MS = 400L
        const val SEMANTIC_K = 20
    }
}
