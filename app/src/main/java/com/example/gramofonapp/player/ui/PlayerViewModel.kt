package com.example.gramofonapp.player.ui

import android.app.Application
import android.content.ComponentName
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.gramofonapp.data.audio.AudioFile
import com.example.gramofonapp.player.service.MediaPlaybackService
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

open class PlayerViewModel(application: Application): AndroidViewModel(application) {
    val playerPlayState: MutableLiveData<Boolean> by lazy {
        MutableLiveData<Boolean>()
    }
    val currentTitle: MutableLiveData<String> by lazy {
        MutableLiveData<String>()
    }

    private var mediaController: MediaController? = null

    init {
        connectToMediaSession()
    }

    @OptIn(UnstableApi::class)
    private fun connectToMediaSession() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val sessionToken = SessionToken(
                context,
                ComponentName(context, MediaPlaybackService::class.java)
            )
            try {
                mediaController = MediaController.Builder(context, sessionToken)
                    .buildAsync()
                    .await()

                setupControllerListener(mediaController!!)

                Log.d("PlayerViewModel", "MediaController connected")
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Failed to connect to MediaSession", e)
            }
        }
    }

    private fun setupControllerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playerPlayState.postValue(isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentTitle.postValue(mediaItem?.mediaMetadata?.title?.toString())
            }
        })
    }

    private fun createMediaItem(song: AudioFile) : MediaItem {
        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(song.uri)
            .setMediaMetadata(mediaMetadata)
            .build()

        return mediaItem
    }

    fun playNext() {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            controller.seekToNextMediaItem()
        }
    }

    fun playPrev() {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            controller.seekToPrevious()
        }
    }

    fun playSong(song: AudioFile) {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            val mediaItem = createMediaItem(song)
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
        }
    }

    fun createRandomPlaylist(audioFiles: List<AudioFile>) {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            val mediaItems = audioFiles
                .map { audioFile -> createMediaItem(audioFile) }
                .shuffled()
            controller.stop()
            controller.clearMediaItems()
            controller.addMediaItems(mediaItems)
            controller.prepare()
            controller.play()
        }
    }

    fun createArtistPlaylist(audioFiles: List<AudioFile>, artist: String) {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            val mediaItems = audioFiles
                .filter { it.artist == artist }
                .sortedBy { it.title }
                .map { audioFile -> createMediaItem(audioFile) }

            controller.stop()
            controller.clearMediaItems()
            controller.addMediaItems(mediaItems)
            controller.prepare()
            controller.play()
        }
    }

    fun togglePlayback() {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            if (controller.isPlaying) {
                controller.pause()
            } else {
                controller.play()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        mediaController?.release()
        mediaController = null
    }
}