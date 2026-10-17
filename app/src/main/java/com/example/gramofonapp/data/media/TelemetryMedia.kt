package com.example.gramofonapp.data.media

import android.util.Log
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TelemetryEventEntity
import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

class TelemetryManager(
    private val playerDao: PlayerDao
) {
    private val scope = CoroutineScope(Dispatchers.IO)

    private var currentTrack: Track? = null
    private var isOrganicPlay: Boolean = true // Пока считаем всё органикой

    // Таймеры для подсчета реального времени прослушивания
    private var lastStartTimeMs: Long = 0L
    private var accumulatedPlayTimeMs: Long = 0L
    private var isPlaying: Boolean = false

    // Вызывается, когда трек переключился
    fun onTrackChanged(newTrack: Track?, isOrganic: Boolean = true) {
        // 1. Сначала сохраняем статистику по ПРЕДЫДУЩЕМУ треку
        flushCurrentTrack()

        // 2. Начинаем следить за НОВЫМ треком
        currentTrack = newTrack
        isOrganicPlay = isOrganic
        accumulatedPlayTimeMs = 0L
        lastStartTimeMs = System.currentTimeMillis()
    }

    // Вызывается, когда нажали Play или Pause
    fun onPlaybackStateChanged(playing: Boolean) {
        if (playing == isPlaying) return
        isPlaying = playing

        if (playing) {
            // Начали играть -> засекаем время
            lastStartTimeMs = System.currentTimeMillis()
        } else {
            // Поставили на паузу -> плюсуем время, которое успели прослушать
            accumulatedPlayTimeMs += (System.currentTimeMillis() - lastStartTimeMs)
        }
    }

    // Считает процент и пишет лог в базу
    private fun flushCurrentTrack() {
        val track = currentTrack ?: return

        // Если трек играл прямо перед переключением, добавляем последний отрезок времени
        if (isPlaying) {
            accumulatedPlayTimeMs += (System.currentTimeMillis() - lastStartTimeMs)
        }

        // Если трек вообще не слушали (например, просто пролистали мимо) - игнорируем
        if (accumulatedPlayTimeMs < 1000) return

        // Считаем процент (может быть > 100%, если перематывали назад, как в датасете Яндекса)
        val durationMs = track.duration.toLong().takeIf { it > 0 } ?: 1L // Защита от деления на ноль
        val ratioPct = ((accumulatedPlayTimeMs.toFloat() / durationMs) * 100).toInt()

        // Формируем JSON
        val payload = JSONObject().apply {
            put("item_id", track.id)
            put("is_organic", if (isOrganicPlay) 1 else 0)
            put("played_ratio_pct", ratioPct)
            put("duration_sec", durationMs / 1000)
            put("listen_time_sec", accumulatedPlayTimeMs / 1000)
        }.toString()

        Log.d("ML_TELEMETRY", "Saved event: $payload")

        // Пишем в Room
        scope.launch {
            playerDao.insertEvent(
                TelemetryEventEntity(
                    timestamp = System.currentTimeMillis() / 1000,
                    eventType = "listen",
                    payload = payload
                )
            )
        }
    }
}

