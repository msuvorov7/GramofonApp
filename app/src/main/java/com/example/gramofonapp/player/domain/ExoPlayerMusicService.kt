package com.example.gramofonapp.player.domain

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.common.Player
import com.example.gramofonapp.player.service.MediaPlaybackService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.runBlocking


class ExoPlayerMusicService(
    private val context: Context
) : MusicPlayer {

    private var controller: MediaController? = null
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: Flow<Boolean> = _isPlaying

    private val _currentTrack = MutableStateFlow<TrackInfo?>(null)
    override val currentTrack: Flow<TrackInfo?> = _currentTrack


    init {
        connectToSession()
    }

    @OptIn(UnstableApi::class)
    private fun connectToSession() = runBlocking {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaPlaybackService::class.java)
        )
        controller = MediaController.Builder(context, sessionToken)
            .buildAsync()
            .await()

        controller?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                _currentTrack.value = mediaItem?.toTrackInfo()
            }
        })
    }

    override suspend fun play() {
        controller?.play()
    }

    override suspend fun pause() {
        controller?.pause()
    }

    override suspend fun stop() {
        controller?.stop()
    }

    override suspend fun next() {
        controller?.seekToNextMediaItem()
    }

    override suspend fun previous() {
        controller?.seekToPrevious()
    }

    override suspend fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    override suspend fun setPlaylist(tracks: List<Track>) {
        val mediaItems = tracks.map {it -> toMediaItem(it) }
        controller?.apply {
            stop()
            clearMediaItems()
            addMediaItems(mediaItems)
            prepare()
            play()
        }
    }

    override suspend fun playTrack(track: Track) {
        val mediaItem = toMediaItem(track)
        controller?.apply {
            setMediaItem(mediaItem)
            prepare()
            play()
        }
    }

    private fun toMediaItem(item: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setAlbumTitle(item.album)
            .build()

        return MediaItem.Builder()
            .setUri(item.uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem?.toTrackInfo(): TrackInfo? {
        if (this == null) return null
        val metadata = this.mediaMetadata
        return TrackInfo(
            title = metadata.title?.toString() ?: "",
            artist = metadata.artist?.toString() ?: ""
        )
    }

    fun release() {
        controller?.release()
        controller = null
    }
}
