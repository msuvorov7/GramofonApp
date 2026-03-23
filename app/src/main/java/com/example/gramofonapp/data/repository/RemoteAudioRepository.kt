package com.example.gramofonapp.data.repository

import android.util.Log
import com.example.gramofonapp.player.model.Track

import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.converter.gson.GsonConverterFactory
import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.Query


data class RemoteTrack(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("source_url") val sourceUrl: String,
)

data class ShuffleRequest(
    @SerializedName("last_shuffle_index") val lastShuffleIndex: Long? = null,
    @SerializedName("batch_limit") val batchLimit: Int? = null
)

data class RemoteTracksResponse(
    @SerializedName("tracks") val tracks: List<RemoteTrack>,
    @SerializedName("next_cursor") val nextCursor: Long? = null,
    @SerializedName("has_more") val hasMore: Boolean = false
)


interface MusicApiService {
    @GET("asd")
    suspend fun fetchSongs(
        @Query("cursor") cursor: Long? = null,
        @Query("limit") limit: Int = 5
    ): RemoteTracksResponse

    @POST("asd") // Путь тот же, но метод POST
    suspend fun fetchShuffleBatch(
        @Body request: ShuffleRequest
    ): RemoteTracksResponse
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

    override suspend fun loadShuffleBatch(token: String?, limit: Int): Result<PagedResult<Track>> = runCatching {
        val cursor = token?.toLongOrNull()
        val request = ShuffleRequest(lastShuffleIndex = cursor, batchLimit = limit)
        Log.d("RemoteAudioRepository", "Request for shuffle batch: $cursor")

        val response = musicApi.fetchShuffleBatch(request)

        Log.d(
            "RemoteAudioRepository",
            "Got: ${response.tracks.size}. Next cursor: ${response.nextCursor}. Has more: ${response.hasMore}"
        )

        if (response.tracks.isEmpty()) {
            Log.d("RemoteAudioRepository", "Tracks is empty")
        }

        val tracks = response.tracks.map { track ->
            Track(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = "",
                duration = 0,
                uri = track.sourceUrl
            )
        }
        val nextToken = if (response.hasMore) response.nextCursor?.toString() else null

        PagedResult(tracks, nextToken)
    }

    override suspend fun resetShuffleState(): Result<Boolean> = runCatching {
//        currentShuffleCursor = null
        Log.d("RemoteAudioRepository", "resetShuffleState")
        true
    }

    override suspend fun getAudioFiles(token: String?, limit: Int): Result<PagedResult<Track>> = runCatching {
        val cursor = token?.toLongOrNull()
        Log.d("RemoteAudioRepository", "Requesting ordered batch with cursor: $cursor, limit: $limit")

        val response = musicApi.fetchSongs(cursor = cursor, limit = limit)

        val tracks = response.tracks.map { track ->
            Track(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = "",
                duration = 0,
                uri = track.sourceUrl
            )
        }

        val nextToken = if (response.hasMore) response.nextCursor?.toString() else null

        PagedResult(tracks, nextToken)
    }

    override suspend fun getAudioFileById(id: Long): Result<Track?> = runCatching {
        val response = musicApi.fetchSongs()
        val track = response.tracks.find { it.id == id }
        track?.let {
            Track(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = "",
                duration = 0,
                uri = it.sourceUrl
            )
        }
    }

    override suspend fun updateAudioFile(audioFile: Track): Result<Boolean> = runCatching {
        // Обновление записи в MediaStore
        // ...
        true // заглушка
    }

    override suspend fun addAudioFile(audioFile: Track): Result<Long?> = runCatching {
        // Добавление нового файла в MediaStore
        // ...
        null // заглушка
    }

    override suspend fun deleteAudioFile(id: Long): Result<Boolean> = runCatching {
        // Удаление из MediaStore
        // ...
        true // заглушка
    }

    override suspend fun containsAudioFile(id: Long): Result<Boolean> = runCatching {
        // Проверка существования файла
        // ...
        false // заглушка
    }
}