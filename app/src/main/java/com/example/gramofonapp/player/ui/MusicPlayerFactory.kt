package com.example.gramofonapp.player.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.gramofonapp.data.repository.AudioRepositoryFactory
import com.example.gramofonapp.player.domain.MusicPlayer
import com.example.gramofonapp.player.domain.PlaylistManager


class MusicPlayerFactory(
    private val musicPlayer: MusicPlayer,
    private val playlistManager: PlaylistManager,
    private val audioRepositoryFactory: AudioRepositoryFactory,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MusicPlayerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MusicPlayerViewModel(musicPlayer, playlistManager, audioRepositoryFactory) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}