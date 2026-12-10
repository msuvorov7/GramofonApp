package com.example.gramofonapp.presentation.viewmodel

import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.vibesearch.SearchAnchor

data class PlayerUiState(
    val songs: List<Track> = emptyList(),
    val searchQuery: String = "",
    val searchAnchor: SearchAnchor? = null,
    val artists: List<String> = emptyList(),
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val isCurrentTrackLiked: Boolean = false,
    val isCurrentTrackDisliked: Boolean = false,
    val errorState: ErrorState = ErrorState.None,
    val mix: MixUiState = MixUiState.Off,
    val indexer: IndexerUiState = IndexerUiState.Off,
)

sealed interface MixUiState {
    data object Off : MixUiState
    data class Active(
        val sessionId: String,
        val upcoming: List<Track>,
        val lastRationale: String?,
    ) : MixUiState
}

/** UI-отображение IndexerPhase. Paused схлопывается в Ready — canExpand UI не нужен. */
sealed interface IndexerUiState {
    data object Off : IndexerUiState                                    // не запускался / старый путь
    data class Bootstrapping(val encoded: Int, val minViable: Int) : IndexerUiState
    data class Running(val encoded: Int, val budget: Int) : IndexerUiState
    data object Ready : IndexerUiState                                  // индексация завершена/бюджет исчерпан
}
