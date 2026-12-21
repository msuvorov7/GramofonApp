package com.example.gramofonapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gramofonapp.data.thumbnails.ThumbnailCoordinator
import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.smartmix.CandidateSource
import com.example.gramofonapp.domain.player.smartmix.IndexerPhase
import com.example.gramofonapp.domain.player.smartmix.MixIndexer
import com.example.gramofonapp.domain.player.smartmix.MixState
import com.example.gramofonapp.domain.player.smartmix.MixTuning
import com.example.gramofonapp.domain.player.smartmix.PlaybackControl
import com.example.gramofonapp.domain.player.smartmix.SmartMixSession
import com.example.gramofonapp.domain.player.smartmix.SmartMixSessionFactory
import com.example.gramofonapp.domain.player.smartmix.TrackId
import com.example.gramofonapp.domain.player.vibesearch.SearchAnchor
import com.example.gramofonapp.domain.player.vibesearch.VibeSearchEngine
import com.example.gramofonapp.domain.player.vibesearch.VibeSearchState
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.repository.TrackStateRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch


class MusicPlayerViewModel(
    private val playback: PlaybackControl,
    private val audioRepository: AudioRepository,
    private val trackStateRepository: TrackStateRepository,
    private val candidates: CandidateSource,
    private val mixSessionFactory: SmartMixSessionFactory,
    private val indexer: MixIndexer,
    private val tuning: MixTuning,
    private val vibeSearchEngine: VibeSearchEngine,
    private val thumbnailCoordinator: ThumbnailCoordinator,
) : ViewModel() {

    private val _rawSongs = MutableStateFlow<List<Track>>(emptyList())
    private val _artists = MutableStateFlow<List<String>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    private val _vmError = MutableStateFlow<ErrorState>(ErrorState.None)
    private val _session = MutableStateFlow<SmartMixSession?>(null)
    private val _dislikedTrackId = MutableStateFlow<TrackId?>(null)

    // ---------- потоки состояния: вложенный combine вместо UNCHECKED_CAST ----------

    private data class CorePlayerState(val isPlaying: Boolean, val currentTrack: Track?, val positionMs: Long)
    private val playerCore = combine(
        playback.isPlaying, playback.currentTrack, playback.positionMs
    ) { p, t, pos -> CorePlayerState(p, t, pos) }

    private data class LibraryState(
        val songs: List<Track>,
        val query: String,
        val artists: List<String>,
        val searchAnchor: SearchAnchor?,
        val artPaths: Map<Long, String?>,
    )

    /** Список с денормализованными путями обложек; пересобирается при дозревании кэша. */
    private val songs = combine(_rawSongs, thumbnailCoordinator.cacheRevision) { raw, _ ->
        val paths = thumbnailCoordinator.resolveAlbumPaths(raw)
        raw.map { it.copy(albumArtPath = paths[it.albumId]) }
    }

    /** albumId → путь миниатюры; пересчитывается при дозревании кэша. */
    private val artPaths: Flow<Map<Long, String?>> = combine(
        _rawSongs, thumbnailCoordinator.cacheRevision,
    ) { raw, _ -> thumbnailCoordinator.resolveAlbumPaths(raw) }

    /** Список для UI: raw + денормализованные пути. */
    private val songsWithArt = combine(_rawSongs, artPaths) { raw, paths ->
        raw.map { it.copy(albumArtPath = paths[it.albumId]) }
    }

    private val libraryState = combine(
        songs, _searchQuery, _artists, vibeSearchEngine.state, artPaths
    ) { songs, query, artists, searchState, paths ->
        val hits = when (searchState) {
            is VibeSearchState.Partial -> searchState.hits
            is VibeSearchState.Fused -> searchState.hits
            else -> emptyList()
        }
        val anchor = (searchState as? VibeSearchState.Fused)?.anchor

        LibraryState(
            songs = if (query.isBlank()) songs
                else hits.map { it.track.copy(albumArtPath = paths[it.track.albumId]) },
            query = query,
            artists = artists,
            searchAnchor = anchor,
            artPaths = paths,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val likedState: Flow<Boolean> = playerCore
        .map { it.currentTrack?.id }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) flowOf(false) else trackStateRepository.observeLiked(TrackId(id))
        }   // checkLikeStatus умер: сердечко обновляется само

    private val dislikedState: Flow<Boolean> = combine(
        _dislikedTrackId,
        playerCore.map { it.currentTrack?.id }.distinctUntilChanged(),
    ) { disliked, current -> disliked != null && disliked == TrackId(current?: -1) }

    private data class FeedbackState(val isLiked: Boolean, val isDisliked: Boolean)
    private val feedbackState = combine(likedState, dislikedState) { l, d -> FeedbackState(l, d) }


    @OptIn(ExperimentalCoroutinesApi::class)
    private val mixState: Flow<MixUiState> = _session
        .flatMapLatest { it?.state ?: flowOf(MixState.Idle) }
        .map { state ->
            when (state) {
                is MixState.Active -> MixUiState.Active(state.sessionId, state.upcoming, state.lastRationale)
                MixState.Idle -> MixUiState.Off
            }
        }

    private val effectiveError = combine(playback.playerError, _vmError) { player, vm ->
        if (vm != ErrorState.None) vm else player   // ошибки VM (загрузка/активация) приоритетнее
    }

    private val indexerUi: Flow<IndexerUiState> = indexer.phase.map { phase ->
        when (phase) {
            IndexerPhase.Idle -> IndexerUiState.Off
            IndexerPhase.Queued -> IndexerUiState.Bootstrapping(0, tuning.minViable)
            is IndexerPhase.Bootstrapping -> IndexerUiState.Bootstrapping(phase.encoded, phase.minViable)
            is IndexerPhase.Running -> IndexerUiState.Running(phase.encoded, phase.budget)
            is IndexerPhase.Paused -> IndexerUiState.Ready
        }
    }

    private data class MixAreaState(val mix: MixUiState, val indexer: IndexerUiState)
    private val mixArea = combine(mixState, indexerUi) { m, i -> MixAreaState(m, i) }


    val uiState: StateFlow<PlayerUiState> = combine(
        playerCore,
        libraryState,
        feedbackState,
        mixArea,
        effectiveError,
    ) { core, lib, fb, area, error ->
        PlayerUiState(
            songs = lib.songs,
            searchQuery = lib.query,
            searchAnchor = lib.searchAnchor,
            artists = lib.artists,
            currentTrack = core.currentTrack?.let { c ->
                c.copy(albumArtPath = lib.artPaths[c.albumId])
            },
            isPlaying = core.isPlaying,
            positionMs = core.positionMs,
            isCurrentTrackLiked = fb.isLiked,
            isCurrentTrackDisliked = fb.isDisliked,
            errorState = error,
            mix = area.mix,
            indexer = area.indexer,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    // ---------- библиотека ----------

    fun loadSongs() {
        viewModelScope.launch {
            audioRepository.getAudioFiles().fold(
                onSuccess = { tracks ->
                    _rawSongs.value = tracks
                    _artists.value = tracks.map { it.artist.trim() }
                        .filter { it.isNotEmpty() }.distinct().sorted()

                    vibeSearchEngine.onLibraryUpdated(tracks)

                    thumbnailCoordinator.reconcileSeed(tracks) // миниатюры: reconcile + enqueue (мгновенно)
                    if (tuning.useStreamingIndexer) {
                        // seed — не suspend: сам ждёт startDelayMs в application scope.
                        // НЕ оборачивать в viewModelScope.launch — бессмысленно и вводит в заблуждение.
                        indexer.seed(tracks)
                    } else {
                        // Старый путь — откат.
                        // При каждом холодном старте приложения это будут новые 50 треков
                        launch { candidates.indexCollection(tracks.shuffled().take(50)) }
                    }
                },
                onFailure = { e ->
                    _vmError.value = ErrorState.GenericError("Ошибка чтения файлов: ${e.message}")
                },
            )
        }
    }

//    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query                    // синхронно (Main.immediate) — поле не мигает
        vibeSearchEngine.onQueryChanged(query)        // движку — та же raw-строка
    }

    // ---------- Smart Mix ----------

    fun startSmartMix(seed: Track? = null) {
        viewModelScope.launch {
            // Если микс уже играет, убиваем старую сессию!
            _session.value?.shutdown()
            _session.value = null

            // Создаем новую волну
            val session = mixSessionFactory.create(_rawSongs.value.size)
            if (session.activate(seed)) {
                _session.value = session
            } else {
                session.shutdown()                    // не оставлять висеть пустую сессию
                _vmError.value = ErrorState.GenericError("Нейросеть ещё анализирует треки…")
            }
        }
    }

    fun stopSmartMix() {
        val session = _session.value ?: return
        _session.value = null                         // UI уходит в Idle сразу
        viewModelScope.launch { session.deactivate() } // финализация фоном
    }

    fun startVibeMix(anchor: SearchAnchor) {
        viewModelScope.launch {
            // Если микс уже играет, убиваем старую сессию!
            _session.value?.shutdown()
            _session.value = null

            val session = mixSessionFactory.create(_rawSongs.value.size)
            if (session.activate(anchor)) {
                _session.value = session
            } else {
                session.shutdown()
                _vmError.value = ErrorState.GenericError("Ошибка старта волны")
            }
        }
    }

    fun dislikeCurrent() {
        val trackId = uiState.value.currentTrack?.id ?: return
        if (_dislikedTrackId.value == TrackId(trackId)) return   // guard: не спамить learn на двойной клик
        _dislikedTrackId.value = TrackId(trackId)                // UI-факт: горит на этом треке
        _session.value?.dislike()                       // RL-сигнал в конвейер
    }

    // ---------- лайки ----------

    fun toggleLike(trackId: TrackId) {
        viewModelScope.launch {
            val newStatus = !trackStateRepository.isLiked(trackId)
            trackStateRepository.setLiked(trackId, newStatus)
            // RL-сигнал: только за ТЕКУЩИЙ трек и только за установку лайка.
            // Случайное снятие сердечка не наказывает агента — явный негатив
            // только через кнопку «Не то»
            if (newStatus && trackId == TrackId(uiState.value.currentTrack?.id?: -1)) {
                _session.value?.like()
            }
        }
    }

    // ---------- воспроизведение ----------

    fun playTrackFromList(track: Track) {
        viewModelScope.launch {
            stopSmartMix()                             // явное действие юзера → Idle
            val currentVisibleSongs = uiState.value.songs
            val from = currentVisibleSongs.indexOf(track).coerceAtLeast(0)
            playback.playManualQueue(
                tracks = currentVisibleSongs.subList(from, currentVisibleSongs.size),
                startIndex = 0
            )
//            val from = _songs.value.indexOf(track).coerceAtLeast(0)
//            playback.playManualQueue(_songs.value.subList(from, _songs.value.size), 0)
        }
    }

    fun startRandomPlaylist(seed: Track? = null) {   // seed: если юзер тапнул трек и хочет «шафл отсюда»
        viewModelScope.launch {
            stopSmartMix()                            // явное действие → гасим сессию, как учили
            val pool = uiState.value.songs
            if (pool.isEmpty()) return@launch

            val queue = pool.shuffled().toMutableList()
            seed?.let { s ->
                queue.remove(s)
                queue.add(0, s)                       // выбранный трек — первым, остальные случайны
            }
            playback.playManualQueue(queue, 0)
        }
    }


    fun togglePlayback() {
        if (uiState.value.currentTrack == null) return
        if (uiState.value.isPlaying) playback.pause() else playback.play()
    }

    fun next() = playback.next()           // вся «умная» часть — в сессии, из события Skipped
    fun previous() = playback.previous()
    fun seekTo(ms: Long) = playback.seekTo(ms)

    override fun onCleared() {
        _session.value?.shutdown()
    }
}
