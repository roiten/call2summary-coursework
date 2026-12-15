package app.gigastt.demo.domain.summarizer

/**
 * Бюджет памяти/контекста под локальную модель.
 *
 * Числа не «на глаз»: KV-cache Gemma 2 2B ≈ 0.10 МБ на токен, то есть
 * контекст 2048 стоит ~205 МБ сверх весов (Q4_K_M ≈ 1.71 ГБ).
 * На устройстве с 4 ГБ ОЗУ приложению доступно ~2 ГБ, поэтому там контекст
 * урезается вдвое — иначе Huawei-овский `AppProcessKiller` убивает процесс
 * (наблюдали на HED-LX9: «Loop Time Frame ~4.9 GiB», процесс снят).
 */
object LlmBudget {

    /** Больше 2 ГБ модели + 205 МБ KV на слабых устройствах не проходит. */
    const val CONTEXT_HIGH_RAM = 2048
    const val CONTEXT_LOW_RAM = 1024

    /** Ниже этого порога считаем устройство «малопамятным» (4 ГБ и меньше). */
    const val LOW_RAM_THRESHOLD_MB = 3_900

    /** Служебная часть промпта: системные правила + формат ответа. */
    const val PROMPT_OVERHEAD_TOKENS = 350

    /** Ответ на шаг: протокол по фрагменту. */
    const val NOTES_TOKENS = 160

    /** Ответ финальной сборки. */
    const val FINAL_TOKENS = 300

    fun contextTokens(totalRamMb: Int): Int =
        if (totalRamMb < LOW_RAM_THRESHOLD_MB) CONTEXT_LOW_RAM else CONTEXT_HIGH_RAM

    /**
     * Сколько токенов отдать под фрагмент транскрипта, чтобы промпт вместе
     * с инструкцией и ответом гарантированно поместился в контекст.
     */
    fun chunkTokens(contextTokens: Int): Int {
        val room = contextTokens - PROMPT_OVERHEAD_TOKENS - FINAL_TOKENS
        return room.coerceIn(MIN_CHUNK_TOKENS, MAX_CHUNK_TOKENS)
    }

    /** Нижняя граница: иначе фрагмент станет бессмысленно мелким. */
    const val MIN_CHUNK_TOKENS = 256

    /**
     * Верхняя граница: больше 900 токенов на фрагмент не даёт выигрыша —
     * prefill на CPU растёт линейно, а качество протокола уже не улучшается.
     */
    const val MAX_CHUNK_TOKENS = 900
}
