package com.example.gramofonapp.utils

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioCoverRequest(val uriString: String)

class AudioAlbumArtFetcher(
    private val request: AudioCoverRequest,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(options.context, Uri.parse(request.uriString))
            val artBytes = retriever.embeddedPicture
            if (artBytes != null) {
                // Превращаем байты в Bitmap, а затем в Drawable, который понимает Coil
                val bitmap = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
                val drawable = BitmapDrawable(options.context.resources, bitmap)

                return@withContext DrawableResult(
                    drawable = drawable,
                    isSampled = false,
                    dataSource = DataSource.DISK
                )
            }
        } catch (e: Exception) {
            // Игнорируем ошибки чтения
        } finally {
            try { retriever.release() } catch (e: Exception) {}
        }
        return@withContext null
    }

    // Фабрика, которая говорит Coil парсить обложку
    class Factory : Fetcher.Factory<AudioCoverRequest> {
        override fun create(data: AudioCoverRequest, options: Options, imageLoader: coil.ImageLoader): Fetcher {
            return AudioAlbumArtFetcher(data, options)
        }
    }
}
