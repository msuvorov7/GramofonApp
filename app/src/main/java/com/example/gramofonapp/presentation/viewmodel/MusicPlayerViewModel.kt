package com.example.gramofonapp.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TrackStateEntity
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.player.MusicPlayer
import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


class MusicPlayerViewModel(
    private val musicPlayer: MusicPlayer,
    private val audioRepository: AudioRepository,
    private val playerDao: PlayerDao,
) : ViewModel() {

    private val _songs = MutableStateFlow<List<Track>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isCurrentTrackLiked = MutableStateFlow(false)
    val isCurrentTrackLiked: StateFlow<Boolean> = _isCurrentTrackLiked.asStateFlow()

    // Проверяем статус при переключении трека
    fun checkLikeStatus(trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = playerDao.getTrackState(trackId)
            _isCurrentTrackLiked.value = state?.isLiked == true
        }
    }

    fun toggleLike(trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentState = playerDao.getTrackState(trackId)
            val newStatus = !(currentState?.isLiked ?: false)

            // Сохраняем в базу (upsert обновит или создаст новую запись)
            playerDao.upsertTrackState(
                TrackStateEntity(
                    trackId = trackId,
                    isLiked = newStatus,
                    playCount = currentState?.playCount ?: 0
                )
            )
            _isCurrentTrackLiked.value = newStatus
        }
    }

    val filteredSongs: StateFlow<List<Track>> = combine(_songs, _searchQuery) { songList, query ->
        if (query.isBlank()) {
            songList
        } else {
            songList.filter {
                it.title.contains(query, ignoreCase = true) ||
                        it.artist.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    private val _artists = MutableStateFlow<List<String>>(emptyList())
    val artists: StateFlow<List<String>> = _artists.asStateFlow()

    private val _errorState = MutableStateFlow<ErrorState>(ErrorState.None)
    val errorState: StateFlow<ErrorState> = _errorState.asStateFlow()

    // Глобальный перехватчик ошибок корутин
    private val exceptionHandler = CoroutineExceptionHandler { _, exception ->
        Log.e("MusicPlayerViewModel", "Unhandled exception", exception)
        _errorState.value = ErrorState.GenericError(exception.message ?: "Неизвестная ошибка")
    }

    init {
        setupPlayerErrorListener()
    }

    fun loadSongs() {
        viewModelScope.launch(exceptionHandler) {
            _errorState.value = ErrorState.None

            audioRepository.getAudioFiles().fold(
                onSuccess = { tracks ->
                    _songs.value = tracks
                    _artists.value = getArtists(tracks)
                },
                onFailure = { e ->
                    Log.e("MusicPlayerViewModel", "Local DB Error", e)
                    _errorState.value = ErrorState.GenericError("Ошибка чтения файлов: ${e.message}")
                }
            )
        }
    }

    fun setupPlayerErrorListener() {
        viewModelScope.launch {
            musicPlayer.playerError.collect { error ->
                _errorState.value = error
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    private fun getArtists(songs: List<Track>): List<String> {
        return songs.map { it.artist.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    // Экспонируем состояния
    val isPlaying: StateFlow<Boolean> = musicPlayer.isPlaying.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val currentTrack: StateFlow<Track?> = musicPlayer.currentTrack.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    fun createSongPlaylist(track: Track) {
        viewModelScope.launch(exceptionHandler) {
            val currentList = filteredSongs.value
            val startIndex = currentList.indexOf(track).takeIf { it >= 0 } ?: 0
            // Берем трек и всё, что под ним в списке, чтобы кнопка Next работала логично
            val queue = currentList.subList(startIndex, currentList.size)
            musicPlayer.setPlaylist(queue)
        }
    }

    fun createRandomPlaylist() {
        viewModelScope.launch(exceptionHandler) {
            val shuffled = _songs.value.shuffled()
            musicPlayer.setPlaylist(shuffled)
        }
    }

    fun togglePlayback() {
        viewModelScope.launch(exceptionHandler) {
            if (currentTrack.value != null) {
                if (musicPlayer.isPlaying.first()) musicPlayer.pause() else musicPlayer.play()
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
    fun getPosition(): Long = musicPlayer.getPosition()
    fun getDuration(): Long = musicPlayer.getDuration()


    override fun onCleared() {
        super.onCleared()
        musicPlayer.release()
    }
}
