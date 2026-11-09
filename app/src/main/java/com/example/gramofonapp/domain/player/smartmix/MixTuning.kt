package com.example.gramofonapp.domain.player.smartmix

/**
 * Параметры бандита. Меняются только здесь — ядро не трогаем.
 * Тюнинг ведётся по данным TelemetryReader: доля exploration,
 * средняя награда, скорость реакции на дизлайк.
 */
data class MixTuning(
    val learningRate: Float = 0.3f,   // скорость якоря сессии
    val epsilon: Float = 0.2f,        // доля exploration-прыжков
    val noiseRadius: Float = 0.25f,   // локальный шум (норма, не на компонент!)
    val bufferMin: Int = 2,           // целевой буфер треков вперёд
    val topK: Int = 5,                // из скольких соседей выбираем
    val playedWindowMax: Int = 20,    // скользящее окно прослушанного
)
