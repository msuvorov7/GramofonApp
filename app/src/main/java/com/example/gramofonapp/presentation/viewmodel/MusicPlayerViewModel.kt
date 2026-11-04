package com.example.gramofonapp.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TrackStateEntity
import com.example.gramofonapp.data.ml.AudioEncoder
import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.MusicPlayer
import com.example.gramofonapp.domain.player.SmartMixEngine
import com.example.gramofonapp.domain.repository.AudioRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.sqrt


class MusicPlayerViewModel(
    private val musicPlayer: MusicPlayer,
    private val audioRepository: AudioRepository,
    private val playerDao: PlayerDao,
    private val smartMixEngine: SmartMixEngine,
    private val audioEncoder: AudioEncoder,
) : ViewModel() {

    private val _songs = MutableStateFlow<List<Track>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    private val _isCurrentTrackLiked = MutableStateFlow(false)
    private val _artists = MutableStateFlow<List<String>>(emptyList())
    private val _errorState = MutableStateFlow<ErrorState>(ErrorState.None)

    private var isSmartMixActive = false

    private val filteredSongs = combine(_songs, _searchQuery) { songList, query ->
        if (query.isBlank()) {
            songList
        } else {
            songList.filter {
                it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
            }
        }
    }

    val uiState: StateFlow<PlayerUiState> = combine(
        filteredSongs,
        _searchQuery,
        musicPlayer.currentTrack,
        musicPlayer.isPlaying,
        _isCurrentTrackLiked,
        _errorState
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        PlayerUiState(
            songs = flows[0] as List<Track>,
            searchQuery = flows[1] as String,
            currentTrack = flows[2] as Track?,
            isPlaying = flows[3] as Boolean,
            isCurrentTrackLiked = flows[4] as Boolean,
            errorState = flows[5] as ErrorState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerUiState() // Дефолтное состояние при старте
    )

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

    // Глобальный перехватчик ошибок корутин
    private val exceptionHandler = CoroutineExceptionHandler { _, exception ->
        Log.e("MusicPlayerViewModel", "Unhandled exception", exception)
        _errorState.value = ErrorState.GenericError(exception.message ?: "Неизвестная ошибка")
    }

    init {
        setupPlayerErrorListener()
        musicPlayer.connect()

        viewModelScope.launch {
            musicPlayer.currentTrack.collect { track ->
                if (track != null && isSmartMixActive) {
                    // Как только трек переключился, просим Агента сгенерировать ЕЩЕ ОДИН трек
                    // на основе обновленного вектора и закидываем его в конец ExoPlayer
                    val nextId = smartMixEngine.getNextTrackId()
                    _songs.value.find { it.id == nextId }?.let { nextTrack ->
                        musicPlayer.appendTrack(nextTrack)
                        Log.d("SmartMix", "Appended new track to infinity queue: ${nextTrack.title}")
                    }
                }
            }
        }
    }

    fun loadSongs() {
        Log.d("ML", "Started load tracks!")
        viewModelScope.launch(exceptionHandler) {
            _errorState.value = ErrorState.None

            audioRepository.getAudioFiles().fold(
                onSuccess = { tracks ->
                    _songs.value = tracks
                    _artists.value = getArtists(tracks)
                    viewModelScope.launch(Dispatchers.IO) {
                        val embeddingsMap = mutableMapOf<Long, FloatArray>()
                        tracks.take(50).forEach { track ->
                            val vector = audioEncoder.getEmbedding(track.uri)
                            if (vector != null) {
                                embeddingsMap[track.id] = vector
                            }
                        }
                        val userProfile = playerDao.getUserProfile()
                        smartMixEngine.setEmbeddings(embeddingsMap, userProfile?.globalProfile)
                        Log.d("ML", "Successfully indexed ${embeddingsMap.size} tracks!")
                    }
                },
                onFailure = { e ->
                    Log.e("MusicPlayerViewModel", "Local DB Error", e)
                    _errorState.value = ErrorState.GenericError("Ошибка чтения файлов: ${e.message}")
                }
            )
        }
    }

    fun startSmartMix() {
        Log.d("SmartMixDebug", "1. Button clicked!") // <--- ЛОГ 1

        viewModelScope.launch(exceptionHandler) {
            if (!smartMixEngine.isReady) {
                Log.d("SmartMixDebug", "2. Engine not ready!") // <--- ЛОГ 2
                _errorState.value = ErrorState.GenericError("Нейросеть еще анализирует треки...")
                return@launch
            }

            val allTracks = uiState.value.songs
            if (allTracks.isEmpty()) {
                Log.d("SmartMixDebug", "3. Tracks list is empty!") // <--- ЛОГ 3
                return@launch
            }

            isSmartMixActive = true

            val startTrack = allTracks.random()
            Log.d("SmartMixDebug", "4. Start track selected: ${startTrack.title}") // <--- ЛОГ 4

            smartMixEngine.startMix(startTrack.id)

            val mixQueue = mutableListOf<Track>()
            mixQueue.add(startTrack)

            val nextId = smartMixEngine.getNextTrackId()
            allTracks.find { it.id == nextId }?.let { mixQueue.add(it) }

            Log.d("SmartMixDebug", "5. Sending ${mixQueue.size} tracks to player") // <--- ЛОГ 5
            musicPlayer.setPlaylist(mixQueue, isSmartMix = true)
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

    fun createSongPlaylist(track: Track) {
        viewModelScope.launch(exceptionHandler) {
            val currentList = uiState.value.songs
            val startIndex = currentList.indexOf(track).takeIf { it >= 0 } ?: 0
            // Берем трек и всё, что под ним в списке, чтобы кнопка Next работала логично
            val queue = currentList.subList(startIndex, currentList.size)
            isSmartMixActive = false
            musicPlayer.setPlaylist(queue, isSmartMix = false)
        }
    }

    fun togglePlayback() {
        viewModelScope.launch(exceptionHandler) {
            if (uiState.value.currentTrack != null) {
                if (musicPlayer.isPlaying.first()) musicPlayer.pause() else musicPlayer.play()
            }
        }
    }

    fun next() {
        viewModelScope.launch(exceptionHandler) {
            // Если мы в режиме Smart Mix, кнопка Next означает жесткий СКИП!
            if (isSmartMixActive) {
                // 1. Принудительно шлем негативный фидбек (Агент оттолкнется от текущего трека)
                uiState.value.currentTrack?.let { track ->
                    smartMixEngine.onFeedbackReceived(track.id, -1.0f)
                }

                // 2. Генерируем НОВЫЙ трек по обновленному вектору
                val nextId = smartMixEngine.getNextTrackId()
                val nextTrack = _songs.value.find { it.id == nextId }

                if (nextTrack != null) {
                    // 3. Жестко заменяем буфер ExoPlayer'а на этот новый трек
                    musicPlayer.replaceNextTrack(nextTrack)
                    Log.d("SmartMix", "Hard Skip! Replaced next track with: ${nextTrack.title}")
                }
            }

            // 4. Даем команду плееру переключиться на этот новый трек
            musicPlayer.next()
        }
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
        Log.d("MusicPlayerViewModel", "ViewModel cleared, player released")
    }
}
