package com.example.gramofonapp.data.telemetry

import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.domain.telemetry.RewardPoint
import com.example.gramofonapp.domain.telemetry.SessionSummary
import com.example.gramofonapp.domain.telemetry.TelemetryReader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map


class RoomTelemetryReader(
    private val dao: PlayerDao,
) : TelemetryReader {

    override fun observeLastSessions(limit: Int): Flow<List<SessionSummary>> =
        dao.observeSessionSummaries(limit).map { rows ->
            rows.map {
                SessionSummary(
                    sessionId = it.sessionId,
                    startedAt = it.startedAt,
                    endedAt = it.endedAt,
                    trackCount = it.trackCount,
                    avgReward = it.avgReward,
                    skipRate = it.skipRate,
                )
            }
        }

    override fun observeRewardTimeline(sessionId: String): Flow<List<RewardPoint>> =
        dao.observeRewardTimeline(sessionId).map { rows ->
            rows.map { RewardPoint(timestamp = it.timestamp, reward = it.reward) }
        }
}
