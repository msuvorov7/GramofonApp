package com.example.gramofonapp.player.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.repository.AudioRepositoryFactory
import com.example.gramofonapp.player.domain.MusicPlayer
import com.example.gramofonapp.player.domain.PlaylistManager
import com.example.gramofonapp.player.model.ErrorState
import com.example.gramofonapp.player.model.RepositoryErrorType
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import kotlinx.coroutines.CoroutineExceptionHandler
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
    private val _songs = MutableStateFlow<List<Track>>(emptyList())
    val songs: StateFlow<List<Track>> = _songs.asStateFlow()

    private val _artists = MutableStateFlow<List<String>>(emptyList())
    val artists: StateFlow<List<String>> = _artists.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _currentSource = MutableStateFlow(AudioSource.LOCAL)
    val currentSource: StateFlow<AudioSource> = _currentSource.asStateFlow()

    private val _errorState = MutableStateFlow<ErrorState>(ErrorState.None)
    val errorState: StateFlow<ErrorState> = _errorState.asStateFlow()

    private var uiSongsToken: String? = null
    private var isUiLoading = false

    enum class PlaybackMode { SHUFFLE, ORDERED }
    private var currentMode = PlaybackMode.ORDERED

    private val exceptionHandler = CoroutineExceptionHandler { _, exception ->
        Log.e("MusicPlayerViewModel", "Unhandled exception caught by handler", exception)
        _errorState.value = ErrorState.GenericError(exception.message ?: "Неизвестная ошибка")
        isUiLoading = false
        _isLoading.value = false
    }

    init {
        loadSongs()
        setupPlayerErrorListener()
        setupPaginationListener()
        Log.d("PlayerViewModel", "Created/Reused")
    }

    fun loadSongs(isReset: Boolean = true) {
        if (isUiLoading) return
        if (!isReset && uiSongsToken == null && _songs.value.isNotEmpty()) return

        viewModelScope.launch(exceptionHandler) {
            isUiLoading = true

            if (isReset) {
                _isLoading.value = true
                _errorState.value = ErrorState.None
                uiSongsToken = null
                _songs.value = emptyList()
            }

            val result = currentRepository.getAudioFiles(token = uiSongsToken, limit = 10)
            result.fold(
                onSuccess = { pagedResult ->
                    uiSongsToken = pagedResult.nextToken
                    val currentList = _songs.value
                    _songs.value = currentList + pagedResult.items
                    _artists.value = getArtists(_songs.value)
                },
                onFailure = { e ->
                    handleRepositoryError(e)
                }
            )

            isUiLoading = false
            _isLoading.value = false
        }
    }

    private fun handleRepositoryError(e: Throwable) {
        Log.e("MusicPlayerViewModel", "Repository Error", e)
        val message = when (e) {
            is UnknownHostException, is ConnectException -> "Нет подключения к интернету"
            is HttpException -> "Ошибка сервера: ${e.code()}"
            is IOException -> "Сетевая ошибка"
            else -> e.message ?: "Неизвестная ошибка загрузки"
        }
        _errorState.value = ErrorState.RepositoryError(
            _currentSource.value,
            RepositoryErrorType.Network,
            message
        )
    }

    fun setupPlayerErrorListener() {
        viewModelScope.launch {
            musicPlayer.playerError.collect { error ->
                _errorState.value = error
            }
        }
    }

    private fun setupPaginationListener() {
        viewModelScope.launch(exceptionHandler) {
            musicPlayer.requireMoreTracks.collect {
                loadMoreTracks()
            }
        }
    }

    private suspend fun loadMoreTracks() {
        val newTracks = if (currentMode == PlaybackMode.SHUFFLE) {
            playlistManager.shufflePlaylist(currentRepository, isReset = false)
        } else {
            playlistManager.loadPlaylist(currentRepository, isReset = false)
        }

        if (newTracks.isNotEmpty()) {
            musicPlayer.appendTracks(newTracks)
        }
    }

    fun getArtists(songs: List<Track>): List<String> {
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
            switchToRemote()
            _currentSource.value = AudioSource.REMOTE
        } else {
            switchToLocal()
            _currentSource.value = AudioSource.LOCAL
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

    fun createSongPlaylist(track: Track) {
        viewModelScope.launch(exceptionHandler) {
            playlistManager.setSingleTrack(track)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value
            )
        }
    }

    fun createOrderPlaylist() {
        viewModelScope.launch(exceptionHandler) {
            currentMode = PlaybackMode.ORDERED
            playlistManager.loadPlaylist(currentRepository, isReset = true)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value
            )
        }
    }

    fun createRandomPlaylist() {
        viewModelScope.launch(exceptionHandler) {
            currentMode = PlaybackMode.SHUFFLE
            playlistManager.shufflePlaylist(currentRepository, isReset = true)
            musicPlayer.setPlaylist(
                playlistManager.playlist.value
            )
        }
    }

    fun createArtistPlaylist(artist: String) {
        viewModelScope.launch(exceptionHandler) {
            val isLocal = _currentSource.value == AudioSource.LOCAL
            playlistManager.artistPlaylist(
                currentRepository,
                artist,
                _songs.value,
                isLocal
            )
            musicPlayer.setPlaylist(
                playlistManager.playlist.value
            )
        }
    }

    fun togglePlayback() {
        viewModelScope.launch(exceptionHandler) {
            if (!playlistManager.playlist.value.isEmpty() || currentTrack.value != null) {
                if (musicPlayer.isPlaying.first()) {
                    musicPlayer.pause()
                } else {
                    musicPlayer.play()
                }
            }
        }
    }

    fun next() {
        viewModelScope.launch(exceptionHandler) { musicPlayer.next() }
    }

    fun previous() {
        viewModelScope.launch(exceptionHandler) { musicPlayer.previous() }
    }

    fun seekTo(positionMs: Long) {
        viewModelScope.launch(exceptionHandler) { musicPlayer.seekTo(positionMs) }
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
