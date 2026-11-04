package com.example.gramofonapp.data.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.PlayerErrorType
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.MusicPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

class ExoMusicPlayer(
    private val context: Context,
    private val telemetryManager: TelemetryManager,
) : MusicPlayer {

    private var controller: MediaController? = null
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: Flow<Boolean> = _isPlaying

    private val _currentTrack = MutableStateFlow<Track?>(null)
    override val currentTrack: Flow<Track?> = _currentTrack

    private val _playerError = MutableStateFlow<ErrorState>(ErrorState.None)
    override val playerError: StateFlow<ErrorState> = _playerError.asStateFlow()
    private var trackStartTimeMs: Long = 0L

    private var consecutiveErrorsCount = 0
    private val MAX_CONSECUTIVE_ERRORS = 3
    private var isCurrentQueueFromSmartMix = false

    override fun connect() {
        // Если пульт есть и он жив — ничего не делаем, всё отлично!
        if (controller != null && controller!!.isConnected) {
            return
        }

        // Если пульт есть, но он мертв (сессия была убита при свайпе)
        if (controller != null && !controller!!.isConnected) {
            Log.d("ExoMusicPlayer", "Controller is dead. Cleaning up...")
            controller?.release()
            controller = null

            // Очищаем старые данные, чтобы UI спрятал Мини-плеер
            _currentTrack.value = null
            _isPlaying.value = false
        }

        // Создаем новый пульт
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
                _currentTrack.value = ctrl.currentMediaItem.toTrack()
            }

            setupListeners()
        }
    }

    private fun setupListeners() {
        controller?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                telemetryManager.onPlaybackStateChanged(isPlaying)
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                val newTrack = item?.toTrack()
                _currentTrack.value = newTrack
                telemetryManager.onTrackChanged(newTrack)

                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    consecutiveErrorsCount = 0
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

    override suspend fun appendTrack(track: Track) {
        val mediaItem = toMediaItem(track)
        controller?.addMediaItem(mediaItem)
    }

    override suspend fun replaceNextTrack(track: Track) {
        controller?.let { ctrl ->
            val currentIndex = ctrl.currentMediaItemIndex
            val totalCount = ctrl.mediaItemCount

            // Если в очереди есть треки после текущего - удаляем их
            if (totalCount > currentIndex + 1) {
                ctrl.removeMediaItems(currentIndex + 1, totalCount)
            }

            // Добавляем новый трек сразу за текущим
            val mediaItem = toMediaItem(track)
            ctrl.addMediaItem(mediaItem)
        }
    }

    override suspend fun clearError() {
        _playerError.value = ErrorState.None
    }

    override fun getPosition(): Long {
        return controller?.currentPosition ?: 0L
    }

    override fun getDuration(): Long {
        return controller?.duration?.coerceAtLeast(0L) ?: 0L
    }


    override suspend fun setPlaylist(tracks: List<Track>, isSmartMix: Boolean) {
        isCurrentQueueFromSmartMix = isSmartMix
        val mediaItems = tracks.map {toMediaItem(it) }
        controller?.apply {
            stop()
            clearMediaItems()
            addMediaItems(mediaItems)
            prepare()
            play()
        }
    }

    private fun toMediaItem(item: Track): MediaItem {
        val extras = Bundle().apply {
            putInt("track_duration", item.duration)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setAlbumTitle(item.album)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(item.id.toString())
            .setUri(item.uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem?.toTrack(): Track? {
        if (this == null) return null
        val metadata = this.mediaMetadata

        return Track(
            id = this.mediaId.toLongOrNull() ?: 0L,
            title = metadata.title?.toString() ?: "Unknown",
            artist = metadata.artist?.toString() ?: "Unknown",
            album = metadata.albumTitle?.toString(),
            duration = metadata.extras?.getInt("track_duration") ?: 0,
            uri = this.localConfiguration?.uri?.toString() ?: ""
        )
    }

    override fun release() {
        controller?.release()
        controller = null
    }
}