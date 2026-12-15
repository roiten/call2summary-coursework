package app.gigastt.demo.domain

import app.gigastt.demo.domain.summarizer.SummaryVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Перепроверка «по возможности»: числа в резюме обязаны быть в источнике.
 * Это дешёвая защита от галлюцинаций без второго прогона модели.
 */
class SummaryVerifierTest {

    private val source = """
        Собеседник 1: Встретимся завтра в 10:00, отчёт на 3 страницы.
        Собеседник 2: Позвоню 15 декабря, номер 8912.
    """.trimIndent()

    @Test
    fun summaryWithOnlyKnownNumbersIsClean() {
        val summary = "ИТОГ: договорились на 10:00.\nДОГОВОРЁННОСТИ:\n- встреча в 10:00"
        assertTrue(SummaryVerifier.unsupportedNumbers(summary, source).isEmpty())
        assertEquals(0.0, SummaryVerifier.violationRatio(summary, source), 0.0001)
    }

    @Test
    fun inventedNumberIsDetected() {
        val summary = "ДОГОВОРЁННОСТИ:\n- встреча в 10:00\n- отчёт на 7 страниц"
        val unsupported = SummaryVerifier.unsupportedNumbers(summary, source)
        assertEquals(listOf("7"), unsupported)
        assertTrue(SummaryVerifier.violationRatio(summary, source) > 0.0)
    }

    @Test
    fun leadingZerosDoNotCauseFalsePositives() {
        val summary = "встреча в 10:00, отчёт 03 страницы"
        assertTrue(SummaryVerifier.unsupportedNumbers(summary, source).isEmpty())
    }

    @Test
    fun emptySummaryIsClean() {
        assertTrue(SummaryVerifier.unsupportedNumbers("", source).isEmpty())
        assertEquals(0.0, SummaryVerifier.violationRatio("", source), 0.0001)
    }

    @Test
    fun dateAndPhoneFromSourceAreAccepted() {
        val summary = "Позвоню 15 декабря по номеру 8912, встреча в 10:00"
        assertTrue(SummaryVerifier.unsupportedNumbers(summary, source).isEmpty())
    }
}
