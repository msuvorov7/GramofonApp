package com.example.gramofonapp.data.repository

import android.content.ContentResolver
import android.provider.MediaStore
import android.util.Log
import com.example.gramofonapp.player.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


class LocalAudioRepository(
    private val contentResolver: ContentResolver
): AudioRepository {
    private var shuffledIds: List<Long> = emptyList()

    override suspend fun resetShuffleState(): Result<Boolean> = runCatching {
        Log.d("RemoteAudioRepository", "resetShuffleState")
        true
    }

    override suspend fun loadShuffleBatch(token: String?, limit: Int): Result<PagedResult<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val currentShuffleIndex = token?.toIntOrNull() ?: 0

            Log.d("LocalAudioRepository", "Request for shuffle batch: $currentShuffleIndex")
            if (currentShuffleIndex == 0) {
                shuffledIds = fetchAllMusicIds().shuffled()
            }

            if (currentShuffleIndex >= shuffledIds.size || shuffledIds.isEmpty()) {
                return@runCatching PagedResult(emptyList(), null)
            }

            val endIndex = minOf(currentShuffleIndex + limit, shuffledIds.size)
            val batchIds = shuffledIds.subList(currentShuffleIndex, endIndex)

            val unmappedTracks = fetchTracksByIds(batchIds)

            val tracksMap = unmappedTracks.associateBy { it.id }
            val orderedTracks = batchIds.mapNotNull { tracksMap[it] }

            val nextToken = if (endIndex < shuffledIds.size) endIndex.toString() else null
            PagedResult(orderedTracks, nextToken)
        }
    }

    private fun fetchAllMusicIds(): List<Long> {
        val mediaIds = mutableListOf<Long>()
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            while (cursor.moveToNext()) {
                mediaIds.add(cursor.getLong(idColumn))
            }
        }
        return mediaIds
    }

    private fun fetchTracksByIds(ids: List<Long>): List<Track> {
        if (ids.isEmpty()) return emptyList()

        val placeholders = ids.joinToString(",") { "?" }
        val selection = "${MediaStore.Audio.Media._ID} IN ($placeholders)"
        val selectionArgs = ids.map { it.toString() }.toTypedArray()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION
        )

        val tracks = mutableListOf<Track>()
        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                tracks.add(
                    Track(
                        id = cursor.getLong(idCol),
                        title = cursor.getString(titleCol),
                        artist = cursor.getString(artistCol),
                        album = cursor.getString(albumCol),
                        duration = cursor.getInt(durationCol),
                        uri = cursor.getString(dataCol)
                    )
                )
            }
        }
        return tracks
    }

    override suspend fun getAudioFiles(token: String?, limit: Int): Result<PagedResult<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val offset = token?.toIntOrNull() ?: 0
            val songs: MutableList<Track> = mutableListOf()
            val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DURATION
            )

            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                if (cursor.moveToPosition(offset)) {
                    val idColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleColumn: Int =
                        cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistColumn: Int =
                        cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumColumn: Int =
                        cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val dataColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    val durationColumn: Int =
                        cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                    var count = 0
                    while (count < limit && !cursor.isAfterLast) {
                        songs.add(
                            Track(
                                id = cursor.getLong(idColumn),
                                title = cursor.getString(titleColumn),
                                artist = cursor.getString(artistColumn),
                                album = cursor.getString(albumColumn),
                                duration = cursor.getInt(durationColumn),
                                uri = cursor.getString(dataColumn)
                            )
                        )
                        count++
                        cursor.moveToNext()
                    }
                }
            }

            val nextToken = if (songs.size == limit) (offset + limit).toString() else null

            PagedResult(songs, nextToken)
        }
    }

    override suspend fun getAudioFileById(id: Long): Result<Track?> = withContext(Dispatchers.IO) {
        runCatching {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DURATION
            )
            val selection = "${MediaStore.Audio.Media._ID} = ?"
            val selectionArgs = arrayOf(id.toString())

            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    Track(
                        id = id,
                        title = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)),
                        artist = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)),
                        album = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)),
                        duration = cursor.getInt(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)),
                        uri = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA))
                    )
                } else {
                    null
                }
            }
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