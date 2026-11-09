package com.example.gramofonapp.presentation.viewmodel

import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track

data class PlayerUiState(
    val songs: List<Track> = emptyList(),
    val searchQuery: String = "",
    val artists: List<String> = emptyList(),
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val isCurrentTrackLiked: Boolean = false,
    val isCurrentTrackDisliked: Boolean = false,
    val errorState: ErrorState = ErrorState.None,
    val mix: MixUiState = MixUiState.Off,
)

sealed interface MixUiState {
    data object Off : MixUiState
    data class Active(
        val sessionId: String,
        val upcoming: List<Track>,
        val lastRationale: String?,
    ) : MixUiState
}