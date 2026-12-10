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

    /**
     * Сколько векторов нужно для старта умного микса. Единый порог:
     * читается и StreamingIndexer (фаза Bootstrapping), и сессией (гейтинг activate).
     */
    val minViable: Int = 30,

    /** Переключатель раскатки потокового индексатора. Откат = false. */
    val useStreamingIndexer: Boolean = true,


    /**
     * Радиус «свежести» для fallback'а: трек может вернуться в микс не раньше,
     * чем через столько треков после своего проигрывания.
     */
    val recentRepeatRadius: Int = 5,

    /** Ширина среза для ступени 1: заодно служит датчиком толщины пула. */
    val mixDiversityK: Int = 50,

    )
