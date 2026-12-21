package com.example.gramofonapp.utils

import android.util.Log
import com.example.gramofonapp.data.thumbnails.ThumbnailExtractor
import com.example.gramofonapp.data.thumbnails.ThumbnailStore
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.thumbnails.AlbumArtReconciler
import com.example.gramofonapp.domain.thumbnails.toAlbumInfos

class ThumbnailSmokeTest(
    private val repository: AudioRepository,
    private val store: ThumbnailStore,
    private val extractor: ThumbnailExtractor,
) {
    suspend fun run(limit: Int = 5) {
        val tracks = repository.getAudioFiles().getOrThrow()
        val albums = tracks.toAlbumInfos()
        Log.i("ThumbSmoke", "Треков: ${tracks.size}, альбомов: ${albums.size}")

        val plan = AlbumArtReconciler.plan(albums, store)
        Log.i("ThumbSmoke", "Plan: extract=${plan.toExtract.size}, orphans=${plan.orphans.size}")

        val results = plan.toExtract.take(limit).map { album ->
            val res = extractor.extract(album)
            val f = store.fileFor(album.albumId, album.sourceDateModified)
            "album=${album.albumId} -> $res, file=${f.name} (${f.length()} bytes)"
        }
        results.forEach { Log.i("ThumbSmoke", it) }
    }
}