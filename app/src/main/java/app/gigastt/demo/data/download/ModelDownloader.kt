package app.gigastt.demo.data.download

import android.content.Context
import app.gigastt.demo.HttpFetch
import app.gigastt.demo.LlmStore
import app.gigastt.demo.ModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Единая точка загрузки всех весов: GigaAM + WeSpeaker (распознавание)
 * и GGUF языковой модели (резюме). Загрузка идёт параллельно и докачивается.
 */
class ModelDownloader(private val context: Context) {

    suspend fun speechReady(): Boolean = withContext(Dispatchers.IO) {
        ModelStore.isReady(context)
    }

    suspend fun llmReady(): Boolean = withContext(Dispatchers.IO) {
        LlmStore.isReady(context)
    }

    suspend fun allReady(): Boolean = speechReady() && llmReady()

    /** Доля уже скачанных файлов распознавания на диске (0..1). */
    fun speechProgressOnDisk(): Float = ModelStore.progressOnDisk(context)

    /** Доля уже скачанного файла языковой модели на диске (0..1). */
    fun llmProgressOnDisk(): Float = LlmStore.progressOnDisk(context)

    /** Закрывает активные HTTP-соединения, чтобы отмена сработала без ожидания таймаута. */
    fun cancelActiveDownload() {
        HttpFetch.cancelActive()
    }

    /**
     * [onProgress] вызывается с двумя аргументами: ключ модели ("speech"/"llm")
     * и текст прогресса. [isActive] позволяет кооперативно отменить загрузку.
     */
    suspend fun downloadAll(
        isActive: () -> Boolean = { true },
        onProgress: (String, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            coroutineScope {
                val speech = async {
                    val childJob = coroutineContext[Job]
                    val active = { isActive() && childJob?.isActive != false }
                    if (!ModelStore.isReady(context)) {
                        runInterruptible {
                            ModelStore.download(
                                ctx = context,
                                onProgress = { message -> onProgress("speech", message) },
                                isActive = active
                            )
                        }
                    }
                }
                val llm = async {
                    val childJob = coroutineContext[Job]
                    val active = { isActive() && childJob?.isActive != false }
                    if (!LlmStore.isReady(context)) {
                        runInterruptible {
                            LlmStore.download(
                                ctx = context,
                                onProgress = { message -> onProgress("llm", message) },
                                isActive = active
                            )
                        }
                    }
                }
                speech.await()
                llm.await()
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            cancelActiveDownload()
            throw cancelled
        } catch (error: Throwable) {
            // Ошибку пользователю показываем в понятном виде на уровне ViewModel.
            throw error
        }
        coroutineContext.ensureActive()
        if (!ModelStore.isReady(context)) {
            throw IOException("Не все модели распознавания загружены. Нажмите «Повторить», чтобы докачать.")
        }
        if (!LlmStore.isReady(context)) {
            throw IOException("Модель резюме загружена не полностью. Нажмите «Повторить», чтобы докачать.")
        }
    }

    /** Суммарный объём весов в байтах для подписей и прогресса. */
    fun totalSizeBytes(): Long {
        val speech = ModelStore.totalBytes()
        val llmMb = llmSizeMb()
        val llm = if (llmMb > 0) llmMb * 1024 * 1024 else 2263L * 1024 * 1024
        return speech + llm
    }

    fun speechSizeMb(): Long = (ModelStore.totalBytes() / (1024 * 1024)).coerceAtLeast(1L)

    fun llmSizeMb(): Long = runCatching { LlmStore.sizeMb(context) }
        .getOrDefault(0L)
        .let { if (it > 0) it else 2263L }
}
