package app.gigastt.demo.domain.summarizer

import app.gigastt.demo.domain.model.TranscriptSegment

/** Один фрагмент транскрипта, который подаётся в модель отдельным запросом. */
data class TranscriptChunk(
    val index: Int,
    val segments: List<TranscriptSegment>,
    val estimatedTokens: Int,
    /** Реплики фрагмента в формате промпта: «Собеседник 1: текст». */
    val text: String
)

/**
 * Режет транскрипт на фрагменты, помещающиеся в контекст модели.
 *
 * Правила:
 * - реплика **никогда** не рвётся между фрагментами (иначе теряется смысл и спикер);
 * - перекрытие в [overlapTokens] токенов сохраняет связь на стыке;
 * - слишком длинная одиночная реплика режется по словам.
 *
 * Это обязательный шаг, а не оптимизация: длинный разговор не влезает в контекст
 * ни по памяти (KV-cache), ни по `n_ctx` модели.
 */
class TranscriptChunker(
    private val maxTokens: Int = DEFAULT_MAX_TOKENS,
    private val overlapTokens: Int = DEFAULT_OVERLAP_TOKENS
) {

    fun chunk(segments: List<TranscriptSegment>): List<TranscriptChunk> {
        val prepared = segments.flatMap { splitIfTooLong(it) }
        if (prepared.isEmpty()) return emptyList()

        val chunks = mutableListOf<TranscriptChunk>()
        var current = mutableListOf<TranscriptSegment>()

        fun flush() {
            if (current.isEmpty()) return
            chunks += TranscriptChunk(
                index = chunks.size,
                segments = current.toList(),
                estimatedTokens = TokenEstimator.estimate(render(current)),
                text = render(current)
            )
            // Перекрытие: хвост предыдущего фрагмента как начало следующего.
            // Хотя бы одна реплика берётся всегда — даже если она одна длиннее
            // бюджета перекрытия: иначе на стыке теряется смысл.
            val overlap = mutableListOf<TranscriptSegment>()
            var overlapSize = 0
            for (segment in current.asReversed()) {
                val size = TokenEstimator.estimate(render(listOf(segment)))
                if (overlap.isNotEmpty() && overlapSize + size > overlapTokens) break
                overlap.add(0, segment)
                overlapSize += size
                // Перекрытие не должно занимать больше половины фрагмента.
                if (overlapSize > maxTokens / 2) break
            }
            current = overlap.toMutableList()
        }

        for (segment in prepared) {
            val candidate = current + segment
            if (current.isNotEmpty() && TokenEstimator.estimate(render(candidate)) > maxTokens) {
                flush()
                // После flush в current лежит только перекрытие; если реплика
                // не влезает даже с ним — начинаем фрагмент с чистого листа.
                if (TokenEstimator.estimate(render(current + segment)) > maxTokens) {
                    current = mutableListOf()
                }
            }
            current += segment
        }
        // Последний фрагмент: flush без перекрытия, чтобы не дублировать хвост.
        if (current.isNotEmpty()) {
            chunks += TranscriptChunk(
                index = chunks.size,
                segments = current.toList(),
                estimatedTokens = TokenEstimator.estimate(render(current)),
                text = render(current)
            )
        }
        return chunks
    }

    /** Реплика длиннее бюджета режется по словам с сохранением таймингов. */
    private fun splitIfTooLong(segment: TranscriptSegment): List<TranscriptSegment> {
        if (TokenEstimator.estimate(render(listOf(segment))) <= maxTokens) return listOf(segment)
        val words = segment.text.split(' ')
        if (words.size <= 1) return listOf(segment)

        val result = mutableListOf<TranscriptSegment>()
        val buffer = StringBuilder()
        val duration = (segment.endMs - segment.startMs).coerceAtLeast(1)
        var produced = 0
        for (word in words) {
            val candidate = if (buffer.isEmpty()) word else "$buffer $word"
            if (TokenEstimator.estimate(candidate) > maxTokens && buffer.isNotEmpty()) {
                result += segment.copy(text = buffer.toString())
                produced++
                buffer.clear()
                buffer.append(word)
            } else {
                buffer.clear()
                buffer.append(candidate)
            }
        }
        if (buffer.isNotEmpty()) {
            result += segment.copy(text = buffer.toString())
            produced++
        }
        // Разбитые куски делят исходный интервал пропорционально.
        return result.mapIndexed { i, part ->
            val from = segment.startMs + duration * i / produced
            val to = segment.startMs + duration * (i + 1) / produced
            part.copy(startMs = from, endMs = to)
        }
    }

    companion object {
        /**
         * 900 токенов на фрагмент: промпт с заметками и инструкцией занимает
         * ещё ~250, итого ~1150 из 2048 — остаётся место под ответ и запас.
         */
        const val DEFAULT_MAX_TOKENS = 900

        /** ~8% перекрытия: достаточно, чтобы не терять смысл на стыке. */
        const val DEFAULT_OVERLAP_TOKENS = 120

        /** Реплики в формате промпта. */
        fun render(segments: List<TranscriptSegment>): String =
            segments.joinToString("\n") { segment ->
                val who = segment.speakerNumber?.let { "Собеседник $it" } ?: "Речь"
                "$who: ${segment.text.trim()}"
            }
    }
}
