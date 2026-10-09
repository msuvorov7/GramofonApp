package com.example.gramofonapp.utils

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@SuppressLint("DefaultLocale")
fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}


// Асинхронно достаем картинку из файла
suspend fun fetchAlbumArt(context: Context, uriString: String): ImageBitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, Uri.parse(uriString))
        val artBytes = retriever.embeddedPicture
        if (artBytes != null) {
            val bitmap = BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
            return@withContext bitmap.asImageBitmap()
        }
    } catch (e: Exception) {
        // Игнорируем ошибки (например, если файл поврежден или нет прав)
    } finally {
        try { retriever.release() } catch (e: Exception) {}
    }
    return@withContext null
}