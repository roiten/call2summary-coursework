package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.summarizer.SummaryFormatter
import app.gigastt.demo.domain.summarizer.SummaryPrompts
import app.gigastt.demo.domain.summarizer.SummaryVerifier
import app.gigastt.demo.domain.summarizer.TokenEstimator
import app.gigastt.demo.domain.summarizer.TranscriptChunker

/** Генерация: (промпт, лимит токенов, колбэк токенов) → текст. */
private typealias Generate =
    suspend (prompt: String, maxTokens: Int, onToken: suspend (String) -> Unit) -> String

/**
 * Строит резюме длинного разговора по схеме **rolling summary**.
 *
 * Почему не «одним запросом»: 15–20 тыс. токенов не влезают ни в память
 * (KV-cache ≈ 0.10 МБ на токен), ни в `n_ctx` модели. Поэтому транскрипт режется
 * на фрагменты, а состояние переносится не KV-кэшем, а текстом протокола —
 * память постоянна и не зависит от длины записи:
 *
 * ```
 * протокол = ""
 * для каждого фрагмента:  протокол = LLM(протокол + фрагмент)
 * итог = LLM(протокол)   + перепроверка чисел
 * ```
 *
 * Движок передаётся лямбдой `generate`, поэтому use case не знает ни про
 * llama.cpp, ни про JNI — тестируется на фейке без устройства.
 */
class BuildSummaryUseCase(
    private val chunker: TranscriptChunker = TranscriptChunker()
) {

    /** Прогресс по фрагментам: UI обязан его показывать, иначе ожидание «висит». */
    data class Progress(val done: Int, val total: Int)

    data class Result(
        val text: String,
        val chunks: Int,
        /** Числа из резюме, которых нет в источнике (должно быть пусто). */
        val unsupportedNumbers: List<String>,
        /** Понадобился ли корректирующий проход. */
        val corrected: Boolean
    )

    suspend operator fun invoke(
        segments: List<TranscriptSegment>,
        generate: Generate,
        onProgress: suspend (Progress) -> Unit = {},
        onToken: suspend (String) -> Unit = {}
    ): Result {
        require(segments.isNotEmpty()) { "Пустая расшифровка" }

        val chunks = chunker.chunk(segments)

        // Короткий разговор: один проход сразу в итог — экономит целый вызов модели.
        if (chunks.size <= 1) {
            val transcript = chunks.firstOrNull()?.text ?: TranscriptChunker.render(segments)
            onProgress(Progress(0, 1))
            val draft = generate(SummaryPrompts.finalFromTranscript(transcript), MAX_FINAL_TOKENS, onToken)
            onProgress(Progress(1, 1))
            return finalize(draft, transcript, chunks = 1, generate = generate)
        }

        // Длинный разговор: пошаговое обновление протокола, затем сборка.
        var notes = ""
        chunks.forEachIndexed { index, chunk ->
            // Протокол нормализуем на каждом шаге: иначе мусор от предыдущего
            // фрагмента размножается в следующем.
            notes = SummaryFormatter.format(
                generate(SummaryPrompts.noteUpdate(notes, chunk.text), MAX_NOTES_TOKENS) {}
            )
            onProgress(Progress(index + 1, chunks.size))
        }
        val draft = generate(SummaryPrompts.finalFromNotes(notes), MAX_FINAL_TOKENS, onToken)
        return finalize(draft, notes, chunks = chunks.size, generate = generate)
    }

    /**
     * Нормализует ответ и проверяет его по трём критериям: формат, числа, наполненность.
     * Если что-то не так — **один** корректирующий проход.
     */
    private suspend fun finalize(
        draft: String,
        source: String,
        chunks: Int,
        generate: Generate
    ): Result {
        val formatted = SummaryFormatter.format(draft)
        val problems = SummaryFormatter.problems(formatted, source)
        if (problems.isEmpty()) {
            return Result(formatted, chunks, emptyList(), corrected = false)
        }

        val fixed = runCatching {
            generate(SummaryPrompts.correctSummary(formatted, source, problems), MAX_FINAL_TOKENS, {})
        }.getOrNull()?.trim().orEmpty()

        if (fixed.isEmpty()) {
            // Коррекция не удалась — отдаём хотя бы приведённый к формату черновик.
            return Result(
                formatted,
                chunks,
                SummaryVerifier.unsupportedNumbers(formatted, source),
                corrected = false
            )
        }
        val fixedFormatted = SummaryFormatter.format(fixed)
        return Result(
            fixedFormatted,
            chunks,
            SummaryVerifier.unsupportedNumbers(fixedFormatted, source),
            corrected = true
        )
    }

    companion object {
        /** Протокол на фрагмент: 4 раздела × ~2 пункта. */
        const val MAX_NOTES_TOKENS = 160

        /** Итог: 4 раздела по 2–3 пункта — 300 токенов с запасом. */
        const val MAX_FINAL_TOKENS = 300

        /** Служебная часть промпта (инструкции + формат ответа). */
        const val PROMPT_OVERHEAD_TOKENS = 350

        /** Проверка, что фрагмент + инструкции + ответ помещаются в контекст. */
        fun fitsContext(
            chunkTokens: Int,
            contextTokens: Int,
            answerTokens: Int = MAX_NOTES_TOKENS
        ): Boolean = chunkTokens + PROMPT_OVERHEAD_TOKENS + answerTokens <= contextTokens

        /** Оценка токенов текста — для логов и тестов. */
        fun estimateTokens(text: String): Int = TokenEstimator.estimate(text)
    }
}
