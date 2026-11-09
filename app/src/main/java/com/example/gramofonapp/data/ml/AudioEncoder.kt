package com.example.gramofonapp.data.ml

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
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
    @RequiresApi(Build.VERSION_CODES.Q)
    fun getEmbedding(audioFilePath: String): FloatArray? {
        val totalStart = System.currentTimeMillis()

        // 1. Вырезаем 10 секунд из файла (Получаем массив из 480 000 Float)
        val extStart = System.currentTimeMillis()
        val pcmData = extractAudioFeatures(audioFilePath) ?: return null
        val extTime = System.currentTimeMillis() - extStart

        // 2. Подготавливаем входной и выходной буферы
        // TFLite ожидает массив массивов (Batch size = 1)
        val infStart = System.currentTimeMillis()
        val inputArray = arrayOf(pcmData)
        val outputArray = arrayOf(FloatArray(512))

        // 3. ИНФЕРЕНС!
        try {
            interpreter?.run(inputArray, outputArray)

            val infTime = System.currentTimeMillis() - infStart
            val totalTime = System.currentTimeMillis() - totalStart

            // Выводим красивый лог
            Log.d("ML_Profiler", "Track processed in ${totalTime}ms (Extract: ${extTime}ms, TFLite: ${infTime}ms)")

            return outputArray[0]
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun extractAudioFeatures(uriString: String): FloatArray? {
        val tInitStart = System.currentTimeMillis()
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

            // Узнаем, сколько каналов в файле (Моно или Стерео)
            val channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 2)

            extractor.selectTrack(audioTrackIndex)

            // 2. Перематываем на 30-ю секунду (или в начало, если трек короткий)
            val durationUs = format.getLong(MediaFormat.KEY_DURATION)
            val seekTimeUs = if (durationUs > 40_000_000L) 30_000_000L else 0L // 30 секунд в микросекундах

            val tInitEnd = System.currentTimeMillis()

            val tSeekStart = System.currentTimeMillis()
            extractor.seekTo(seekTimeUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val tSeekEnd = System.currentTimeMillis()

            // 3. Настраиваем декодер
            val tCodecInitStart = System.currentTimeMillis()
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val tCodecInitEnd = System.currentTimeMillis()

            // Нам нужно 480 000 сэмплов (для 48kHz).
            // ВАЖНО: Если трек стерео, из кодека вылезет в 2 раза больше данных!
            val targetMonoSamples = 480000
            val resultBuffer = FloatArray(targetMonoSamples)
            var monoSamplesRead = 0

            val info = MediaCodec.BufferInfo()
            var isEOS = false

            // Предварительно выделяем массив для чтения из буфера (чтобы не создавать его в цикле)
            // Берем с запасом на стерео (10000 сэмплов на канал)
            val tempShortArray = ShortArray(20000)
            var firstBufferTimeMs = -1L
            val tDecodeStart = System.currentTimeMillis()

            // --- ПЕРЕМЕННЫЕ МИКРО-ПРОФАЙЛЕРА ---
            var waitInTime = 0L
            var waitOutTime = 0L
            var workTime = 0L
            var tryAgainOutCount = 0

            while (monoSamplesRead < targetMonoSamples) {
                // Замеряем ожидание ВХОДНОГО буфера
                val tWaitInStart = System.nanoTime()
                if (!isEOS) {
                    val inIndex = codec.dequeueInputBuffer(10000)
                    waitInTime += (System.nanoTime() - tWaitInStart)

                    if (inIndex >= 0) {
                        val tWorkStart = System.nanoTime() // Замеряем работу с I/O
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isEOS = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        workTime += (System.nanoTime() - tWorkStart)
                    }
                } else {
                    waitInTime += (System.nanoTime() - tWaitInStart)
                }

                // Замеряем ожидание ВЫХОДНОГО буфера
                val tWaitOutStart = System.nanoTime()
                // Забираем раскодированный PCM из декодера
                val outIndex = codec.dequeueOutputBuffer(info, 10000)
                waitOutTime += (System.nanoTime() - tWaitOutStart)

                if (outIndex >= 0) {
                    if (firstBufferTimeMs == -1L) {
                        firstBufferTimeMs = System.currentTimeMillis() - tDecodeStart
                    }
                    val tWorkStart = System.nanoTime() // Замеряем работу по даунмиксу (наш Kotlin-код)
                    val buffer = codec.getOutputBuffer(outIndex)!!

                    // PCM обычно приходит в формате 16-bit Integer. Нам нужно перевести его в Float (-1.0 to 1.0)
                    // ПРЕДУПРЕЖДЕНИЕ: Этот код подразумевает, что файл 48kHz Mono.
                    // Если у тебя стерео или 44.1kHz, потребуется ресэмплинг. Для MVP пока читаем как есть.
                    val shortBuffer = buffer.asShortBuffer()

                    val availableShorts = shortBuffer.remaining()
                    // Читаем всё в наш переиспользуемый массив
                    if (availableShorts > tempShortArray.size) {
                        // Если буфер кодека вдруг огромный, читаем кусками
                        shortBuffer.get(tempShortArray, 0, tempShortArray.size)
                    } else {
                        shortBuffer.get(tempShortArray, 0, availableShorts)
                    }

                    val shortsRead = availableShorts.coerceAtMost(tempShortArray.size)

                    // --- ОПТИМИЗИРОВАННЫЙ ЦИКЛ С DOWNMIX ДО МОНО ---
                    if (channelCount == 1) {
                        // Чистое Моно
                        val toProcess = shortsRead.coerceAtMost(targetMonoSamples - monoSamplesRead)
                        for (i in 0 until toProcess) {
                            resultBuffer[monoSamplesRead++] = tempShortArray[i] * 0.000030517578f
                        }
                    } else {
                        // Стерео (или больше). Усредняем левый и правый каналы!
                        // Шагаем по 2 сэмпла за раз (Левый, Правый)
                        val toProcessPairs =
                            (shortsRead / 2).coerceAtMost(targetMonoSamples - monoSamplesRead)
                        var j = 0
                        for (i in 0 until toProcessPairs) {
                            val left = tempShortArray[j].toFloat()
                            val right = tempShortArray[j + 1].toFloat()
                            // (left + right) / 2 * (1/32768)
                            resultBuffer[monoSamplesRead++] = (left + right) * 0.000015258789f
                            j += 2
                        }
                    }

                    codec.releaseOutputBuffer(outIndex, false)
                    workTime += (System.nanoTime() - tWorkStart)
                } else if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    // Кодек говорит "подожди, я еще считаю"
                    tryAgainOutCount++
                }

                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            val tDecodeEnd = System.currentTimeMillis()

//            Log.d("ML_Profiler_Ext", """
//                Extract details:
//                - Init (Extractor): ${tInitEnd - tInitStart} ms
//                - Seek: ${tSeekEnd - tSeekStart} ms
//                - Codec Init: ${tCodecInitEnd - tCodecInitStart} ms
//                - Decode Loop: ${tDecodeEnd - tDecodeStart} ms (First buffer took: $firstBufferTimeMs ms)
//                --- codec PROFILER ---
//                - Wait IN: ${waitInTime / 1_000_000} ms
//                - Wait OUT: ${waitOutTime / 1_000_000} ms (TryAgain: ${tryAgainOutCount})
//                - Work (Kotlin): ${workTime / 1_000_000} ms
//            """.trimIndent())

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