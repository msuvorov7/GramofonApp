package com.example.gramofonapp.domain.repository

import com.example.gramofonapp.domain.models.Track

interface AudioRepository {
    suspend fun getAudioFiles(): Result<List<Track>>
    suspend fun getAudioFileById(id: Long): Result<Track?>
}