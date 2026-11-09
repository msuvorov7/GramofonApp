package com.example.gramofonapp.data.ml

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class AudioEncoder(private val context: Context) {

    private var interpreter: Interpreter? = null
    val modelVersion: String = "mobilenet_v3_distilled_v1"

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

    // Главный метод: берет путь к mp3 и возвращает вектор 512
    fun getEmbedding(audioFilePath: String): FloatArray? {
        // 1. Вырезаем 10 секунд из файла (Получаем массив из 480 000 Float)
        val pcmData = extractAudioFeatures(audioFilePath) ?: return null

        // 2. Подготавливаем входной и выходной буферы
        // TFLite ожидает массив массивов (Batch size = 1)
        val inputArray = arrayOf(pcmData)
        val outputArray = arrayOf(FloatArray(512))

        // 3. ИНФЕРЕНС!
        try {
            interpreter?.run(inputArray, outputArray)
            return outputArray[0]
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    private fun extractAudioFeatures(uriString: String): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, Uri.parse(uriString), null)

            // 1. Ищем аудио-трек
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }

            if (audioTrackIndex == -1 || format == null) return null

            extractor.selectTrack(audioTrackIndex)

            // 2. Перематываем на 30-ю секунду (или в начало, если трек короткий)
            val durationUs = format.getLong(MediaFormat.KEY_DURATION)
            val seekTimeUs = if (durationUs > 40_000_000L) 30_000_000L else 0L // 30 секунд в микросекундах
            extractor.seekTo(seekTimeUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            // 3. Настраиваем декодер
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            // 4. Читаем и декодируем
            val targetSamples = 480000 // 10 секунд при 48kHz
            val resultBuffer = FloatArray(targetSamples)
            var samplesRead = 0

            val info = MediaCodec.BufferInfo()
            var isEOS = false

            while (samplesRead < targetSamples) {
                // Подаем сжатые данные в декодер
                if (!isEOS) {
                    val inIndex = codec.dequeueInputBuffer(10000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isEOS = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Забираем раскодированный PCM из декодера
                val outIndex = codec.dequeueOutputBuffer(info, 10000)
                if (outIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outIndex)!!

                    // PCM обычно приходит в формате 16-bit Integer. Нам нужно перевести его в Float (-1.0 to 1.0)
                    // ПРЕДУПРЕЖДЕНИЕ: Этот код подразумевает, что файл 48kHz Mono.
                    // Если у тебя стерео или 44.1kHz, потребуется ресэмплинг. Для MVP пока читаем как есть.
                    val shortBuffer = buffer.asShortBuffer()
                    while (shortBuffer.hasRemaining() && samplesRead < targetSamples) {
                        val sample = shortBuffer.get()
                        resultBuffer[samplesRead] = sample / 32768.0f // Нормализация к [-1.0, 1.0]
                        samplesRead++
                    }

                    codec.releaseOutputBuffer(outIndex, false)
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Формат изменился (например, узнали точный sample_rate)
                }

                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }

            return resultBuffer

        } catch (e: Exception) {
            e.printStackTrace()
            return null
        } finally {
            codec?.stop()
            codec?.release()
            extractor.release()
        }
    }

    fun close() {
        interpreter?.close()
    }
}