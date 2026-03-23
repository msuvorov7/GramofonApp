package com.example.gramofonapp.player.domain

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.common.Player
import com.example.gramofonapp.player.model.Track
import com.example.gramofonapp.player.model.TrackInfo
import com.example.gramofonapp.player.service.MediaPlaybackService
import com.example.gramofonapp.player.model.ErrorState
import com.example.gramofonapp.player.model.PlayerErrorType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch


class ExoMusicPlayer(
    private val context: Context,
) : MusicPlayer {

    private var controller: MediaController? = null
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: Flow<Boolean> = _isPlaying

    private val _currentTrack = MutableStateFlow<TrackInfo?>(null)
    override val currentTrack: Flow<TrackInfo?> = _currentTrack

    private val _playerError = MutableStateFlow<ErrorState>(ErrorState.None)
    override val playerError: StateFlow<ErrorState> = _playerError.asStateFlow()

    private val _requireMoreTracks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val requireMoreTracks: SharedFlow<Unit> = _requireMoreTracks.asSharedFlow()

    private var consecutiveErrorsCount = 0
    private val MAX_CONSECUTIVE_ERRORS = 3

    init {
//        startServiceIfNeeded()
        connectToSessionAsync()
    }

    @OptIn(UnstableApi::class)
    private fun startServiceIfNeeded() {
        val intent = Intent(context, MediaPlaybackService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(context, intent)
            Log.d("ExoPlayerMusicModel", "startForegroundService")
        } else {
            context.startService(intent)
        }
    }

    @OptIn(UnstableApi::class)
    private fun connectToSessionAsync() {
        CoroutineScope(Dispatchers.Main + SupervisorJob()).launch {
            val sessionToken = SessionToken(
                context,
                ComponentName(context, MediaPlaybackService::class.java)
            )
            controller = MediaController.Builder(context, sessionToken)
                .buildAsync()
                .await()

            // Синхронизируем текущее состояние сервиса с нашим UI
            controller?.let { ctrl ->
                _isPlaying.value = ctrl.isPlaying
                _currentTrack.value = ctrl.currentMediaItem.toTrackInfo()
            }

            setupListeners()
        }
    }

    private fun setupListeners() {
        controller?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                _currentTrack.value = item?.toTrackInfo()

                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    consecutiveErrorsCount = 0
                }

                val currentIndex = controller?.currentMediaItemIndex ?: 0
                val totalCount = controller?.mediaItemCount ?: 0

                if (totalCount > 0 && totalCount - currentIndex <= 3) {
                    _requireMoreTracks.tryEmit(Unit)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlayerError(error)
            }
        })
    }

    private fun handlePlayerError(error: PlaybackException) {
        consecutiveErrorsCount++
        Log.e("ExoMusicPlayer", "Player error: $error. Consecutive errors: $consecutiveErrorsCount", error.cause)

        val errorState = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> {
                ErrorState.PlayerError(PlayerErrorType.Network, "Ошибка сети при загрузке трека")
            }
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> {
                ErrorState.PlayerError(PlayerErrorType.Format, "Формат трека не поддерживается")
            }
            else -> {
                ErrorState.PlayerError(PlayerErrorType.Generic, "Ошибка воспроизведения: ${error.message}")
            }
        }

        // Если ошибок слишком много подряд — останавливаемся и просим UI показать критическую ошибку
        if (consecutiveErrorsCount >= MAX_CONSECUTIVE_ERRORS) {
            Log.e("ExoMusicPlayer", "Too many errors. Stopping playback.")
            _playerError.value = ErrorState.GenericError("Невозможно продолжить воспроизведение плейлиста. Проверьте подключение.")
            controller?.pause()
            consecutiveErrorsCount = 0 // Сбрасываем, чтобы дать пользователю шанс попробовать снова
            return
        }

        // Отправляем некритичную ошибку в UI (например, для Toast "Пропускаем трек...")
        _playerError.value = errorState

        // Автоматически переключаем на следующий трек
        if (controller?.hasNextMediaItem() == true) {
            Log.d("ExoMusicPlayer", "Skipping to next track due to error")
            controller?.seekToNextMediaItem()
            controller?.prepare()
            controller?.play()
        } else {
            // Если треков больше нет, просто останавливаемся
            controller?.stop()
        }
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

    override suspend fun clearError() {
        _playerError.value = ErrorState.None
    }


    override suspend fun setPlaylist(tracks: List<Track>) {
        val mediaItems = tracks.map {toMediaItem(it) }
        controller?.apply {
            stop()
            clearMediaItems()
            addMediaItems(mediaItems)
            prepare()
            play()
        }
    }

    override suspend fun appendTracks(tracks: List<Track>) {
        val mediaItems = tracks.map { toMediaItem(it) }
        controller?.addMediaItems(mediaItems)
    }

    override suspend fun playTrack(track: Track) {
        val mediaItem = toMediaItem(track)
        controller?.apply {
            stop()
            clearMediaItems()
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

    override fun release() {
        controller?.release()
        controller = null
    }
}
