package com.example.gramofonapp.player.domain

import com.example.gramofonapp.player.model.ErrorState
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface MusicPlayer {
    val isPlaying: Flow<Boolean>
    val currentTrack: Flow<TrackInfo?>
    val playerError: StateFlow<ErrorState>
    val requireMoreTracks: SharedFlow<Unit>

    suspend fun play()
    suspend fun pause()
    suspend fun stop()
    suspend fun next()
    suspend fun previous()
    suspend fun setPlaylist(tracks: List<Track>)
    suspend fun appendTracks(tracks: List<Track>)
    suspend fun playTrack(track: Track)
    suspend fun seekTo(positionMs: Long)

    suspend fun clearError()
    fun release()
}