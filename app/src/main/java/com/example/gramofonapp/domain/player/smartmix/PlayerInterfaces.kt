package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.ErrorState
import com.example.gramofonapp.domain.models.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// --- 1. ПЛЕЕР ---

interface PlaybackControl {
    val isPlaying: Flow<Boolean>
    val currentTrack: Flow<Track?>
    val playerError: StateFlow<ErrorState>
    val positionMs: StateFlow<Long>

    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)

    suspend fun playManualQueue(tracks: List<Track>, startIndex: Int)
}

data class TrackDecision(val target: TargetVibe, val chosen: Track?)

interface MixQueueGateway {
    val events: Flow<PlaybackEvent>

    suspend fun seed(track: Track) // Очистить очередь и запустить с этого трека
    suspend fun enqueueTail(tracks: List<Track>) // Атомарно добавить в конец
    suspend fun replaceNext(track: Track) // Инвалидация (подмена следующего)
    suspend fun dropTail() // Выход из режима микса
    suspend fun upcomingCount(): Int
}

// --- 2. SMART MIX ЯДРО ---

interface SmartMixAgent {
    fun proposeTarget(): TargetVibe
    fun learn(trackId: TrackId, vector: Vec, reward: Reward)
    fun snapshot(): AgentSnapshot // Возвращает Global Profile для БД
    fun restore(snapshot: AgentSnapshot)
    fun setAnchor(vector: Vec)
}

interface CandidateSource {
    val isReady: Boolean
    suspend fun indexCollection(tracks: List<Track>)  // фоновый кодировщик
    suspend fun nearest(vector: Vec, exclude: Set<TrackId>, k: Int): List<ScoredTrack>
    suspend fun centroid(): Vec?   // стартовый вайб при отсутствии профиля
    fun getVector(trackId: TrackId): Vec?
}

// --- 3. ФАСАД ДЛЯ VIEWMODEL ---

interface MixControl {
    val state: StateFlow<MixState>
    fun like()
    fun dislike()
}
