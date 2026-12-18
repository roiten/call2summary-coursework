package app.gigastt.demo.domain.summarizer

/** Бюджет контекста локальной модели по объёму ОЗУ. */
object LlmBudget {
    const val CONTEXT_HIGH_RAM = 4096
    const val CONTEXT_MID_RAM = 2048
    const val HIGH_RAM_THRESHOLD_MB = 7_000

    /** Служебная часть промпта и ответ модели. */
    const val PROMPT_OVERHEAD_TOKENS = 600
    const val ANSWER_TOKENS = 240

    /** Токен русского текста ≈ 3 символа. */
    const val CHARS_PER_TOKEN = 3

    fun contextTokens(totalRamMb: Int): Int =
        if (totalRamMb >= HIGH_RAM_THRESHOLD_MB) CONTEXT_HIGH_RAM else CONTEXT_MID_RAM

    fun transcriptChars(contextTokens: Int): Int =
        (contextTokens - PROMPT_OVERHEAD_TOKENS - ANSWER_TOKENS) * CHARS_PER_TOKEN
}
