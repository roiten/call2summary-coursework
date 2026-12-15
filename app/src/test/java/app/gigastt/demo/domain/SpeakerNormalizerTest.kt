package app.gigastt.demo.domain

import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.transcription.SpeakerNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Нормализация диаризации. Тест воспроизводит реальный разговор с устройства:
 * два человека, но движок выдал четырёх спикеров из-за коротких «Ага»/«Хорошо».
 */
class SpeakerNormalizerTest {

    private fun segment(speaker: Int?, text: String, startMs: Long, endMs: Long) =
        TranscriptSegment(
            speakerNumber = speaker,
            startMs = startMs,
            endMs = endMs,
            text = text
        )

    /** Реплики из отчёта пользователя (тайминги приблизительные). */
    private fun callFromDevice() = listOf(
        segment(1, "Алло? Маш, выключи мой компьютер", 0, 5000),
        segment(2, "сейчас? Хорошо.", 5000, 7000),
        segment(1, "Прямо надо выключить его.", 7000, 9000),
        segment(3, "Ага.", 9000, 9400),                  // шум: 0.4 с
        segment(2, "Давай, сейчас выключу.", 10000, 12000),
        segment(1, "Там только монитор сначала включить надо.", 12000, 15000),
        segment(2, "Выключить сначала монитор?", 15000, 18000),
        segment(1, "монитор и потом компьютер выключить.", 18000, 20000),
        segment(4, "Хорошо. Всё, давай.", 20000, 20400)  // шум: 0.4 с
    )

    @Test
    fun shortInterjectionsAreMergedIntoNeighbourSpeaker() {
        val normalized = SpeakerNormalizer.normalize(callFromDevice())

        val speakers = normalized.mapNotNull { it.speakerNumber }.distinct()
        assertTrue("спикеров всё ещё больше двух: $speakers", speakers.size <= 2)
        // Текст никуда не потерялся.
        val text = normalized.joinToString(" ") { it.text }
        assertTrue("потеряна реплика «Ага»", text.contains("Ага"))
        assertTrue("потеряна реплика «Всё, давай»", text.contains("Всё, давай"))
    }

    @Test
    fun speakersAreRenumberedFromOneByFirstAppearance() {
        val normalized = SpeakerNormalizer.normalize(callFromDevice())
        val numbers = normalized.mapNotNull { it.speakerNumber }.distinct()
        assertEquals(listOf(1, 2), numbers)
        assertEquals(1, normalized.first().speakerNumber)
    }

    @Test
    fun adjacentSegmentsOfSameSpeakerAreMerged() {
        val segments = listOf(
            segment(1, "Привет", 0, 1000),
            segment(1, "как дела", 1200, 2000),
            segment(2, "нормально", 2100, 3000)
        )
        val normalized = SpeakerNormalizer.normalize(segments)
        assertEquals(2, normalized.size)
        assertEquals("Привет как дела", normalized.first().text)
        // Склеенная реплика заканчивается там, где закончилась последняя часть.
        assertEquals(2000, normalized.first().endMs)
    }

    @Test
    fun tooManySpeakersAreCapped() {
        // Шесть «спикеров» по одной реплике — конференцией тут не пахнет.
        val segments = (1..6).map { i ->
            segment(i, "Реплика $i с достаточным объёмом текста", i * 3000L, i * 3000L + 2500)
        }
        val normalized = SpeakerNormalizer.normalize(segments, maxSpeakers = 3)
        assertTrue(
            "не удалось ограничить число спикеров",
            normalized.mapNotNull { it.speakerNumber }.distinct().size <= 3
        )
    }

    @Test
    fun segmentsWithoutSpeakerStayUnlabeled() {
        val segments = listOf(
            segment(null, "фон", 0, 1000),
            segment(5, "речь", 1000, 4000),
            segment(7, "ещё речь", 4000, 8000)
        )
        val normalized = SpeakerNormalizer.normalize(segments)
        assertEquals(null, normalized.first().speakerNumber)
        assertTrue(normalized.drop(1).all { it.speakerNumber != null })
    }
}
