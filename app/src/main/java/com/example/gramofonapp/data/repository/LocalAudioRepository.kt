package com.example.gramofonapp.data.repository

import android.content.ContentResolver
import android.provider.MediaStore
import com.example.gramofonapp.data.model.AudioFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


class LocalAudioRepository(
    private val contentResolver: ContentResolver
): AudioRepository {
    override suspend fun getAudioFiles(): List<AudioFile> = withContext(Dispatchers.IO) {
        val songs: MutableList<AudioFile> = mutableListOf()
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DURATION
        )

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            null
        )?.use{ cursor ->
            while (cursor.moveToNext()) {
                val idColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val dataColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val nameColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationColumn: Int = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                songs.add(
                    AudioFile(
                        id = cursor.getLong(idColumn),
                        title = cursor.getString(titleColumn),
                        artist = cursor.getString(artistColumn),
                        album = cursor.getString(albumColumn),
                        duration = cursor.getInt(durationColumn),
                        uri = cursor.getString(dataColumn)
                    )
                )
            }
        }

        songs.sortedBy { it.title }
    }

    override suspend fun getAudioFileById(id: Long): AudioFile? = withContext(Dispatchers.IO) {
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
                AudioFile(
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