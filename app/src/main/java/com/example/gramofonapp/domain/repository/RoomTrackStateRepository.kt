package com.example.gramofonapp.domain.repository

import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.TrackStateEntity
import com.example.gramofonapp.domain.player.smartmix.TrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext


class RoomTrackStateRepository(private val dao: PlayerDao) : TrackStateRepository {

    // Flow сам по себе асинхронный, его оборачивать не нужно
    override fun observeLiked(trackId: TrackId): Flow<Boolean> =
        dao.observeLiked(trackId.value).map { it == true }

    override suspend fun isLiked(trackId: TrackId): Boolean = withContext(Dispatchers.IO) {
        dao.getTrackState(trackId.value)?.isLiked == true
    }

    // Убрали знак "=", добавили фигурные скобки
    override suspend fun setLiked(trackId: TrackId, liked: Boolean) {
        withContext(Dispatchers.IO) {
            val old = dao.getTrackState(trackId.value)
            dao.upsertTrackState(
                TrackStateEntity(
                    trackId = trackId.value,
                    isLiked = liked,
                    playCount = old?.playCount ?: 0,
                    lastPlayedAt = old?.lastPlayedAt ?: 0L,
                )
            )
        }
    }
}
