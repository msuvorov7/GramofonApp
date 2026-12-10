package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.CompletableDeferred

// 1. Type Aliases и Value Classes для строгой типизации
typealias Vec = FloatArray

@JvmInline
value class TrackId(val value: Long)

@JvmInline
value class Reward(val value: Float) {
    val isNegative get() = value < 0f
}

// 2. Единый словарь событий плеера (То, что генерирует Gateway)
sealed interface PlaybackEvent {
    val trackId: TrackId

    data class Started(override val trackId: TrackId) : PlaybackEvent
    data class Skipped(override val trackId: TrackId, val listenedFraction: Float) : PlaybackEvent
    data class Completed(override val trackId: TrackId) : PlaybackEvent
    data class Liked(override val trackId: TrackId) : PlaybackEvent
    data class Disliked(override val trackId: TrackId) : PlaybackEvent
    data class Progress(override val trackId: TrackId, val positionMs: Long) : PlaybackEvent
    data class Failed(override val trackId: TrackId, val cause: Throwable) : PlaybackEvent
}

// 3. Доменные модели для Агента и Среды
class AgentSnapshot(
    val preferenceVector: Vec,
    val modelVersion: String,
    val savedAt: Long
)

data class TargetVibe(
    val vector: Vec,
    val isExploration: Boolean,
    val rationale: String // Для объяснения юзеру: "Исследуем новое" или "Похоже на ваш вкус"
)

data class ScoredTrack(val track: Track, val similarity: Float)

// 4. Состояние Микса (То, что уходит в UI)
sealed interface MixState {
    object Idle : MixState

    data class Active(
        val sessionId: String,
        val upcoming: List<Track>,
        val lastRationale: String? // Для отображения в SmartMixBanner
    ) : MixState
}

// 5. Внутренние сообщения для Актора (Mailbox)
sealed interface MixMsg {
    data class Player(val event: PlaybackEvent) : MixMsg
    data class Feedback(val event: PlaybackEvent) : MixMsg
    data class Shutdown(val ack: CompletableDeferred<Unit>) : MixMsg
}

// 6. Индексация

/** Отпечаток источника: изменился файл или модель — вектор протух. */
data class TrackFingerprint(
    val uri: String,
    val lastModified: Long,
    val size: Long,
    val modelVersion: String,
)

/** Готовая единица индекса: результат кодирования одного трека. */
data class EncodedTrack(
    val id: TrackId,
    val track: Track,
    val fingerprint: TrackFingerprint,
    val vec: Vec,
)
