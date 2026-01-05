package com.example.gramofonapp.player.domain

import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.flow.Flow

interface MusicPlayer {
    val isPlaying: Flow<Boolean>
    val currentTrack: Flow<TrackInfo?>

    suspend fun play()
    suspend fun pause()
    suspend fun stop()
    suspend fun next()
    suspend fun previous()
    suspend fun setPlaylist(tracks: List<Track>)
    suspend fun playTrack(track: Track)
    suspend fun seekTo(positionMs: Long)
    fun release()
}