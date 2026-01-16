package com.example.gramofonapp.player.domain

import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.model.AudioFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.collections.filter


class PlaylistManager {

    private val _playlist = MutableStateFlow<List<AudioFile>>(emptyList())
    val playlist: StateFlow<List<AudioFile>> = _playlist.asStateFlow()

    suspend fun loadPlaylist(audioRepository: AudioRepository) {
        _playlist.value = audioRepository.getAudioFiles()
    }

    suspend fun shufflePlaylist(audioRepository: AudioRepository) {
        _playlist.value = audioRepository.getAudioFiles().shuffled()
    }

    suspend fun artistPlaylist(audioRepository: AudioRepository, artist: String) {
        _playlist.value = audioRepository.getAudioFiles()
            .filter { it.artist == artist }
            .sortedBy { it.title }
    }

    suspend fun songPlaylist(audioRepository: AudioRepository, songId: Long) {
        _playlist.value = listOf(audioRepository.getAudioFileById(songId) as AudioFile)
    }
}
