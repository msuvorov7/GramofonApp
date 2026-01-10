package com.example.gramofonapp.data.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.model.AudioFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch


open class AudioViewModel(
    private val application: Application,
    private val audioRepository: AudioRepository
): AndroidViewModel(application) {
    private val _songs = MutableStateFlow<List<AudioFile>>(emptyList())
    val songs: StateFlow<List<AudioFile>> = _songs.asStateFlow()

    private val _artists = MutableStateFlow<List<String>>(emptyList())
    val artists: StateFlow<List<String>> = _artists.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    init {
        loadSongs()
    }

    fun loadSongs() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val songsList = audioRepository.getAudioFiles()
                _songs.value = songsList
                _artists.value = getArtists(songsList)
            } catch (e: Exception) {
                // Обработка ошибки (можно добавить _errorState)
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
}
