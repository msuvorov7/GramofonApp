package com.example.gramofonapp.domain.thumbnails

import com.example.gramofonapp.domain.models.Track

/** Альбом в терминах кэша обложек. */
data class AlbumInfo(
    val albumId: Long,
    val sourceDateModified: Long,  // max по трекам — любое изменение файла альбома инвалидирует
    val sourceUri: String,         // uri трека-донора для извлечения
)

/** Чистая группировка треков в альбомы для пайплайна. */
fun List<Track>.toAlbumInfos(): List<AlbumInfo> =
    groupBy { it.albumId }
        .map { (_, tracks) ->
            val newest = tracks.maxBy { it.lastModified }
            AlbumInfo(
                albumId = newest.albumId,
                sourceDateModified = tracks.maxOf { it.lastModified },
                sourceUri = newest.uri,
            )
        }