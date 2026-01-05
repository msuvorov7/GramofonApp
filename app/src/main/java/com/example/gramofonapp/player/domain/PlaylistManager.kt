package com.example.gramofonapp.player.domain

import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.model.AudioFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.collections.filter


class PlaylistManager(
    private val audioRepository: AudioRepository,
) {

    private val _playlist = MutableStateFlow<List<AudioFile>>(emptyList())
    val playlist: StateFlow<List<AudioFile>> = _playlist.asStateFlow()

    suspend fun loadPlaylist() {
        _playlist.value = audioRepository.getAudioFiles()
    }

    suspend fun shufflePlaylist() {
        _playlist.value = audioRepository.getAudioFiles().shuffled()
    }

    suspend fun artistPlaylist(artist: String) {
        _playlist.value = audioRepository.getAudioFiles()
            .filter { it.artist == artist }
            .sortedBy { it.title }
    }

    suspend fun songPlaylist(songId: Long) {
        _playlist.value = listOf(audioRepository.getAudioFileById(songId) as AudioFile)
    }
}
