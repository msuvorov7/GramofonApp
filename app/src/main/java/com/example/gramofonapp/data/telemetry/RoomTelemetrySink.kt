package com.example.gramofonapp.data.telemetry

import android.os.SystemClock
import android.util.Log
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TelemetryEventEntity
import com.example.gramofonapp.data.db.TelemetryPayload
import com.example.gramofonapp.domain.player.smartmix.PlaybackEvent
import com.example.gramofonapp.domain.telemetry.Decision
import com.example.gramofonapp.domain.telemetry.ListenObserved
import com.example.gramofonapp.domain.telemetry.QueueInvalidated
import com.example.gramofonapp.domain.telemetry.RewardObserved
import com.example.gramofonapp.domain.telemetry.SessionLifecycle
import com.example.gramofonapp.domain.telemetry.TelemetryEvent
import com.example.gramofonapp.domain.telemetry.TelemetrySink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull


sealed interface SinkMsg {
    data class Ev(val event: TelemetryEvent) : SinkMsg
    data class Flush(val ack: CompletableDeferred<Unit>) : SinkMsg
}

class RoomTelemetrySink(
    private val dao: PlayerDao,
    scope: CoroutineScope,                    // @ApplicationScope
) : TelemetrySink {

    private val channel = Channel<SinkMsg>(512, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        scope.launch {
            while (isActive) {
                val batch = mutableListOf<TelemetryEvent>()
                val acks = mutableListOf<CompletableDeferred<Unit>>()

                // 1) Первое сообщение ждём бесконечно — холостых итераций нет
                when (val first = channel.receive()) {
                    is SinkMsg.Ev -> batch += first.event
                    is SinkMsg.Flush -> { first.ack.complete(Unit); continue }  // пустой flush — без транзакции
                }

                // 2) Добираем батч под явным монотонным дедлайном
                var flushRequested = false
                val deadline = SystemClock.elapsedRealtime() + FLUSH_WINDOW_MS
                while (batch.size < MAX_BATCH && !flushRequested) {
                    val timeLeft = deadline - SystemClock.elapsedRealtime()
                    if (timeLeft <= 0) break
                    try {
                        when (val m = withTimeout(timeLeft) { channel.receive() }) {
                            is SinkMsg.Ev -> batch += m.event
                            is SinkMsg.Flush -> { acks += m.ack; flushRequested = true }  // flush прерывает сбор
                        }
                    } catch (_: TimeoutCancellationException) {
                        break                    // дедлайн вышел — пишем накопленное
                    }
                }

                // 3) Пишем только непустое; ошибку БД не глотаем молча
                if (batch.isNotEmpty()) {
                    runCatching { dao.insertEvents(batch.map { it.toEntity() }) }
                        .onFailure { Log.w(TAG, "Telemetry batch lost (${batch.size} events)", it) }
                }
                acks.forEach { it.complete(Unit) }   // все ждущие разбужены, батч записан (или осознанно потерян)
            }
        }
    }

    override fun log(event: TelemetryEvent) { channel.trySend(SinkMsg.Ev(event)) }

    override suspend fun flush() {
        repeat(FLUSH_RETRIES) {
            val ack = CompletableDeferred<Unit>()
            channel.trySend(SinkMsg.Flush(ack))       // при DROP_OLDEST доставка Flush гарантирована
            if (withTimeoutOrNull(FLUSH_ACK_TIMEOUT) { ack.await() } != null) return
        }
        Log.w(TAG, "flush(): no confirmation after $FLUSH_RETRIES attempts")
    }

    companion object {
        private const val TAG = "RoomTelemetrySink"
        private const val MAX_BATCH = 50
        private const val FLUSH_WINDOW_MS = 500L
        private const val FLUSH_ACK_TIMEOUT = 700L
        private const val FLUSH_RETRIES = 2
    }
}

private fun TelemetryEvent.toEntity(): TelemetryEventEntity = when (this) {
    is RewardObserved -> TelemetryEventEntity(
        timestamp = now(), sessionId = sessionId,
        eventType = "reward",
        itemId = this.event.trackIdOrNull ?: 0L,
        isOrganic = true,
        reward = reward.value.takeIf { it != 0f },
        payload = TelemetryPayload(
            listenedFraction = (this.event as? PlaybackEvent.Skipped)?.listenedFraction,
            rationale = rationale,
        ),
    )
    is Decision -> TelemetryEventEntity(
        timestamp = now(), sessionId = sessionId,
        eventType = "decision",
        itemId = (chosenTrackId ?: 0L) as Long,
        isOrganic = true,
        reward = null,
        payload = TelemetryPayload(rationale = target.rationale, isExploration = isExploration),
    )
    is QueueInvalidated -> TelemetryEventEntity(
        timestamp = now(), sessionId = sessionId,
        eventType = "queue_invalidated", itemId = 0L, isOrganic = true, reward = null,
        payload = TelemetryPayload(rationale = reason, replacedCount = replacedCount),
    )
    is SessionLifecycle -> TelemetryEventEntity(
        timestamp = now(), sessionId = sessionId,
        eventType = "session_${phase.name.lowercase()}", itemId = 0L, isOrganic = true,
        reward = null, payload = TelemetryPayload(),
    )
    is ListenObserved -> TelemetryEventEntity(
        timestamp = now(), sessionId = null,
        eventType = "listen",
        itemId = this.event.trackIdOrNull ?: 0L,
        isOrganic = true, reward = null, payload = TelemetryPayload(),
    )
}

private val PlaybackEvent.trackIdOrNull: Long? get() = when (this) {
    is PlaybackEvent.Started -> trackId.value
    is PlaybackEvent.Skipped -> trackId.value
    is PlaybackEvent.Completed -> trackId.value
    is PlaybackEvent.Liked -> trackId.value
    is PlaybackEvent.Disliked -> trackId.value
    is PlaybackEvent.Progress -> trackId.value
    is PlaybackEvent.Failed -> trackId.value
}

private fun now() = System.currentTimeMillis()
