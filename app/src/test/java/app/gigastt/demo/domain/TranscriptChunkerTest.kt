package app.gigastt.demo.domain

import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.summarizer.TokenEstimator
import app.gigastt.demo.domain.summarizer.TranscriptChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Чанкование — то, что делает длинные разговоры возможными вообще:
 * без него транскрипт не влезает ни в `n_ctx`, ни в память.
 */
class TranscriptChunkerTest {

    private fun segment(number: Int?, text: String, startMs: Long) = TranscriptSegment(
        speakerNumber = number,
        startMs = startMs,
        endMs = startMs + 1000,
        text = text
    )

    /** Транскрипт из [count] реплик по ~10 токенов. */
    private fun longTranscript(count: Int = 40) = (1..count).map { i ->
        segment(i % 2 + 1, "Реплика номер $i про отчёт и сроки", i * 1000L)
    }

    @Test
    fun emptyTranscriptProducesNoChunks() {
        assertTrue(TranscriptChunker().chunk(emptyList()).isEmpty())
    }

    @Test
    fun shortTranscriptIsOneChunk() {
        val segments = listOf(segment(1, "Привет", 0), segment(2, "Привет", 1000))
        val chunks = TranscriptChunker().chunk(segments)
        assertEquals(1, chunks.size)
        assertEquals(0, chunks.first().index)
        assertTrue(chunks.first().text.contains("Собеседник 1: Привет"))
    }

    @Test
    fun longTranscriptIsSplitIntoBoundedChunks() {
        val maxTokens = 60
        val chunker = TranscriptChunker(maxTokens = maxTokens, overlapTokens = 10)
        val chunks = chunker.chunk(longTranscript(60))

        assertTrue("ожидали несколько фрагментов, получили ${chunks.size}", chunks.size > 1)
        chunks.forEach { chunk ->
            assertTrue(
                "фрагмент ${chunk.index} больше бюджета: ${chunk.estimatedTokens}",
                chunk.estimatedTokens <= maxTokens
            )
            assertTrue("фрагмент пуст", chunk.segments.isNotEmpty())
        }
        // Индексы идут подряд — по ним считается прогресс в UI.
        assertEquals((0 until chunks.size).toList(), chunks.map { it.index })
    }

    @Test
    fun everySegmentOfTheSourceEndsUpInSomeChunk() {
        val segments = longTranscript(30)
        val chunks = TranscriptChunker(maxTokens = 60, overlapTokens = 10).chunk(segments)
        val rendered = chunks.joinToString("\n") { it.text }
        segments.forEach { segment ->
            assertTrue("потеряна реплика: ${segment.text}", rendered.contains(segment.text))
        }
    }

    @Test
    fun neighbouringChunksOverlap() {
        val chunks = TranscriptChunker(maxTokens = 60, overlapTokens = 20).chunk(longTranscript(30))
        if (chunks.size < 2) return
        val previousTexts = chunks[0].segments.map { it.text }.toSet()
        val firstOfNext = chunks[1].segments.first().text
        assertTrue("нет перекрытия на стыке фрагментов", firstOfNext in previousTexts)
    }

    @Test
    fun singleHugeSegmentIsSplitByWordsAndKeepsTiming() {
        val huge = (1..400).joinToString(" ") { "слово$it" }
        val segment = segment(1, huge, 0)

        val chunks = TranscriptChunker(maxTokens = 50).chunk(listOf(segment))

        assertTrue("реплика не разрезана: ${chunks.size}", chunks.size > 1)
        val parts = chunks.flatMap { it.segments }
        assertTrue("текст потерян", parts.joinToString(" ") { it.text }.contains("слово400"))
        // Интервалы не выходят за исходный и не пересекаются по порядку.
        assertTrue(parts.first().startMs >= 0)
        assertTrue(parts.last().endMs <= 1000)
    }

    @Test
    fun tokenEstimateOfChunkMatchesItsText() {
        val chunk = TranscriptChunker().chunk(longTranscript(5)).first()
        assertEquals(TokenEstimator.estimate(chunk.text), chunk.estimatedTokens)
    }
}
