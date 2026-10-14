package com.example.gramofonapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.player.MusicPlayer


class MusicPlayerFactory(
    private val musicPlayer: MusicPlayer,
    private val audioRepository: AudioRepository,
    private val playerDao: PlayerDao,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MusicPlayerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MusicPlayerViewModel(musicPlayer, audioRepository, playerDao) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}