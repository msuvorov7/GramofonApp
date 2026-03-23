package com.example.gramofonapp.player.domain

import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.player.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.collections.filter


class PlaylistManager {

    private val _playlist = MutableStateFlow<List<Track>>(emptyList())
    val playlist: StateFlow<List<Track>> = _playlist.asStateFlow()
    private var currentShuffleToken: String? = null
    private var currentOrderToken: String? = null
    private var isFetching = false
    private val batchSize: Int = 3

    suspend fun loadPlaylist(audioRepository: AudioRepository, isReset: Boolean = false): List<Track> {
        if (isFetching) return emptyList()

        if (isReset) {
            currentOrderToken = null
            _playlist.value = emptyList()
        }

        if (!isReset && currentOrderToken == null && _playlist.value.isNotEmpty()) {
            return emptyList()
        }

        isFetching = true
        return try {
            val responseResult = audioRepository.getAudioFiles(token = currentOrderToken, limit = batchSize)
            responseResult.fold(
                onSuccess = { pagedResult ->
                    currentOrderToken = pagedResult.nextToken
                    val currentTracks = _playlist.value
                    _playlist.value = currentTracks + pagedResult.items
                    pagedResult.items
                },
                onFailure = { exception ->
                    // Если ошибка (нет сети и т.д.), мы не ломаем очередь и токен.
                    // Просто прокидываем ошибку во ViewModel для отображения Toast
                    throw exception
                }
            )
        } finally {
            isFetching = false
        }
    }

    suspend fun shufflePlaylist(audioRepository: AudioRepository, isReset: Boolean = false): List<Track> {
        if (isFetching) return emptyList()

        if (isReset) {
            currentShuffleToken = null
            _playlist.value = emptyList()
        }

        if (!isReset && currentShuffleToken == null && _playlist.value.isNotEmpty()) {
            return emptyList()
        }

        isFetching = true
        return try {
            val responseResult = audioRepository.loadShuffleBatch(token = currentShuffleToken, limit = batchSize)

            responseResult.fold(
                onSuccess = { pagedResult ->
                    currentShuffleToken = pagedResult.nextToken
                    val currentTracks = _playlist.value
                    _playlist.value = currentTracks + pagedResult.items
                    pagedResult.items
                },
                onFailure = { exception ->
                    throw exception
                }
            )
        } finally {
            isFetching = false
        }
    }

    suspend fun artistPlaylist(
        audioRepository: AudioRepository,
        artist: String,
        currentLoadedSongs: List<Track>,
        isLocal: Boolean
    ) {
        // Временное решение. Фильтруем только те треки, что уже загружены в память
        currentShuffleToken = null
        currentOrderToken = null

        if (isLocal) {
            // Для локального хранилища мы можем сделать честный запрос (добавим метод в репозиторий позже,
            // а пока тоже отфильтруем из загруженных или сделаем заглушку)
            val filtered = currentLoadedSongs.filter { it.artist.equals(artist, ignoreCase = true) }.shuffled()
            _playlist.value = filtered
        } else {
            // Для удаленного - берем из кэша (то, что уже скачали по пагинации) и перемешиваем
            val filtered = currentLoadedSongs.filter { it.artist.equals(artist, ignoreCase = true) }.shuffled()
            _playlist.value = filtered
        }
    }

    fun setSingleTrack(track: Track) {
        currentShuffleToken = null
        currentOrderToken = null

        _playlist.value = listOf(track)
    }

    suspend fun songPlaylist(audioRepository: AudioRepository, songId: Long) {
        audioRepository.getAudioFileById(songId).onSuccess { track ->
            if (track != null) {
                _playlist.value = listOf(track)
            }
        }.onFailure { exception ->
            throw exception
        }
    }
}
