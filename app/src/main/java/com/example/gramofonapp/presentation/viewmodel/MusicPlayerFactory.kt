package com.example.gramofonapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.player.MusicPlayer


class MusicPlayerFactory(
    private val musicPlayer: MusicPlayer,
    private val audioRepository: AudioRepository,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MusicPlayerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MusicPlayerViewModel(musicPlayer, audioRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}