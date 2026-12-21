package com.example.gramofonapp.domain.thumbnails

import com.example.gramofonapp.data.thumbnails.ThumbnailStore
import java.io.File

data class AlbumArtPlan(
    val toExtract: List<AlbumInfo>,  // нет актуальной миниатюры → в очередь
    val orphans: List<File>,         // мусор в директории → удалить
)

object AlbumArtReconciler {

    /**
     * Инвариант: для каждого альбома скана существует файл с актуальным контентным именем.
     * Любой файл в директории, не совпавший с актуальным именем — сирота
     * (удаленный альбом, старая версия после ретега, чужой мусор).
     */
    fun plan(albums: List<AlbumInfo>, store: ThumbnailStore): AlbumArtPlan {
        val neededNames = albums
            .map { store.fileName(it.albumId, it.sourceDateModified) }
            .toSet()
        val cached = store.listFiles()

        return AlbumArtPlan(
            toExtract = albums.filter { store.existing(it.albumId, it.sourceDateModified) == null },
            orphans = cached.filter { it.name !in neededNames },
        )
    }
}
