package com.example.gramofonapp.data.ml

import android.content.Context
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel


/**
 * Инференс эмбеддингов: PCM (моно 48 кГц, ровно [dim] сэмплов) -> вектор [dim].
 * НЕ потокобезопасен (TFLite Interpreter): строго один потребитель за раз —
 * это контракт, который обеспечивает StreamingIndexer (шаг 3).
 */
interface EmbeddingModel {
    val modelVersion: String
    val dim: Int
    fun getEmbedding(pcm: FloatArray): FloatArray?
    fun close()
}

class TFLiteEmbeddingModel(context: Context) : EmbeddingModel {
    private var interpreter: Interpreter? = null
    override val modelVersion: String = "mobilenet_v3_distilled_v1"
    override val dim: Int = 512

    init {
        // Загружаем TFLite модель из assets прямо в память
        val assetFileDescriptor = context.assets.openFd("student_model_e2e.tflite")
        val fileInputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = fileInputStream.channel
        val startOffset = assetFileDescriptor.startOffset
        val declaredLength = assetFileDescriptor.declaredLength
        val mappedByteBuffer: MappedByteBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)

        // Инициализируем интерпретатор TFLite (можно добавить делегат NNAPI для ускорения)
        val options = Interpreter.Options().apply {
            numThreads = 4 // Используем 4 ядра CPU
        }
        interpreter = Interpreter(mappedByteBuffer, options)
    }

    override fun getEmbedding(pcm: FloatArray): FloatArray? {
        val totalStart = System.currentTimeMillis()

        val inputArray = arrayOf(pcm)
        val outputArray = arrayOf(FloatArray(512))
        return try {
            interpreter?.run(inputArray, outputArray)

            val totalTime = System.currentTimeMillis() - totalStart

            Log.d("ML_Profiler", "Track processed TFLite: ${totalTime}ms")

            outputArray[0]
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    override fun close() {
        interpreter?.close()
    }
}