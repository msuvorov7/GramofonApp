package com.example.gramofonapp.data.repository

import android.util.Log
import com.example.gramofonapp.data.model.AudioFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.converter.gson.GsonConverterFactory
import com.google.gson.annotations.SerializedName
import retrofit2.http.Body


data class RemoteTrack(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("source_url") val sourceUrl: String,
)

data class RemoteTracksResponse(
    val tracks: List<RemoteTrack>
)


interface MusicApiService {
    @GET("tracks")
    suspend fun fetchSongs(): RemoteTracksResponse
}

class MusicApi {
    fun createApiService(baseUrl: String): MusicApiService {
        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        // Здесь Retrofit создаёт реализацию интерфейса
        return retrofit.create(MusicApiService::class.java)
    }
}

class RemoteAudioRepository(
    private val musicApi: MusicApiService
): AudioRepository {
    override suspend fun getAudioFiles(): List<AudioFile> {
        val response = musicApi.fetchSongs()
        Log.d("RemoteAudioRepository", response.toString())
        return response.tracks.map { track ->
            AudioFile(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = "", // или null, если поле необязательно
                duration = 0, // или null
                uri = track.sourceUrl
            )
        }
    }

    override suspend fun getAudioFileById(id: Long): AudioFile? {
        val response = musicApi.fetchSongs()
        val tracks = response.tracks.map { track ->
            AudioFile(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = "", // или null, если поле необязательно
                duration = 0, // или null
                uri = track.sourceUrl
            )
        }
        val result = tracks.filter { it.id == id }
        Log.d("RemoteAudioRepository", result.toString())
        return if (result.isNotEmpty()) {
            result[0]
        } else null
    }

    override suspend fun updateAudioFile(audioFile: AudioFile): Boolean = withContext(Dispatchers.IO) {
        // Обновление записи в MediaStore
        // ...
        true // заглушка
    }

    override suspend fun addAudioFile(audioFile: AudioFile): Long? = withContext(Dispatchers.IO) {
        // Добавление нового файла в MediaStore
        // ...
        null // заглушка
    }

    override suspend fun deleteAudioFile(id: Long): Boolean = withContext(Dispatchers.IO) {
        // Удаление из MediaStore
        // ...
        true // заглушка
    }

    override suspend fun containsAudioFile(id: Long): Boolean = withContext(Dispatchers.IO) {
        // Проверка существования файла
        // ...
        false // заглушка
    }
}