package app.gigastt.demo

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Локальная генерация на llama.cpp (GGUF, CPU).
 *
 * Здесь только транспорт до модели: загрузка GGUF, стриминг токенов, отмена и
 * метрики. Что именно спрашивать у модели (чанкование, промпты, перепроверка) —
 * в `domain/summarizer` и `BuildSummaryUseCase`, чтобы это можно было
 * тестировать без устройства.
 *
 * CPU выбран сознательно: MLC на части прошивок (Huawei/HarmonyOS) не давал
 * ни OpenCL, ни Vulkan, а llama.cpp собирается одной командой CMake и работает
 * на любом arm64-устройстве.
 */
object LlmEngine {

    /**
     * Контекст модели. Считается по объёму ОЗУ устройства один раз за сессию:
     * на 6 ГБ телефоне 4096 токенов KV (~576 МБ) вместе с весами 2.37 ГБ
     * упираются в лимит, и система убивает процесс.
     */
    internal fun contextTokens(ctx: Context): Int = cachedContextTokens ?: run {
        val totalRamMb = runCatching {
            val am = ctx.getSystemService(android.app.ActivityManager::class.java)
            val info = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            (info.totalMem / (1024 * 1024)).toInt()
        }.getOrDefault(8_192)
        val tokens = app.gigastt.demo.domain.summarizer.LlmBudget.contextTokens(totalRamMb)
        cachedContextTokens = tokens
        android.util.Log.i("GigaStt", "RAM=${totalRamMb}МБ -> контекст LLM=$tokens токенов")
        tokens
    }

    @Volatile
    private var cachedContextTokens: Int? = null

    private val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "gigastt-llm")
    }.asCoroutineDispatcher()

    /** Хэндл нативной сессии; 0 — модель не загружена. */
    private val handleRef = AtomicLong(0L)
    private var loadedModelId: String? = null

    /**
     * Генерирует ответ на готовый промпт и возвращает текст целиком.
     * [onToken] вызывается по мере поступления токенов — для стриминга в UI.
     *
     * Вызовы сериализованы однопоточным диспетчером: llama.cpp не переносит
     * параллельные генерации в одном контексте.
     */
    suspend fun generate(
        ctx: Context,
        prompt: String,
        maxTokens: Int,
        onToken: suspend (String) -> Unit = {}
    ): String {
        val contextTokens = contextTokens(ctx)
        require(maxTokens in 1..contextTokens) { "maxTokens вне контекста: $maxTokens" }
        val handle = withContext(dispatcher) { ensureLoaded(ctx, contextTokens) }

        val result = StringBuilder()
        var tokens = 0
        val startedAt = System.nanoTime()
        var firstTokenAt = 0L

        // Нативный колбэк приходит на потоке генерации и не умеет suspend.
        // Мост — канал: колбэк кладёт токены, корутина отдаёт их вызывающему.
        val stream = Channel<String>(Channel.UNLIMITED)
        val consumer = CoroutineScope(Dispatchers.Default).launch {
            for (piece in stream) {
                if (result.isEmpty()) firstTokenAt = System.nanoTime()
                result.append(piece)
                onToken(piece)
            }
        }

        try {
            val job = currentCoroutineContext().job
            // Отмена корутины не останавливает нативный счёт — просим llama.cpp.
            val cancelHook = job.invokeOnCompletion { LlamaBridge.cancel(handle) }
            try {
                withContext(dispatcher) {
                    tokens = LlamaBridge.generate(
                        handle = handle,
                        prompt = prompt,
                        maxTokens = maxTokens,
                        temperature = TEMPERATURE,
                        topP = TOP_P,
                        repeatPenalty = REPEAT_PENALTY,
                        onToken = { piece -> stream.trySend(piece) }
                    )
                }
            } finally {
                cancelHook.dispose()
            }
            stream.close()
            consumer.join()
            currentCoroutineContext().ensureActive()
        } catch (cancelled: CancellationException) {
            LlamaBridge.cancel(handle)
            stream.close()
            consumer.cancel()
            throw cancelled
        } finally {
            val totalMs = (System.nanoTime() - startedAt) / 1_000_000
            val ttftMs = if (firstTokenAt > 0) (firstTokenAt - startedAt) / 1_000_000 else -1
            val decodeMs = if (firstTokenAt > 0) (System.nanoTime() - firstTokenAt) / 1_000_000 else 0
            val tps = if (decodeMs > 0) tokens * 1000.0 / decodeMs else 0.0
            android.util.Log.i(
                "GigaSttSpeed",
                "prompt=${prompt.length}ch gen=$tokens ttft=${ttftMs}ms total=${totalMs}ms tok/s=${"%.1f".format(tps)}"
            )
        }

        if (tokens < 0) {
            throw IllegalStateException("Генерация прервана или llama.cpp вернул ошибку.")
        }
        return result.toString().trim().ifEmpty {
            throw IllegalStateException("Модель вернула пустой ответ. Повторите попытку.")
        }
    }

    private fun ensureLoaded(ctx: Context, contextTokens: Int): Long {
        val entry = LlmStore.appEntry(ctx)
        val existing = handleRef.get()
        if (existing != 0L && loadedModelId == entry.modelId) return existing

        release()
        if (!LlamaBridge.isAvailable()) {
            throw IllegalStateException("Не загрузилась нативная библиотека llama.cpp (llamajni).")
        }
        val file = LlmStore.modelFile(ctx, entry)
        if (!file.isFile) {
            throw IllegalStateException("Веса модели не найдены — скачайте модель на экране «Загрузка моделей».")
        }
        // Больше 6 потоков на arm64 упирается в память, а не в счёт.
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        android.util.Log.i("GigaStt", "llama.cpp CPU: ${LlamaBridge.cpuFeatures()}")
        val handle = LlamaBridge.load(file.absolutePath, contextTokens, threads)
        if (handle == 0L) {
            throw IllegalStateException(
                "Не удалось загрузить модель Ruadapt Qwen3 4B (llama.cpp вернул ошибку). " +
                    "Подробности — в logcat под тегом LlamaJni."
            )
        }
        loadedModelId = entry.modelId
        handleRef.set(handle)
        return handle
    }

    /** Освобождает память при выходе из приложения. */
    fun release() {
        val handle = handleRef.getAndSet(0L)
        if (handle != 0L) runCatching { LlamaBridge.free(handle) }
        loadedModelId = null
    }

    /**
     * Низкая температура и узкий top-p: для протокола нужны точность и
     * повторяемость, а не «творчество». На 2B это заметно снижает выдумки.
     */
    private const val TEMPERATURE = 0.2f
    private const val TOP_P = 0.9f

    /** Рекомендация карточки модели: repetition_penalty 1.05. */
    private const val REPEAT_PENALTY = 1.05f
}
