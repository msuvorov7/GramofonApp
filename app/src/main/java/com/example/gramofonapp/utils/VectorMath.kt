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
}

