package com.example.gramofonapp.data.thumbnails

import android.content.Context
import java.io.File

/**
 * Контентно-адресованное хранилище миниатюр.
 * Имя файла = <albumId>_<maxDateModified>.jpg — смена тегов меняет имя,
 * старый файл становится сиротой и вычищается reconciliation'ом.
 * Потокобезопасно: состояние = файловая система.
 */
class ThumbnailStore(context: Context) {

    val dir: File = File(context.filesDir, "thumbs").apply { mkdirs() }

    fun fileName(albumId: Long, sourceDateModified: Long): String =
        "${albumId}_${sourceDateModified}.jpg"

    fun fileFor(albumId: Long, sourceDateModified: Long): File =
        File(dir, fileName(albumId, sourceDateModified))

    /** Готовая миниатюра (length() > 0 отсеивает недописанные файлы). */
    fun existing(albumId: Long, sourceDateModified: Long): File? =
        fileFor(albumId, sourceDateModified).takeIf { it.length() > 0 }

    /** Для атомарной записи: пишем в .tmp, потом rename. */
    fun tempFile(): File = File(dir, "tmp_${System.nanoTime()}.jpg")

    fun listFiles(): List<File> = dir.listFiles()?.filter { it.isFile } ?: emptyList()
}