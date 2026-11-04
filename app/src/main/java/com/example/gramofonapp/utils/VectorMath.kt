package com.example.gramofonapp.utils

import kotlin.math.sqrt

object VectorMath {
    // Косинусное сходство (от -1 до 1)
    fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        if (v1.size != v2.size) return 0f
        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f
        for (i in v1.indices) {
            dotProduct += v1[i] * v2[i]
            norm1 += v1[i] * v1[i]
            norm2 += v2[i] * v2[i]
        }
        if (norm1 == 0f || norm2 == 0f) return 0f
        return (dotProduct / (sqrt(norm1) * sqrt(norm2)))
    }

    // Быстрый Dot Product (так как вектора нормализованы)
    fun dotProduct(v1: FloatArray, v2: FloatArray): Float {
        if (v1.size != v2.size) return 0f
        var dot = 0f
        for (i in v1.indices) {
            dot += v1[i] * v2[i]
        }
        return dot
    }

    // Нормализация вектора (на случай, если мы сдвинули его фидбеком)
    fun normalize(v: FloatArray): FloatArray {
        var sum = 0f
        for (x in v) sum += x * x
        if (sum == 0f) return v
        val norm = sqrt(sum.toDouble()).toFloat()
        return FloatArray(v.size) { v[it] / norm }
    }

    // Найти ID ближайшего трека
    fun findNearestTrack(
        targetVector: FloatArray,
        allEmbeddings: Map<Long, FloatArray>,
        excludeIds: Set<Long> = emptySet()
    ): Long? {
        var bestId: Long? = null
        var maxSimilarity = -2f // Косинус всегда >= -1

        for ((id, vector) in allEmbeddings) {
            if (id in excludeIds) continue
            val sim = dotProduct(targetVector, vector)
            if (sim > maxSimilarity) {
                maxSimilarity = sim
                bestId = id
            }
        }
        return bestId
    }

    // Возвращает список из K ближайших соседей
    fun findTopKNearest(
        targetVector: FloatArray,
        allEmbeddings: Map<Long, FloatArray>,
        excludeIds: Set<Long>,
        k: Int = 5
    ): List<Long> {
        return allEmbeddings.entries
            .asSequence()
            .filter { it.key !in excludeIds }
            // Считаем сходство и сохраняем в пары (ID, Score)
            .map { it.key to dotProduct(targetVector, it.value) }
            // Сортируем по убыванию сходства
            .sortedByDescending { it.second }
            // Берем первые K элементов
            .take(k)
            .map { it.first }
            .toList()
    }
}

