package app.gigastt.demo.domain

import app.gigastt.demo.domain.summarizer.SummaryFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ремонт ответа модели. Тест воспроизводит реальный дефект с устройства:
 * модель поняла «кто — что — когда» буквально и выдала поля-заготовки.
 */
class SummaryFormatterTest {

    /** Именно такой ответ пришёл с телефона. */
    private val brokenFromDevice = """
        ИТОГ: Собеседник 2 выключил компьютер.
        ДОГОВОРЁННОСТИ:
        - кто — Собеседник 2;
        - что — компьютер;
        - когда — сейчас.
        ЗАДАЧИ:
        - что — Собеседник 1;
        - кто — Собеседник 3.
        ОТКРЫТЫЕ ВОПРОСЫ:
        - …
    """.trimIndent()

    @Test
    fun fieldFragmentsAreMergedIntoOneSentence() {
        val formatted = SummaryFormatter.format(brokenFromDevice)

        val agreements = SummaryFormatter.sectionBody(formatted, "ДОГОВОРЁННОСТИ")
        assertFalse("поля-заготовки остались: $agreements", agreements.contains("кто"))
        assertFalse(agreements.contains("что —"))
        assertTrue("потерян участник: $agreements", agreements.contains("Собеседник 2"))
        assertTrue("потерян предмет: $agreements", agreements.contains("компьютер"))
        // Одно предложение на договорённость, а не три обрывка.
        assertEquals(1, agreements.lines().count { it.isNotBlank() })
    }

    @Test
    fun ellipsisPlaceholderIsRemoved() {
        val formatted = SummaryFormatter.format(brokenFromDevice)
        val open = SummaryFormatter.sectionBody(formatted, "ОТКРЫТЫЕ ВОПРОСЫ")
        assertFalse("многоточие осталось", open.contains("…"))
        assertEquals("нет данных", open)
    }

    @Test
    fun allSectionsArePresentEvenIfModelDroppedThem() {
        val formatted = SummaryFormatter.format("ИТОГ: договорились созвониться завтра утром.")
        SummaryFormatter.SECTIONS.forEach { section ->
            assertTrue("нет раздела $section в: $formatted", formatted.contains("$section:"))
        }
    }

    @Test
    fun brokenFormatIsReportedAsProblem() {
        val problems = SummaryFormatter.problems(brokenFromDevice, source = "длинный разговор")
        assertTrue("дефект формата не обнаружен: $problems", problems.any { it.contains("кто/что/когда") })
    }

    @Test
    fun goodAnswerHasNoProblems() {
        val good = """
            ИТОГ:
            Собеседник 1 попросил выключить компьютер, Собеседник 2 согласился.
            ДОГОВОРЁННОСТИ:
            Собеседник 2 выключит компьютер сейчас.
            ЗАДАЧИ:
            нет данных
            ОТКРЫТЫЕ ВОПРОСЫ:
            нет данных
        """.trimIndent()
        val problems = SummaryFormatter.problems(good, source = "Собеседник 1: выключи компьютер. Собеседник 2: хорошо.")
        assertTrue("ложные срабатывания: $problems", problems.isEmpty())
    }

    @Test
    fun duplicateBulletsAreRemoved() {
        val raw = """
            ИТОГ:
            Обсудили отчёт.
            ДОГОВОРЁННОСТИ:
            Созвониться завтра.
            Созвониться завтра.
            ЗАДАЧИ:
            нет данных
            ОТКРЫТЫЕ ВОПРОСЫ:
            нет данных
        """.trimIndent()
        val formatted = SummaryFormatter.format(raw)
        val agreements = SummaryFormatter.sectionBody(formatted, "ДОГОВОРЁННОСТИ")
        assertEquals(1, agreements.lines().count { it.isNotBlank() })
    }
}
