package com.example.gramofonapp.player.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.data.model.AudioFile
import com.example.gramofonapp.player.domain.MusicPlayer
import com.example.gramofonapp.player.domain.PlaylistManager
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch


class MusicPlayerViewModel(
    private val musicPlayer: MusicPlayer,
    private val playlistManager: PlaylistManager
) : ViewModel() {

    init {
        Log.d("PlayerViewModel", "Created/Reused")
    }

    // Экспонируем состояния
    val isPlaying: StateFlow<Boolean> = musicPlayer.isPlaying.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val currentTrack: StateFlow<TrackInfo?> = musicPlayer.currentTrack.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    fun audioToTrack(audio: AudioFile): Track {
        return Track(
            audio.id,
            audio.title,
            audio.artist,
            audio.album,
            audio.uri,
        )
    }

    fun createSongPlaylist(songId: Long) {
        viewModelScope.launch {
            playlistManager.songPlaylist(songId)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createOrderPlaylist() {
        viewModelScope.launch {
            playlistManager.loadPlaylist()
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createRandomPlaylist() {
        viewModelScope.launch {
            playlistManager.shufflePlaylist()
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createArtistPlaylist(artist: String) {
        viewModelScope.launch {
            playlistManager.artistPlaylist(artist)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun togglePlayback() {
        Log.d("MusicPlayerViewModel", musicPlayer.isPlaying.toString())
        viewModelScope.launch {
            if (!playlistManager.playlist.value.isEmpty()) {
                if (musicPlayer.isPlaying.first()) {
                    musicPlayer.pause()
                } else {
                    musicPlayer.play()
                }
            }
        }
    }

    fun next() {
        viewModelScope.launch { musicPlayer.next() }
    }

    fun previous() {
        viewModelScope.launch { musicPlayer.previous() }
    }

    fun seekTo(positionMs: Long) {
        viewModelScope.launch { musicPlayer.seekTo(positionMs) }
    }

    override fun onCleared() {
        super.onCleared()
        musicPlayer.release()
        Log.d("PlayerViewModel", "Cleared")
    }
}
