package com.example.gramofonapp.domain.player.vibesearch

/**
 * Контракт текстового кодировщика на границе domain/data.
 * Осознанно возвращает FloatArray, а не Vec из smartmix:
 * домен поиска не должен тянуть зависимости от домена микса.
 * Вектор нормализуется в месте использования (SemanticSearcher),
 * как это уже делает CandidateSource.nearest.
 */
interface TextEmbedder: AutoCloseable {

    /**
     * @return нормализованный НЕ гарантируется — сырой выход модели, либо null:
     * пустой запрос / модель не загрузилась / сбой инференса.
     * Приостанавливается: тяжёлая работа выполняется вне вызывающего потока.
     */
    suspend fun embed(text: String): FloatArray?
}
