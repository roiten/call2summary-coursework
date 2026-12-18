package app.gigastt.demo.data

import android.content.Context
import app.gigastt.demo.LlmEngine
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.service.Summarizer
import app.gigastt.demo.domain.summarizer.LlmBudget
import app.gigastt.demo.domain.summarizer.SummaryPrompts

/** Резюме одним запросом к [LlmEngine]; слишком длинная расшифровка обрезается по бюджету контекста. */
class LlmSummarizer(private val context: Context) : Summarizer {

    override suspend fun summarize(
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit
    ): String {
        require(segments.isNotEmpty()) { "Пустая расшифровка" }
        val limit = LlmBudget.transcriptChars(LlmEngine.contextTokens(context))
        val transcript = SummaryPrompts.render(segments).take(limit)
        return LlmEngine.generate(context, SummaryPrompts.summary(transcript), LlmBudget.ANSWER_TOKENS, onToken)
    }
}
