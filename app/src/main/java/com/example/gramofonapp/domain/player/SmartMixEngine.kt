package com.example.gramofonapp.domain.player

import android.util.Log
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

class SmartMixEngine {
    private val LEARNING_RATE = 0.3f
    private val EPSILON_EXPLORATION = 0.15f
    private val LOCAL_NOISE = 0.05f
    private val TOP_K_CANDIDATES = 5

    var isReady: Boolean = false
        private set

    // Текущая координата в латентном пространстве (Наш "Вайб")
    private val _currentVibe = MutableStateFlow(FloatArray(0))
    val currentVibe: StateFlow<FloatArray> = _currentVibe.asStateFlow()

    // Якорь глобальных вкусов
    private var globalProfile = FloatArray(0)
    val currentGlobalProfile: FloatArray
        get() = globalProfile.clone()
    // История проигранных треков, чтобы не повторяться
    private val playedTrackIds = mutableSetOf<Long>()
    private var allEmbeddings: Map<Long, FloatArray> = emptyMap()

    fun setEmbeddings(embeddings: Map<Long, FloatArray>, savedProfile: FloatArray? = null) {
        if (embeddings.isEmpty()) {
            Log.w("SmartMix", "Received empty embeddings map!")
            return
        }

        this.allEmbeddings = embeddings.mapValues { VectorMath.normalize(it.value) }

        if (savedProfile != null && savedProfile.isNotEmpty()) {
            globalProfile = VectorMath.normalize(savedProfile)
            Log.d("SmartMix", "Loaded Global Profile from DB!")
        } else {
            // Теперь считаем центроид из уже сохраненной мапы
            val firstVector = this.allEmbeddings.values.firstOrNull() ?: return
            val dim = firstVector.size
            val centroid = FloatArray(dim)
            this.allEmbeddings.values.forEach { vec ->
                for (i in 0 until dim) {
                    centroid[i] += vec[i]
                }
            }
            globalProfile = VectorMath.normalize(centroid)
            Log.d("SmartMix", "Created new Global Profile (Centroid).")
        }
        this.isReady = true
    }

    // Инициализация (когда юзер жмет Smart Mix)
    fun startMix(initialTrackId: Long?) {
        playedTrackIds.clear()
        initialTrackId?.let { playedTrackIds.add(it) }
        // Стартуем либо с выбранного трека, либо с центра масс (Глобального профиля)
        val startVector = allEmbeddings[initialTrackId] ?: globalProfile
        _currentVibe.value = startVector.clone()
        Log.d("SmartMix", "Mix started")
    }

    // Главный метод: Дай мне следующий трек
    fun getNextTrackId(): Long? {
        if (allEmbeddings.isEmpty()) return null

        val s = _currentVibe.value
        val dim = s.size
        var nextTrackId: Long? = null

        if (Random.nextFloat() < EPSILON_EXPLORATION) {
            // Истинное Серендипити: берем абсолютно случайный трек (из неигравших)
            var attempts = 0
            val keysList = allEmbeddings.keys.toList()
            while (attempts < 50) {
                val candidate = keysList.random()
                if (candidate !in playedTrackIds) {
                    nextTrackId = candidate
                    break
                }
                attempts++
            }
            Log.d("SmartMix", "SERENDIPITY JUMP! Random exploration.")
        } else {
            // EXPLOITATION: Ищем рядом с Якорем (с небольшим локальным шумом)
            val targetVibe = FloatArray(dim) { i ->
                s[i] + (Random.nextFloat() * 2 - 1f) * LOCAL_NOISE
            }
            val topK = VectorMath.findTopKNearest(
                targetVector = VectorMath.normalize(targetVibe),
                allEmbeddings = allEmbeddings,
                excludeIds = playedTrackIds,
                k = TOP_K_CANDIDATES
            )
            nextTrackId = if (topK.isNotEmpty()) topK.random() else null
        }

        if (nextTrackId != null) {
            playedTrackIds.add(nextTrackId)
        }

        return nextTrackId
    }

    // Вызывается из TelemetryManager, когда юзер скипнул или дослушал
    fun onFeedbackReceived(trackId: Long, reward: Float) {
        val e = allEmbeddings[trackId] ?: return
        val r = reward.coerceIn(-1f, 1f)

        // Обновляем Якорь сессии
        val s = _currentVibe.value
        _currentVibe.value = VectorMath.normalize(
            FloatArray(s.size) { i -> s[i] + LEARNING_RATE * r * (e[i] - s[i]) }
        )

        // Обновляем Глобальный профиль (в 2 раза медленнее)
        val g = globalProfile
        globalProfile = VectorMath.normalize(
            FloatArray(g.size) { i -> g[i] + (LEARNING_RATE / 2f) * r * (e[i] - g[i]) }
        )
        val similarity = VectorMath.dotProduct(_currentVibe.value, globalProfile)

        Log.d("SmartMix", """
            Feedback applied! Reward: $r
            Track ID: $trackId
            [ML STATE] Vibe-to-Global Similarity: ${String.format("%.4f", similarity)}
        """.trimIndent())
        Log.d("SmartMix", "Feedback applied. Reward: $r. Anchors shifted.")
    }
}