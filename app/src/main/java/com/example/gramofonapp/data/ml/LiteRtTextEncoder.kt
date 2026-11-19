package com.example.gramofonapp.data.ml

import android.content.Context
import android.util.Log
import com.example.gramofonapp.domain.player.vibesearch.TextEmbedder
import com.example.gramofonapp.utils.DispatcherProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Чистая реализация TextEmbedder над LiteRT.
 * Гарантии:
 *  — lazy init: модель грузится при первом embed()/warmUp(), не в конструкторе;
 *  — потокобезопасность: инференс сериализован Mutex'ом (Interpreter не потокобезопасен),
 *    отмена корутины эффективна между вызовами, но не посреди инференса — так задумано;
 *  — никаких golden-тестов и SHA-проверок в hot path: верификация ассетов —
 *    зона CI/инструментированных тестов, не прод-инициализации.
 *
 * Контракт входов проверен golden-тестом на устройстве (см. историю Vibe Search):
 * порядок строго [input_ids, attention_mask], выход [1, 512].
 * Рантайм — com.google.ai.edge.litert:litert:1.4.0.
 */
class LiteRtTextEncoder(
    context: Context,
    private val dispatchers: DispatcherProvider,
    private val numThreads: Int = 2,
) : TextEmbedder {

    private val appContext = context.applicationContext
    private val loadMutex = Mutex()
    private val inferMutex = Mutex()

    @Volatile private var interpreter: Interpreter? = null

    override suspend fun embed(text: String): FloatArray? {
        if (text.isBlank()) return null
        return withContext(dispatchers.default) {
            inferMutex.withLock {
                try {
                    runInference(text)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "embed failed for '${text.take(32)}'", t)
                    null
                }
            }
        }
    }

    /** Прогрев вне пользовательского пути: грузит модель и словарь заранее. */
    suspend fun warmUp() {
        ensureLoaded()
    }

    override fun close() {
        interpreter?.close()
        interpreter = null
    }

    private suspend fun ensureLoaded(): Interpreter = interpreter ?: loadMutex.withLock {
        interpreter ?: withContext(Dispatchers.IO) { loadModel() }.also { interpreter = it }
    }

    private suspend fun runInference(text: String): FloatArray? {
        val interpreter = ensureLoaded()
        val tokenizer = requireNotNull(tokenizerRef) { "Tokenizer must be loaded with model" }

        val input = tokenizer.encode(text)
        val output = arrayOf(FloatArray(OUTPUT_DIM))
        interpreter.runForMultipleInputsOutputs(
            arrayOf<Any>(arrayOf(input.ids), arrayOf(input.mask)),  // порядок входов критичен!
            mapOf(0 to output),
        )
        val vector = output[0]
        if (vector.size != OUTPUT_DIM) {
            Log.w(TAG, "Unexpected output dim: ${vector.size}, expected $OUTPUT_DIM")
            return null
        }
        return vector
    }

    private fun loadModel(): Interpreter {
        val vocab = appContext.assets.open(VOCAB_ASSET).bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }
                .withIndex().associate { (index, token) -> token to index }
        }
        // Токенизатор публикуем до интерпретатора: запись interpreter — volatile-гейт.
        tokenizerRef = WordPieceTokenizer(vocab)

        val afd = appContext.assets.openFd(MODEL_ASSET)
        val mapped: MappedByteBuffer = FileInputStream(afd.fileDescriptor).channel.map(
            FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength,
        )
        return Interpreter(mapped, Interpreter.Options().apply { this.numThreads = numThreads })
    }

    @Volatile private var tokenizerRef: WordPieceTokenizer? = null

    private companion object {
        const val TAG = "LiteRtTextEncoder"
        const val MODEL_ASSET = "text_student_quantized.tflite"
        const val VOCAB_ASSET = "vocab.txt"
        const val OUTPUT_DIM = 512
    }
}
