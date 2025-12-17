package com.example.gramofonapp.data.repository

import android.provider.MediaStore
import android.content.Context
import com.example.gramofonapp.data.audio.AudioFile


class AudioRepository() {
    fun getAudioFiles(applicationContext: Context): MutableList<AudioFile> {
        val songs: MutableList<AudioFile> = ArrayList()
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

        applicationContext.contentResolver.query(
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

        return songs.sortedBy { it.title } as MutableList<AudioFile>
    } 
}