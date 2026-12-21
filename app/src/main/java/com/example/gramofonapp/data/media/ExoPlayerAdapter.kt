package com.example.gramofonapp.data.media

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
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
import com.example.gramofonapp.domain.player.smartmix.MixQueueGateway
import com.example.gramofonapp.domain.player.smartmix.PlaybackControl
import com.example.gramofonapp.domain.player.smartmix.PlaybackEvent
import com.example.gramofonapp.domain.player.smartmix.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext


class ExoPlayerAdapter(private val context: Context) : PlaybackControl, MixQueueGateway {
    companion object {
        private const val PROGRESS_SAMPLE_MS = 250L
    }
    // ---- PlaybackControl (для UI) ----
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying = _isPlaying.asStateFlow()
    private val _currentTrack = MutableStateFlow<Track?>(null)
    override val currentTrack = _currentTrack.asStateFlow()
    private val _positionMs = MutableStateFlow(0L)
    override val positionMs: StateFlow<Long> = _positionMs.asStateFlow()   // правка контракта
    private val _playerError = MutableStateFlow<ErrorState>(ErrorState.None)
    override val playerError = _playerError.asStateFlow()

    // ---- MixQueueGateway (для сессии) ----
    private val _events = MutableSharedFlow<PlaybackEvent>(
        extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<PlaybackEvent> = _events.asSharedFlow()

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var listener: Player.Listener? = null

    // ---- состояние нормализации ----
    private var currentCache: Track? = null        // трек, игравший до перехода
    private var playSegmentStartMs = 0L
    private var accumulatedPlayMs = 0L
    private var suppressNextTransitionAsSkip = false
    private var consecutiveErrors = 0
    private var maxConsecutiveErrors = 3

    // ---- внутренние поля адаптера ----
    private var progressJob: Job? = null

    private val connectMutex = Mutex()

    init {
        Log.d("LifecycleDebug", "ExoPlayerAdapter: INIT. Calling ensureConnected...")
        mainScope.launch { ensureConnected() }
    }

    // ---- утилизация. Вызывать ТОЛЬКО под connectMutex ----
    private fun disposeCurrentController() {
        val dead = controller ?: return
        detachListener()
        dead.release()
        handleDisconnected()
    }

    private fun handleDisconnected() {
        progressJob?.cancel()
        progressJob = null
        controller = null
        listener = null
        _isPlaying.value = false
        _positionMs.value = 0L
        currentCache = null
        _currentTrack.value = null
        _playerError.value = ErrorState.None
        accumulatedPlayMs = 0L
        playSegmentStartMs = SystemClock.elapsedRealtime()
        suppressNextTransitionAsSkip = false
        consecutiveErrors = 0
    }

    private fun createDisconnectionGuard() = object : MediaController.Listener {
        override fun onDisconnected(ctrl: MediaController) {
            Log.d("LifecycleDebug", "Adapter: onDisconnected! Service died.")
            mainScope.launch {
                connectMutex.withLock {
                    // identity-check: не затираем состояние, если уже переподключились
                    if (this@ExoPlayerAdapter.controller === ctrl) {
                        disposeCurrentController()
                    }
                }
            }
        }
    }

    // ---------- connect / release ----------

    @OptIn(UnstableApi::class)
    private suspend fun ensureConnected() {
        Log.d("LifecycleDebug", "Adapter: ensureConnected called")
        if (controller?.isConnected == true) {
            Log.d("LifecycleDebug", "Adapter: Controller already connected. Current track: ${_currentTrack.value?.title}")
            return
        }
        connectMutex.withLock {
            if (controller?.isConnected == true) return
            Log.d("LifecycleDebug", "Adapter: Connecting new controller...")

            disposeCurrentController()

            val token = SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))
            val ctrl = try {
                // Media3 требует создания контроллера на Main потоке
                withContext(Dispatchers.Main.immediate) {
                    // Используем await() - для этого нужна библиотека kotlinx-coroutines-guava!
                    MediaController.Builder(context, token)
                        .setListener(createDisconnectionGuard())
                        .buildAsync()
                        .await()
                }
            } catch (e: Exception) {
                Log.w("ExoPlayerAdapter", "MediaController connect failed", e)
                return
            }

            controller = ctrl
            currentCache = ctrl.currentMediaItem.toTrack()
            _currentTrack.value = currentCache
            _isPlaying.value = ctrl.isPlaying
            ctrl.addListener(createListener().also { listener = it })
            startProgressSampler(ctrl)
        }
    }

    fun release() {
        disposeCurrentController()
        mainScope.cancel()
    }

    // ---------- нормализация ----------

    private fun createListener() = object : Player.Listener {

        override fun onEvents(player: Player, events: Player.Events) {
            super.onEvents(player, events)

            // Если изменилось намерение играть ИЛИ состояние буферизации
            if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED)) {

                // Считаем, что мы "играем", если юзер хочет играть (playWhenReady == true)
                // И мы не достигли конца плейлиста (STATE_ENDED)
                val isEffectivelyPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED

                if (_isPlaying.value != isEffectivelyPlaying) {
                    _isPlaying.value = isEffectivelyPlaying

                    // Обновляем таймеры для нормализации (как было раньше)
                    if (isEffectivelyPlaying) {
                        playSegmentStartMs = SystemClock.elapsedRealtime()
                    } else {
                        accumulatedPlayMs += elapsedSinceSegmentStart()
                    }
                }
            }
        }



        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            Log.d("LifecycleDebug", "Adapter: onMediaItemTransition. New item: ${item?.mediaMetadata?.title}, Reason: $reason")
            // 1. Флашим последний отрезок прослушивания СТАРОГО трека.
            //    Только если играет: при паузе время уже зафлашено в onIsPlayingChanged(false).
            if (_isPlaying.value) {
                accumulatedPlayMs += elapsedSinceSegmentStart()
            }

            val prev = currentCache               // взять ДО перезаписи кэша
            val newTrack = item.toTrack()

            // 2. Нормализация судьбы СТАРОГО трека
            if (prev != null) {
                when {
                    suppressNextTransitionAsSkip ->
                        Unit  // битый трек: Failed уже отправлен, награду не трогаем

                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ->
                        emit(PlaybackEvent.Completed(TrackId(prev.id)))

                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK ->
                        emit(
                            PlaybackEvent.Skipped(
                                TrackId(prev.id),
                                fractionOf(prev, accumulatedPlayMs)
                            )
                        )

                    else -> Unit  // REASON_PLAYLIST_CHANGED / REASON_FIRST — старт очереди
                }
            }
            suppressNextTransitionAsSkip = false  // сброс в любом случае

            // 3. Переключение кэша + полный сброс счётчиков НОВОГО трека
            currentCache = newTrack
            _currentTrack.value = newTrack
            _positionMs.value = 0L
            accumulatedPlayMs = 0L
            playSegmentStartMs =
                SystemClock.elapsedRealtime()  // всегда: даже при паузе — безопасный отсчёт

            // 4. Старт нового трека (при seed() придёт с REASON_PLAYLIST_CHANGED)
            newTrack?.let { emit(PlaybackEvent.Started(TrackId(it.id))) }
        }

        override fun onPlayerError(error: PlaybackException) {
            handleError(error)
        }
    }

    private fun detachListener() {
        val ctrl = controller ?: return      // идемпотентно: уже без контроллера
        listener?.let { ctrl.removeListener(it) }
        listener = null
    }

    private fun handleError(error: PlaybackException) {
        currentCache?.let { failed ->
            suppressNextTransitionAsSkip = true             // технический скип ≠ юзерский
            emit(PlaybackEvent.Failed(TrackId(failed.id), error))
        }
        _playerError.value = mapError(error)

        if (++consecutiveErrors >= maxConsecutiveErrors) {
            _playerError.value = ErrorState.GenericError("Невозможно продолжить воспроизведение…")
            controller?.pause()
            consecutiveErrors = 0
            return
        }
        if (controller?.hasNextMediaItem() == true) {
            controller?.seekToNextMediaItem(); controller?.prepare(); controller?.play()
        } else controller?.stop()
    }

    private fun mapError(error: PlaybackException): ErrorState = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
            ErrorState.PlayerError(PlayerErrorType.Network, "Ошибка сети при загрузке трека")

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            ErrorState.PlayerError(PlayerErrorType.Format, "Формат трека не поддерживается")

        else ->
            ErrorState.PlayerError(PlayerErrorType.Generic, "Ошибка воспроизведения: ${error.message}")
    }


    private fun elapsedSinceSegmentStart(): Long =
        (SystemClock.elapsedRealtime() - playSegmentStartMs).coerceAtLeast(0L)

    private fun fractionOf(track: Track, playMs: Long): Float =
        if (track.duration <= 0) 0f else playMs.toFloat() / track.duration

    private fun emit(e: PlaybackEvent) {
        _events.tryEmit(e)
    }

    // сэмплер только для UI-позиции, в events не попадает
    private fun startProgressSampler(ctrl: MediaController) {
        progressJob?.cancel()
        progressJob = mainScope.launch {
            while (isActive) {
                _positionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
                delay(PROGRESS_SAMPLE_MS)
            }
        }
    }

    // ---------- команды (мгновенные — не suspend) ----------

    override fun play() {
        mainScope.launch { ensureConnected(); controller?.play() }
    }

    override fun pause() {
        mainScope.launch { ensureConnected(); controller?.pause() }
    }

    override fun next() {
        mainScope.launch {
            ensureConnected()
            val ctrl = controller
            Log.d(
                "LifecycleDebug",
                "cmd: next() → ctrl=${ctrl != null}, hasNext=${ctrl?.hasNextMediaItem()}, " +
                        "index=${ctrl?.currentMediaItemIndex}/${ctrl?.mediaItemCount}, " +
                        "state=${ctrl?.playbackState}, playing=${ctrl?.isPlaying}"
            )
            ctrl?.seekToNextMediaItem()
        }
    }


    override fun previous() {
        mainScope.launch { ensureConnected(); controller?.seekToPrevious() }
    }

    override fun seekTo(positionMs: Long) {
        mainScope.launch {
            ensureConnected()
            val target = positionMs.coerceAtLeast(0L)
            controller?.seekTo(target)
            _positionMs.value = target
        }
    }

    override suspend fun playManualQueue(tracks: List<Track>, startIndex: Int) {
        ensureConnected()
        withContext(Dispatchers.Main.immediate) {
            controller?.apply {
                stop(); clearMediaItems()
                addMediaItems(tracks.map { toMediaItem(it) })
                seekTo(startIndex, 0L); prepare(); play()
            }
        }
    }

    // ---------- MixQueueGateway ----------

    override suspend fun seed(track: Track) {
        ensureConnected()
        withContext(Dispatchers.Main.immediate) {
            controller?.apply {
                stop(); clearMediaItems()
                addMediaItem(toMediaItem(track)); prepare(); play()
            }   // Started придёт из transition(reason = PLAYLIST_CHANGED)
        }
    }


    override suspend fun enqueueTail(tracks: List<Track>) {
        ensureConnected()
        withContext(Dispatchers.Main.immediate) {
            val ctrl = controller ?: return@withContext
            val upcomingIds = (0 until ctrl.mediaItemCount)
                .mapNotNull { i -> if (i > ctrl.currentMediaItemIndex)
                    ctrl.getMediaItemAt(i).mediaId.toLongOrNull() else null }
                .toSet()
            val currentId = currentCache?.id
            val rejected = tracks.filter { it.id in upcomingIds || it.id == currentId }
            if (rejected.isNotEmpty()) {
                Log.w("MixQueueGateway", "enqueueTail: ДУБЛИ отклонены: " +
                        "${rejected.map { "#${it.id} '${it.title}'" }}")
            }
            val toAdd = tracks.filter { it.id !in upcomingIds && it.id != currentId }
            if (toAdd.isNotEmpty()) ctrl.addMediaItems(toAdd.map { toMediaItem(it) })
        }
    }


    override suspend fun replaceNext(track: Track) = withContext(Dispatchers.Main.immediate) {
        ensureConnected()
        val ctrl = controller ?: return@withContext
        val idx = ctrl.currentMediaItemIndex
        if (idx + 1 < ctrl.mediaItemCount) ctrl.removeMediaItems(idx + 1, ctrl.mediaItemCount)
        ctrl.addMediaItem(toMediaItem(track))
        Log.d("LifecycleDebug", "cmd: replaceNext() → index=$idx, count=${ctrl.mediaItemCount}")
    }

    override suspend fun dropTail() = withContext(Dispatchers.Main.immediate) {
        ensureConnected()
        val ctrl = controller ?: return@withContext
        val idx = ctrl.currentMediaItemIndex
        if (idx + 1 < ctrl.mediaItemCount) ctrl.removeMediaItems(idx + 1, ctrl.mediaItemCount)
        Log.d("LifecycleDebug", "cmd: dropTail() → index=$idx, count=${ctrl.mediaItemCount}")
    }

    override suspend fun upcomingCount(): Int = withContext(Dispatchers.Main.immediate) {
        ensureConnected()
        val ctrl = controller ?: return@withContext 0
        val currentIndex = ctrl.currentMediaItemIndex
        val totalCount = ctrl.mediaItemCount
        if (totalCount == 0) 0 else (totalCount - currentIndex - 1).coerceAtLeast(0)
    }

    private fun toMediaItem(item: Track): MediaItem {
        val extras = Bundle().apply {
            putInt("track_duration", item.duration)
            putLong("album_id", item.albumId)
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
            albumId = metadata.extras?.getLong("album_id") ?: 0L,
            duration = metadata.extras?.getInt("track_duration") ?: 0,
            uri = this.localConfiguration?.uri?.toString() ?: ""
        )
    }
}


// Ложится без адаптерных изменений: события Started/Completed/Skipped эмитятся адаптером всегда,
// подписчик — опционален. На шаге 5 добавим в AppModule пассивный collector на app-scope:
//applicationScope.launch {
//    adapter.events.collect { event -> listenHistoryDao.insert(event.toListenEntity()) }
//}
