package com.example.gramofonapp.domain.player

import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface MusicPlayer {
    val isPlaying: Flow<Boolean>
    val currentTrack: Flow<Track?>
    val playerError: StateFlow<ErrorState>
    fun connect()
    suspend fun play()
    suspend fun pause()
    suspend fun stop()
    suspend fun next()
    suspend fun previous()
    suspend fun setPlaylist(tracks: List<Track>, isSmartMix: Boolean)
    suspend fun seekTo(positionMs: Long)
    suspend fun appendTrack(track: Track)
    suspend fun replaceNextTrack(track: Track)
    suspend fun clearError()
    fun getPosition(): Long
    fun getDuration(): Long
    fun release()

}