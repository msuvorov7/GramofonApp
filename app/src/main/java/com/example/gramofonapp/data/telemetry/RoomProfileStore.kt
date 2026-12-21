package com.example.gramofonapp.data.telemetry

import com.example.gramofonapp.data.db.PlayerDao
import com.example.gramofonapp.data.db.UserProfileEntity
import com.example.gramofonapp.domain.player.smartmix.AgentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


interface ProfileStore {
    suspend fun load(): AgentSnapshot?
    suspend fun save(snapshot: AgentSnapshot)
}

class RoomProfileStore(private val dao: PlayerDao) : ProfileStore {

    override suspend fun load(): AgentSnapshot? = withContext(Dispatchers.IO) {
        dao.getUserProfile()?.let {
            AgentSnapshot(it.globalProfile, it.modelVersion, it.lastUpdated)
        }
    }

    override suspend fun save(snapshot: AgentSnapshot) = withContext(Dispatchers.IO) {
        dao.saveUserProfile(
            UserProfileEntity(
                id = 1,
                globalProfile = snapshot.preferenceVector,
                modelVersion = snapshot.modelVersion,
                lastUpdated = System.currentTimeMillis(),
            )
        )
    }
}

