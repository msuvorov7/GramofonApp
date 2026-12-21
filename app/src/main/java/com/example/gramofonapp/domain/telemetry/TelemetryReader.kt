package com.example.gramofonapp.domain.telemetry

import kotlinx.coroutines.flow.Flow

/**
 * Read-side контракта телеметрии (read-only, только для debug-инструментов).
 * Пишет только [TelemetrySink], читает только [TelemetryReader] — CQRS-разделение.
 */
interface TelemetryReader {
    fun observeLastSessions(limit: Int): Flow<List<SessionSummary>>
    fun observeRewardTimeline(sessionId: String): Flow<List<RewardPoint>>
}
