package com.example.gramofonapp.domain.repository

import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.domain.player.smartmix.TrackId
import kotlinx.coroutines.flow.Flow

interface TrackStateRepository {
    /** Реактивный лайк — для UI-сердечка, обновляется сам при смене трека. */
    fun observeLiked(trackId: TrackId): Flow<Boolean>
    suspend fun isLiked(trackId: TrackId): Boolean
    suspend fun setLiked(trackId: TrackId, liked: Boolean)
}
