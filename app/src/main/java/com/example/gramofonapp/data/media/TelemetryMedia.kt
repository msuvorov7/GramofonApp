package com.example.gramofonapp.data.media

import android.util.Log
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TelemetryEventEntity
import com.example.gramofonapp.data.db.TelemetryPayload
import com.example.gramofonapp.data.db.UserProfileEntity
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.SmartMixEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TelemetryManager(
    private val playerDao: PlayerDao,
    private val smartMixEngine: SmartMixEngine
) {
    private val scope = CoroutineScope(Dispatchers.IO)

    private var currentTrack: Track? = null
    private var isOrganicPlay: Boolean = true // Пока считаем всё органикой

    // Таймеры для подсчета реального времени прослушивания
    private var lastStartTimeMs: Long = 0L
    private var accumulatedPlayTimeMs: Long = 0L
    private var isPlaying: Boolean = false

    init {
        // Фоновая очистка базы при каждом холодном старте приложения
        scope.launch {
            try {
                // Оставляем только 1 000 самых свежих записей
                val deletedCount = playerDao.deleteExcessEvents(keepCount = 1000)

                // Опционально: можно добавить удаление по времени (старше 30 дней)
                // val thirtyDaysAgo = (System.currentTimeMillis() / 1000) - (30 * 24 * 60 * 60)
                // val deletedTime = playerDao.deleteOldEvents(thirtyDaysAgo)

                if (deletedCount > 0) {
                    Log.d("ML_TELEMETRY", "Database cleanup: removed $deletedCount old events.")
                }
            } catch (e: Exception) {
                Log.e("ML_TELEMETRY", "Cleanup failed", e)
            }
        }
    }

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

        val reward = when {
            ratioPct < 15 -> -1.0f  // Скипнул почти сразу -> Штраф! Отталкиваемся от этого звучания.
            ratioPct > 80 -> 1.0f   // Дослушал до конца -> Награда! Притягиваемся к этому звучанию.
            else -> 0.0f            // Послушал половину и переключил -> Нейтрально.
        }

        if (!isOrganicPlay) {
            smartMixEngine.onFeedbackReceived(track.id, reward)

            val updatedProfile = smartMixEngine.currentGlobalProfile
            scope.launch {
                playerDao.saveUserProfile(
                    UserProfileEntity(
                        id = 1,
                        globalProfile = updatedProfile,
                        lastUpdated = System.currentTimeMillis()
                    )
                )
            }
        }

        // Формируем JSON
        val payloadObj = TelemetryPayload(
            playedRatioPct = ratioPct,
            durationSec = durationMs / 1000,
            listenTimeSec = accumulatedPlayTimeMs / 1000
        )

        Log.d("ML_TELEMETRY", "Saved event: $payloadObj")

        // Пишем в Room
        scope.launch {
            playerDao.insertEvent(
                TelemetryEventEntity(
                    timestamp = System.currentTimeMillis() / 1000,
                    eventType = "listen",
                    itemId = track.id,
                    isOrganic = isOrganicPlay,
                    payload = payloadObj
                )
            )
        }
    }
}

