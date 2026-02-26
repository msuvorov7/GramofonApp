package com.example.gramofonapp.data.repository

import android.content.ContentResolver

class AudioRepositoryFactory(
    private val contentResolver: ContentResolver,
    private val baseUrl: String
) {

    fun createLocalRepository(): AudioRepository {
        val localRepo = LocalAudioRepository(contentResolver)
        return localRepo
    }

    fun createRemoteRepository(): AudioRepository {
        val apiService = MusicApi().createApiService(baseUrl)
        return RemoteAudioRepository(apiService)
    }
}