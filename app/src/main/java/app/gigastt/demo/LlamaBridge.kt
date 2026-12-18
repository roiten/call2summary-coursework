package app.gigastt.demo

/**
 * Колбэк из нативного кода llama.cpp: приходит на поток генерации.
 * Регистрируется JNI-мостом по имени класса в `JNI_OnLoad`.
 */
interface LlamaCallback {
    fun onToken(piece: String)
}

/**
 * Тонкая JNI-обёртка над `llama.cpp` (см. app/src/main/cpp/llama_jni.cpp).
 *
 * Держим здесь только вызовы, а политику (промпт, метрики, отмена через корутины)
 * — в [LlmEngine]. Раньше на этом месте был MLC LLM: он требовал собранный под
 * конкретную модель рантайм и на Huawei не давал ни OpenCL, ни Vulkan, а CPU
 * собирается одной командой и предсказуемо работает на всех устройствах.
 */
internal object LlamaBridge {
    /** Библиотека грузится один раз; без неё LLM не работает. */
    const val LIBRARY = "llamajni"

    @Volatile
    private var loaded: Boolean? = null

    fun isAvailable(): Boolean = load()

    private fun load(): Boolean {
        loaded?.let { return it }
        synchronized(this) {
            loaded?.let { return it }
            val ok = runCatching { System.loadLibrary(LIBRARY) }.isSuccess
            loaded = ok
            return ok
        }
    }

    /** Загружает GGUF. Возвращает хэндл или 0 при ошибке (подробности — в logcat). */
    fun load(modelPath: String, contextTokens: Int, threads: Int): Long {
        if (!load()) return 0L
        return nativeLoad(modelPath, contextTokens, threads)
    }

    /** Фичи CPU, с которыми собран ggml: проверка, что dotprod включён. */
    fun cpuFeatures(): String = if (load()) nativeCpuFeatures() else "native unavailable"

    fun free(handle: Long) {
        if (handle != 0L) nativeFree(handle)
    }

    /** Просит нативную генерацию остановиться; безопасно звать из другого потока. */
    fun cancel(handle: Long) {
        if (handle != 0L) nativeCancel(handle)
    }

    /** Генерирует ответ; [onToken] — поток генерации. Возвращает число токенов. */
    fun generate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        repeatPenalty: Float = 1.05f,
        onToken: (String) -> Unit
    ): Int = nativeGenerate(
        handle,
        prompt,
        maxTokens,
        temperature,
        topP,
        repeatPenalty,
        object : LlamaCallback {
            override fun onToken(piece: String) = onToken(piece)
        }
    )

    private external fun nativeLoad(modelPath: String, contextTokens: Int, threads: Int): Long
    private external fun nativeFree(handle: Long)
    private external fun nativeCancel(handle: Long)
    private external fun nativeGenerate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        repeatPenalty: Float,
        callback: LlamaCallback
    ): Int
    private external fun nativeCpuFeatures(): String
}
