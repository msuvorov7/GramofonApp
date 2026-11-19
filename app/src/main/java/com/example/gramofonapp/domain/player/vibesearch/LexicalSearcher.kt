package com.example.gramofonapp.domain.player.vibesearch

import com.example.gramofonapp.domain.models.Track

/**
 * Лексический поиск: точные/частичные совпадения по метаданным.
 * Pure Kotlin, stateless — O(n) на вызов, для ~2k треков это <1мс,
 * поэтому вызывается на каждый символ ввода БЕЗ debounce.
 * Порог применения — зона Engine (Фаза 1), searcher возвращает все совпадения.
 */
interface LexicalSearcher {
    fun search(query: String, tracks: List<Track>): List<SearchHit>
}

class DefaultLexicalSearcher : LexicalSearcher {

    override fun search(query: String, tracks: List<Track>): List<SearchHit> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val qTokens = q.split(' ')

        return tracks.mapNotNull { track -> scoreTrack(track, q, qTokens) }
            .sortedByDescending { it.score }   // стабильная сортировка: ties сохраняют порядок библиотеки
    }

    private fun scoreTrack(track: Track, q: String, qTokens: List<String>): SearchHit? {
        var best: SearchHit? = null

        fun consider(field: String?, weight: Float, origin: SearchOrigin) {
            if (field.isNullOrEmpty()) return
            val f = normalize(field)
            if (f.isEmpty()) return

            val base = when {
                f == q -> 1.0f
                f.startsWith(q) -> 0.9f
                f.split(' ').any { it.startsWith(q) } -> 0.8f   // начало слова: "dark" → "Darkside"
                qTokens.all { it in f.split(' ') } -> 0.7f      // все слова присутствуют
                f.contains(q) -> 0.5f                            // подстрока
                else -> return
            }
            val score = base * weight
            if (best == null || score > best!!.score) {
                best = SearchHit(track, score, origin)
            }
        }

        consider(track.title, WEIGHT_TITLE, SearchOrigin.LEXICAL_TITLE)
        consider(track.artist, WEIGHT_ARTIST, SearchOrigin.LEXICAL_ARTIST)
        consider(track.album, WEIGHT_ALBUM, SearchOrigin.LEXICAL_ALBUM)
        return best
    }

    private fun normalize(s: String) =
        s.lowercase().trim().replace(WHITESPACE, " ")

    private companion object {
        val WHITESPACE = Regex("\\s+")
        const val WEIGHT_TITLE = 1.0f
        const val WEIGHT_ARTIST = 0.95f
        const val WEIGHT_ALBUM = 0.85f
    }
}
