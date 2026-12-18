package app.gigastt.demo.data

import android.content.Context
import app.gigastt.demo.LlmStore
import app.gigastt.demo.ModelStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Однократная загрузка моделей: GigaAM + WeSpeaker (речь) и Ruadapt Qwen3 4B (резюме). */
class ModelDownloader(private val context: Context) {

    suspend fun speechReady(): Boolean = withContext(Dispatchers.IO) { ModelStore.isReady(context) }
    suspend fun llmReady(): Boolean = withContext(Dispatchers.IO) { LlmStore.isReady(context) }
    suspend fun allReady(): Boolean = speechReady() && llmReady()

    /** Качает обе модели параллельно; [onProgress] получает строку «источник, прогресс». */
    suspend fun downloadAll(onProgress: (speech: String?, llm: String?) -> Unit) {
        coroutineScope {
            val speech = async(Dispatchers.IO) {
                if (!ModelStore.isReady(context)) ModelStore.download(context) { onProgress(it, null) }
            }
            val llm = async(Dispatchers.IO) {
                if (!LlmStore.isReady(context)) LlmStore.download(context) { onProgress(null, it) }
            }
            val failures = listOf(speech, llm).mapNotNull { runCatching { it.await() }.exceptionOrNull() }
            failures.firstOrNull()?.let { throw it }
        }
        if (!speechReady()) throw IOException("Не все модели распознавания загружены. Повторите загрузку.")
        if (!llmReady()) throw IOException("Модель резюме загружена не полностью. Повторите загрузку.")
    }
}
