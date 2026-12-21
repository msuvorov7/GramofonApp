package com.example.gramofonapp.data.thumbnails

import android.graphics.*
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.palette.graphics.Palette
import com.example.gramofonapp.domain.thumbnails.AlbumInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

sealed interface ExtractResult {
    /** Реальная обложка записана. dominantColor может быть null (Palette не сработала). */
    data class Success(val dominantColor: Int?) : ExtractResult
    /** Embedded art нет или не декодируется — записан placeholder-файл. Ретрай не нужен. */
    data object NoEmbeddedArt : ExtractResult
    /** Транзиентный сбой (файл залочен, I/O). Файл не создан → следующий скан повторит попытку. */
    data class Failed(val cause: Throwable) : ExtractResult
}

/**
 * Извлекает миниатюру альбома и публикует её атомарно (tmp → rename).
 * Stateless и потокобезопасен: каждый вызов создает свой MediaMetadataRetriever.
 * Ничего не знает об очередях и статусах — только «альбом → файл на диске».
 */
class ThumbnailExtractor(private val store: ThumbnailStore) {

    companion object {
        private const val TAG = "ThumbnailExtractor"
        private const val TARGET_SIZE = 256
        private const val JPEG_QUALITY = 85
        private const val PLACEHOLDER_BG = 0xFF2A2A2E.toInt()
        private const val PLACEHOLDER_FG = 0xFF8A8A92.toInt()
    }

    suspend fun extract(album: AlbumInfo): ExtractResult = withContext(Dispatchers.IO) {
        val tmp = store.tempFile()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(album.sourceUri) // DATA-путь; при переходе на content-uri — setDataSource(context, uri)
            val raw = retriever.embeddedPicture

            val result = if (raw != null) {
                writeRealThumb(raw, tmp)
            } else {
                writePlaceholderThumb(tmp)
            }

            // Атомарная публикация: rename в пределах одной директории
            val final = store.fileFor(album.albumId, album.sourceDateModified)
            if (!tmp.renameTo(final)) {
                return@withContext ExtractResult.Failed(
                    IllegalStateException("rename failed: ${tmp.name} -> ${final.name}")
                )
            }
            result
        } catch (t: Throwable) {
            Log.w(TAG, "Extract failed: album=${album.albumId}", t)
            ExtractResult.Failed(t)
        } finally {
            retriever.release()
            tmp.delete() // безопасно: после успешного rename файл уже не существует
        }
    }

    // ---------- real art ----------

    private fun writeRealThumb(raw: ByteArray, out: File): ExtractResult {
        // 1. Bounds-only декод: узнаем размер, не выделяя пиксели
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return writePlaceholderThumb(out) // байты есть, картинки нет — трактуем как NoEmbeddedArt
        }

        // 2. inSampleSize — декод сразу в ~целевом размере, гигантские обложки не убивают память
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_SIZE)
        }
        val src = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return writePlaceholderThumb(out)

        // 3. CenterCrop в квадрат TARGET_SIZE (без искажения пропорций)
        val thumb = centerCrop(src, TARGET_SIZE)

        // 4. Dominant color — почти бесплатно, раз декод уже сделан
        val dominant = try {
            Palette.from(thumb).generate()?.getDominantColor(0).takeIf { it != 0 }
        } catch (t: Throwable) {
            null
        }

        val ok = thumb.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out.outputStream())
        return if (ok) ExtractResult.Success(dominant) else ExtractResult.Failed(IOException("compress failed"))
    }

    // ---------- placeholder (решение B: файл вместо ветвления в UI) ----------

    private fun writePlaceholderThumb(out: File): ExtractResult {
        val bmp = Bitmap.createBitmap(TARGET_SIZE, TARGET_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(PLACEHOLDER_BG)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PLACEHOLDER_FG
            textAlign = Paint.Align.CENTER
            textSize = TARGET_SIZE * 0.45f
        }
        val x = TARGET_SIZE / 2f
        val baseline = TARGET_SIZE / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText("\u266A", x, baseline, paint) // ♪

        val ok = bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out.outputStream())
        bmp.recycle()
        return if (ok) ExtractResult.NoEmbeddedArt else ExtractResult.Failed(IOException("placeholder compress failed"))
    }
}

// ---------- чистые функции: покрываются unit-тестами без Android ----------

/** Степень даунсемпла, чтобы декод вышел в [target, 2*target) по меньшей стороне. */
internal fun computeInSampleSize(width: Int, height: Int, target: Int): Int {
    var sampleSize = 1
    var half = min(width, height) / 2
    while (half / sampleSize >= target && half / sampleSize >= 1) {
        sampleSize *= 2
    }
    return sampleSize
}

/** Квадрат [target]×[target] по центру исходника (crop без искажений). */
internal fun centerCropBounds(width: Int, height: Int, target: Int): Rect {
    val scale = max(target.toFloat() / width, target.toFloat() / height)
    val cropW = (target / scale).toInt().coerceAtMost(width)
    val cropH = (target / scale).toInt().coerceAtMost(height)
    val left = (width - cropW) / 2
    val top = (height - cropH) / 2
    return Rect(left, top, left + cropW, top + cropH)
}

private fun centerCrop(src: Bitmap, target: Int): Bitmap {
    val rect = centerCropBounds(src.width, src.height, target)
    val cropped = Bitmap.createBitmap(src, rect.left, rect.top, rect.width(), rect.height())
    return if (cropped.width == target && cropped.height == target) cropped
    else Bitmap.createScaledBitmap(cropped, target, target, true)
}