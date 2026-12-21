package com.example.gramofonapp.data.ml

/**
 * WordPiece-токенизатор (greedy longest-match-first), совместимый со словарём BERT/MiniLM.
 *
 * Pure Kotlin: тестируется без Robolectric и без модели.
 */
class WordPieceTokenizer(
    private val vocab: Map<String, Int>,
    private val maxLen: Int = 32,
) {

    data class EncodedInput(val ids: IntArray, val mask: IntArray)

    private val unkId = vocab[TOKEN_UNK] ?: 100
    private val clsId = vocab[TOKEN_CLS] ?: 101
    private val sepId = vocab[TOKEN_SEP] ?: 102

    fun encode(text: String): EncodedInput {
        val ids = IntArray(maxLen)
        val mask = IntArray(maxLen)

        ids[0] = clsId
        mask[0] = 1

        var i = 1
        // Тело занимает позиции 1..maxLen-2, [SEP] — максимум на позиции maxLen-1.
        outer@ for (piece in basicTokenize(text)) {
            for (id in wordPiece(piece)) {
                if (i > maxLen - 2) break@outer
                ids[i] = id
                mask[i] = 1
                i++
            }
        }
        ids[i] = sepId   // i <= maxLen-1 инвариантно после цикла
        mask[i] = 1

        return EncodedInput(ids, mask)
    }

    /** BERT basic tokenization (V1): lowercase + вырезание пунктуации. */
    private fun basicTokenize(text: String): List<String> =
        text.lowercase()
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }

    private fun wordPiece(word: String): List<Int> {
        if (word.length > MAX_WORD_CHARS) return listOf(unkId)

        val ids = mutableListOf<Int>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var found: Int? = null
            while (end > start) {
                val candidate = (if (start == 0) "" else CONTINUATION_PREFIX) +
                        word.substring(start, end)
                val id = vocab[candidate]
                if (id != null) { found = id; break }
                end--
            }
            // Ни целое слово, ни ни один префикс не в словаре — слово целиком в [UNK].
            found ?: return listOf(unkId)
            ids.add(found)
            start = end
        }
        return ids
    }

    private companion object {
        const val TOKEN_UNK = "[UNK]"
        const val TOKEN_CLS = "[CLS]"
        const val TOKEN_SEP = "[SEP]"
        const val CONTINUATION_PREFIX = "##"
        const val MAX_WORD_CHARS = 64
    }
}
