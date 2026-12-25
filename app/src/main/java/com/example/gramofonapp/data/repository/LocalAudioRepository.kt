package com.example.gramofonapp.data.repository

import android.content.ContentResolver
import android.database.Cursor
import android.provider.MediaStore
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.repository.AudioRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


class LocalAudioRepository(
    private val contentResolver: ContentResolver
): AudioRepository {
    private val HIDDEN_FOLDERS = listOf("NTGenerateRingtone", "NTGenerateNotification")
    companion object {
        // Выносим массив колонок, чтобы не пересоздавать его каждый раз
        private val TRACK_PROJECTION = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE
        )
    }

    // Пишем Extension Function для курсора.
    // Она берет текущую строку курсора и собирает из нее Track.
    private fun Cursor.toTrack(): Track {
        val idCol = getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val albumIdCol = getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val dataCol = getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        val durationCol = getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val modifiedCol = getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
        val sizeCol = getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

        return Track(
            id = getLong(idCol),
            title = getString(titleCol),
            artist = getString(artistCol),
            album = getString(albumCol),
            albumId = getLong(albumIdCol),
            duration = getInt(durationCol),
            uri = getString(dataCol) ?: "",
            lastModified = getLong(modifiedCol),
            size = getLong(sizeCol),
        )
    }

    private fun hiddenFoldersClause(): String? =
        if (HIDDEN_FOLDERS.isEmpty()) null
        else HIDDEN_FOLDERS.joinToString(" AND ") { folder ->
            val path = folder.trim('/').replace("'", "''")  // экранирование на будущее
            "(relative_path IS NULL OR relative_path NOT LIKE '$path/%')"
        }

    override suspend fun getAudioFiles(): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val songs = mutableListOf<Track>()
            val selection = buildString {
                append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
                append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} == 0")
                append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} == 0")
                append(" AND ${MediaStore.Audio.Media.IS_ALARM} == 0")
                hiddenFoldersClause()?.let { append(" AND ").append(it) }
            }
            val sortOrder = "${MediaStore.Audio.Media.ARTIST} ASC, " +
                    "${MediaStore.Audio.Media.ALBUM} ASC, " +
                    "${MediaStore.Audio.Media.TITLE} ASC"

            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                TRACK_PROJECTION, // Используем общую константу
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    songs.add(cursor.toTrack()) // Вся магия в одной строке!
                }
            }

            songs
        }
    }

    override suspend fun getAudioFileById(id: Long): Result<Track?> = withContext(Dispatchers.IO) {
        runCatching {
            val selection = "${MediaStore.Audio.Media._ID} = ?"
            val selectionArgs = arrayOf(id.toString())

            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                TRACK_PROJECTION,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.toTrack()
                } else null
            }
        }
    }
}