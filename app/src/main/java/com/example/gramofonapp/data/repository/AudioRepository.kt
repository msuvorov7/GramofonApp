package com.example.gramofonapp.data.repository

import android.content.ContentResolver
import android.provider.MediaStore
import com.example.gramofonapp.data.audio.AudioFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


class AudioRepository(
    private val contentResolver: ContentResolver
) {
    suspend fun getAudioFiles(): List<AudioFile> = withContext(Dispatchers.IO) {
        val songs: MutableList<AudioFile> = mutableListOf<AudioFile>()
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
}