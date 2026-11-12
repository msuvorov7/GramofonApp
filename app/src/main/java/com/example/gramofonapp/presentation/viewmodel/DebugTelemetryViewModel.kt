package com.example.gramofonapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.domain.telemetry.RewardPoint
import com.example.gramofonapp.domain.telemetry.SessionSummary
import com.example.gramofonapp.domain.telemetry.TelemetryReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SessionDetail(
    val summary: SessionSummary,
    val timeline: List<RewardPoint>,
)

data class DebugTelemetryUiState(
    val sessions: List<SessionSummary> = emptyList(),
    /** != null => экран деталей; null => список сессий */
    val detail: SessionDetail? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DebugTelemetryViewModel(
    private val telemetryReader: TelemetryReader,
) : ViewModel() {

    private val selectedSessionId = MutableStateFlow<String?>(null)

    private val sessions = telemetryReader.observeLastSessions(limit = 20)

    private val detail: Flow<SessionDetail?> =
        combine(sessions, selectedSessionId) { list, id ->
            id?.let { selected -> list.firstOrNull { it.sessionId == selected } }
        }.flatMapLatest { summary ->
            if (summary == null) {
                flowOf(null)
            } else {
                telemetryReader.observeRewardTimeline(summary.sessionId)
                    .map { points -> SessionDetail(summary, points) }
            }
        }

    val uiState: StateFlow<DebugTelemetryUiState> = combine(
        sessions, detail, selectedSessionId,
    ) { sessions, detail, _ ->
        DebugTelemetryUiState(sessions = sessions, detail = detail)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DebugTelemetryUiState(),
    )

    fun onSessionClicked(sessionId: String) {
        selectedSessionId.value = sessionId
    }

    fun onBack() {
        selectedSessionId.value = null
    }
}
