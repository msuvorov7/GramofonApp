package com.example.gramofonapp.player.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first


class PlaylistManager(
    private val player: MusicPlayer
) {
    // Пробрасываем состояния плеера
    val isPlaying: Flow<Boolean> = player.isPlaying
    val currentTrack: Flow<TrackInfo?> = player.currentTrack

    // Внутренняя очередь треков
    private var playlist: List<Track> = emptyList()

    // Основные операции
    suspend fun playTrack(track: Track) {
        player.playTrack(track)
    }

    suspend fun createRandomPlaylist(tracks: List<Track>) {
        val shuffled = tracks.shuffled()
        player.setPlaylist(shuffled)
    }

    suspend fun createArtistPlaylist(tracks: List<Track>, artist: String) {
        val filtered = tracks
            .filter { it.artist == artist }
            .sortedBy { it.title }
        player.setPlaylist(filtered)
    }

    suspend fun togglePlayback() {
        if (player.isPlaying.first()) {
            player.pause()
        } else {
            player.play()
        }
    }

    suspend fun next() {
        player.next()
    }

    suspend fun previous() {
        player.previous()
    }

    suspend fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
    }
}
