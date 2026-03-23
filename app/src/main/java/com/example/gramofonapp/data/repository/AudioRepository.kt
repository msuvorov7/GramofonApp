package com.example.gramofonapp.data.repository

import com.example.gramofonapp.player.model.Track


data class PagedResult<T>(
    val items: List<T>,
    val nextToken: String?
)

interface AudioRepository {
    suspend fun loadShuffleBatch(token: String?, limit: Int): Result<PagedResult<Track>>
    suspend fun resetShuffleState(): Result<Boolean>
    suspend fun getAudioFiles(token: String?, limit: Int): Result<PagedResult<Track>>
    suspend fun getAudioFileById(id: Long): Result<Track?>

    suspend fun updateAudioFile(audioFile: Track): Result<Boolean>
    suspend fun addAudioFile(audioFile: Track): Result<Long?>
    suspend fun deleteAudioFile(id: Long): Result<Boolean>
    suspend fun containsAudioFile(id: Long): Result<Boolean>
}