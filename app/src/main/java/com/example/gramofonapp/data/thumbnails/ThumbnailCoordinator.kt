package com.example.gramofonapp.data.thumbnails

import android.util.Log
import com.example.gramofonapp.data.indexing.PumpDriver
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.thumbnails.AlbumArtReconciler
import com.example.gramofonapp.domain.thumbnails.AlbumInfo
import com.example.gramofonapp.domain.thumbnails.toAlbumInfos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Точка входа: вызывается на каждый seed библиотеки, рядом с indexer.seed(). */
class ThumbnailCoordinator(
    private val lane: ThumbnailLane,
    private val store: ThumbnailStore,
) {
    private companion object {
        const val TAG = "ThumbnailCoordinator"
    }

    /** Растет после каждого burst'а с работой — сигнал VM пересчитать пути. */
    val cacheRevision: StateFlow<Int> get() = lane.cacheRevision

    fun reconcileSeed(library: List<Track>) {
        val albums = library.toAlbumInfos()
        val plan = AlbumArtReconciler.plan(albums, store)
        Log.i(TAG, "reconcile: альбомов=${albums.size}, extract=${plan.toExtract.size}, orphans=${plan.orphans.size}")
        plan.orphans.forEach { it.delete() }
        lane.enqueue(plan.toExtract)
    }

    /**
     * albumId → путь миниатюры (null = еще не извлечена).
     * Ключ — max(dateModified) по трекам альбома: тот же, что кодирует имя файла.
     */
    fun resolveAlbumPaths(library: List<Track>): Map<Long, String?> {
        val paths = mutableMapOf<Long, String?>()
        library.groupBy { it.albumId }.forEach { (albumId, tracks) ->
            val date = tracks.maxOf { it.lastModified }
            paths[albumId] = store.existing(albumId, date)?.absolutePath
        }
        return paths
    }
}