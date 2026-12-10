package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track


interface CandidateSource {
    val isReady: Boolean
    val size: Int
    suspend fun indexCollection(tracks: List<Track>)  // фоновый кодировщик
    suspend fun nearest(vector: Vec, exclude: Set<TrackId>, k: Int): List<ScoredTrack>
    suspend fun centroid(): Vec?   // стартовый вайб при отсутствии профиля
    fun getVector(trackId: TrackId): Vec?
}
