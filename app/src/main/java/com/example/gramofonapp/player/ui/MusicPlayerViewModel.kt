package com.example.gramofonapp.player.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.gramofonapp.data.model.AudioFile
import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.repository.AudioRepositoryFactory
import com.example.gramofonapp.player.domain.MusicPlayer
import com.example.gramofonapp.player.domain.PlaylistManager
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch


enum class AudioSource {
    LOCAL, REMOTE
}

@UnstableApi
class MusicPlayerViewModel(
    private val musicPlayer: MusicPlayer,
    private val playlistManager: PlaylistManager,
    private val audioRepositoryFactory: AudioRepositoryFactory
) : ViewModel() {

    var currentRepository: AudioRepository = audioRepositoryFactory.createLocalRepository()
    private val _songs = MutableStateFlow<List<AudioFile>>(emptyList())
    val songs: StateFlow<List<AudioFile>> = _songs.asStateFlow()

    private val _artists = MutableStateFlow<List<String>>(emptyList())
    val artists: StateFlow<List<String>> = _artists.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _currentSource = MutableStateFlow(AudioSource.LOCAL)
    val currentSource: StateFlow<AudioSource> = _currentSource.asStateFlow()

    init {
        loadSongs()
        Log.d("PlayerViewModel", "Created/Reused")
    }

    fun loadSongs() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val songsList = currentRepository.getAudioFiles()
                _songs.value = songsList
                _artists.value = getArtists(songsList)
            } catch (e: Exception) {
                // Обработка ошибки (можно добавить _errorState)
                Log.d("AudioViewModel", "Error with load songs: $e")
            }
            _isLoading.value = false
        }
    }

    fun getArtists(songs: List<AudioFile>): List<String> {
        return songs
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    fun switchRepo() {
        if (_currentSource.value == AudioSource.LOCAL) {
            try {
                switchToRemote()
                _currentSource.value = AudioSource.REMOTE
            } catch (e: Exception) {
                Log.d("MusicPlayerViewModel", "Error in switchToRemote: $e")
            }
        } else {
            try {
                switchToLocal()
                _currentSource.value = AudioSource.LOCAL
            } catch (e: Exception) {
                Log.d("MusicPlayerViewModel", "Error in switchToLocal: $e")
            }
        }
    }

    fun switchToLocal() {
        currentRepository = audioRepositoryFactory.createLocalRepository()
        _currentSource.value = AudioSource.LOCAL
        loadSongs()
    }

    fun switchToRemote() {
        currentRepository = audioRepositoryFactory.createRemoteRepository()
        _currentSource.value = AudioSource.REMOTE
        loadSongs()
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
            playlistManager.songPlaylist(currentRepository, songId)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createOrderPlaylist() {
        viewModelScope.launch {
            playlistManager.loadPlaylist(currentRepository)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createRandomPlaylist() {
        viewModelScope.launch {
            playlistManager.shufflePlaylist(currentRepository)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value.map { audio -> audioToTrack(audio)}
            )
        }
    }

    fun createArtistPlaylist(artist: String) {
        viewModelScope.launch {
            playlistManager.artistPlaylist(currentRepository, artist)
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
