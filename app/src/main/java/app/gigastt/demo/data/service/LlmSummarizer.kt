package app.gigastt.demo.data.service

import android.content.Context
import app.gigastt.demo.LlmEngine
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.service.Summarizer
import app.gigastt.demo.domain.summarizer.LlmBudget
import app.gigastt.demo.domain.summarizer.SummaryPrompts
import app.gigastt.demo.domain.summarizer.SummaryVerifier
import app.gigastt.demo.domain.summarizer.TranscriptChunker
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Генерация резюме локальной LLM (llama.cpp).
 *
 * Короткая расшифровка отправляется одним запросом. Длинная режется на фрагменты
 * (TranscriptChunker), по которым последовательно обновляется текстовый протокол
 * (rolling summary), после чего строится финальное резюме. Числа сверяются
 * с исходным текстом (SummaryVerifier), при расхождении выполняется одна коррекция.
 */
class LlmSummarizer(private val context: Context) : Summarizer {

    override suspend fun summarize(
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit
    ): String {
        require(segments.isNotEmpty()) { "Пустая расшифровка" }
        val contextTokens = LlmEngine.contextTokens(context)
        val maxChars = LlmBudget.transcriptChars(contextTokens)
        val rendered = SummaryPrompts.render(segments)
        val answerTokens = LlmBudget.ANSWER_TOKENS

        if (rendered.length <= maxChars) {
            val raw = LlmEngine.generate(
                ctx = context,
                prompt = SummaryPrompts.summary(rendered),
                maxTokens = answerTokens,
                onToken = onToken
            )
            return verifyAndCorrect(raw, rendered)
        }

        val protocolLimit = if (contextTokens >= LlmBudget.CONTEXT_HIGH_RAM) 1800 else 900
        val chunkMax = (maxChars - protocolLimit).coerceAtLeast(1200)
        val chunks = TranscriptChunker.chunk(rendered.lines(), chunkMax, overlapLines = 1)
        var protocol = ""
        for (chunk in chunks) {
            coroutineContext.ensureActive()
            protocol = LlmEngine.generate(
                ctx = context,
                prompt = SummaryPrompts.protocolUpdate(protocol, chunk),
                maxTokens = 160
            ).takeLast(protocolLimit)
        }
        coroutineContext.ensureActive()
        val raw = LlmEngine.generate(
            ctx = context,
            prompt = SummaryPrompts.summaryFromProtocol(protocol),
            maxTokens = answerTokens,
            onToken = onToken
        )
        return verifyAndCorrect(raw, rendered)
    }

    private suspend fun verifyAndCorrect(summary: String, source: String): String {
        val missing = SummaryVerifier.missingNumbers(summary, source)
        if (missing.isEmpty()) return summary
        return runCatching {
            LlmEngine.generate(
                ctx = context,
                prompt = SummaryPrompts.correction(summary, missing.take(12)),
                maxTokens = LlmBudget.ANSWER_TOKENS
            )
        }.getOrDefault(summary)
    }
}
