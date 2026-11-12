package com.example.gramofonapp.domain.telemetry

/**
 * Агрегированная сводка по одной Smart Mix сессии.
 * Все reward-события сессии уже свернуты в статистику.
 */
data class SessionSummary(
    val sessionId: String,
    val startedAt: Long,
    val endedAt: Long,
    val trackCount: Int,
    val avgReward: Float,
    /** Доля треков с reward < 0 (скипы/дизлайки), 0.0..1.0 */
    val skipRate: Float,
) {
    val durationMs: Long get() = endedAt - startedAt
}

/** Одна точка таймлайна награды. */
data class RewardPoint(
    val timestamp: Long,
    val reward: Float,
)
