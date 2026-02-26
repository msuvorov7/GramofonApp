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
import com.example.gramofonapp.player.model.ErrorState
import com.example.gramofonapp.player.model.RepositoryErrorType
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.UnknownHostException
import java.net.ConnectException
import retrofit2.HttpException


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

    private val _errorState = MutableStateFlow<ErrorState>(ErrorState.None)
    val errorState: StateFlow<ErrorState> = _errorState.asStateFlow()

    init {
        loadSongs()
        setupPlayerErrorListener()
        Log.d("PlayerViewModel", "Created/Reused")
    }

    fun loadSongs() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorState.value = ErrorState.None

            try {
                val songsList = currentRepository.getAudioFiles()
                _songs.value = songsList
                _artists.value = getArtists(songsList)
            } catch (e: UnknownHostException) {
                _errorState.value = ErrorState.RepositoryError(
                    _currentSource.value,
                    RepositoryErrorType.Network,
                    "UnknownHostException"
                )
                e.message?.let { Log.d("PlayerViewModel", it) }
            } catch (e: ConnectException) {
                _errorState.value = ErrorState.RepositoryError(
                    _currentSource.value,
                    RepositoryErrorType.Network,
                    "ConnectException"
                )
            } catch (e: HttpException) {
                val code = e.code()
                _errorState.value = ErrorState.RepositoryError(
                    _currentSource.value,
                    RepositoryErrorType.Network,
                    "HTTP-error: $code"
                )
            } catch (e: IOException) {
                _errorState.value = ErrorState.RepositoryError(
                    _currentSource.value,
                    RepositoryErrorType.Network,
                    "IOException"
                )
            } catch (e: Exception) {
                _errorState.value = ErrorState.GenericError(e.message ?: "Unknown error")
            }

            _isLoading.value = false
        }
    }

    fun setupPlayerErrorListener() {
        viewModelScope.launch {
            musicPlayer.playerError.collect { error ->
                _errorState.value = error
            }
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
        _songs.value = emptyList()
        _artists.value = emptyList()

        if (_currentSource.value == AudioSource.LOCAL) {
            try {
                switchToRemote()
                _currentSource.value = AudioSource.REMOTE
            } catch (e: Exception) {
                Log.d("MusicPlayerViewModel", "Error in switchToRemote: $e")
                _errorState.value = ErrorState.GenericError("Error in switchToRemote")
            }
        } else {
            try {
                switchToLocal()
                _currentSource.value = AudioSource.LOCAL
            } catch (e: Exception) {
                Log.d("MusicPlayerViewModel", "Error in switchToLocal: $e")
                _errorState.value = ErrorState.GenericError("Error in switchToLocal")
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

    suspend fun clearError() {
        _errorState.value = ErrorState.None
        musicPlayer.clearError()
    }

    override fun onCleared() {
        super.onCleared()
        musicPlayer.release()
        Log.d("PlayerViewModel", "Cleared")
    }
}
