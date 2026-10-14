package com.example.gramofonapp.presentation.viewmodel

import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track

data class PlayerUiState(
    val songs: List<Track> = emptyList(),
    val searchQuery: String = "",
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isCurrentTrackLiked: Boolean = false,
    val errorState: ErrorState = ErrorState.None
)