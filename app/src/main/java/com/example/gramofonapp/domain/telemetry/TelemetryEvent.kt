package com.example.gramofonapp.domain.telemetry

import com.example.gramofonapp.domain.player.smartmix.PlaybackEvent
import com.example.gramofonapp.domain.player.smartmix.Reward
import com.example.gramofonapp.domain.player.smartmix.TargetVibe
import com.example.gramofonapp.domain.player.smartmix.TrackId


sealed interface TelemetryEvent

/** События внутри жизненного цикла сессии Smart Mix. */
sealed interface SessionTelemetry : TelemetryEvent {
    val sessionId: String
}

data class RewardObserved(
    override val sessionId: String,
    val event: PlaybackEvent,        // событие-первоисточник (Skipped, Completed, ...)
    val reward: Reward,
    val rationale: String?,          // rationale последнего Decision — почему это играет
) : SessionTelemetry

data class Decision(
    override val sessionId: String,
    val target: TargetVibe,          // куда агент наводился
    val chosenTrackId: TrackId?,     // null = кандидатов не нашлось (исчерпание)
    val isExploration: Boolean,
) : SessionTelemetry

data class QueueInvalidated(
    override val sessionId: String,
    val reason: String,
    val replacedCount: Int,
) : SessionTelemetry

data class SessionLifecycle(
    override val sessionId: String,
    val phase: SessionPhase,
) : SessionTelemetry

enum class SessionPhase { ACTIVE, IDLE, ERROR }

/** События вне сессий — пассивная listen-история всей коллекции (шаг 5). */
data class ListenObserved(
    val event: PlaybackEvent,
) : TelemetryEvent
