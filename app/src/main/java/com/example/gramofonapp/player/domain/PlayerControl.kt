package com.example.gramofonapp.player.domain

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
}

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val uri: String
)

data class TrackInfo(
    val title: String,
    val artist: String
)
