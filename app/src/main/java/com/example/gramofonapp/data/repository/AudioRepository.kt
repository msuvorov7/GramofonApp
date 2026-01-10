package com.example.gramofonapp.data.repository

import com.example.gramofonapp.data.model.AudioFile


interface AudioRepository {
    suspend fun getAudioFiles(): List<AudioFile>
    suspend fun getAudioFileById(id: Long): AudioFile?
    suspend fun updateAudioFile(audioFile: AudioFile): Boolean
    suspend fun addAudioFile(audioFile: AudioFile): Long?
    suspend fun deleteAudioFile(id: Long): Boolean
    suspend fun containsAudioFile(id: Long): Boolean
}
