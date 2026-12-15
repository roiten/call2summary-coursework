package app.gigastt.demo

import app.gigastt.demo.domain.summarizer.SummaryPrompts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Промпты — часть контракта с моделью, поэтому проверяются как код.
 *
 * Требования: точный шаблон чата Gemma, жёсткая структура ответа и явный
 * запрет придумывать данные.
 */
class LlmPromptTest {

    private val transcript = """
        Собеседник 1: Привет, надо созвониться по отчёту.
        Собеседник 2: Давай завтра в десять, я скину таблицу.
    """.trimIndent()

    @Test
    fun everyPromptUsesGemmaChatTemplate() {
        val prompts = listOf(
            SummaryPrompts.finalFromTranscript(transcript),
            SummaryPrompts.finalFromNotes("ПРОТОКОЛ"),
            SummaryPrompts.noteUpdate("", transcript),
            SummaryPrompts.correctSummary("резюме", "заметки", listOf("число 10 нет в источнике"))
        )
        for (prompt in prompts) {
            assertTrue("нет начала шаблона: $prompt", prompt.startsWith("<start_of_turn>user"))
            assertTrue(
                "нет приглашения модели: $prompt",
                prompt.trimEnd().endsWith("<start_of_turn>model")
            )
        }
    }

    @Test
    fun promptsForbidHallucinationsExplicitly() {
        val prompt = SummaryPrompts.finalFromTranscript(transcript)
        // Явные формулировки, которые модель обязана увидеть.
        assertTrue(prompt.contains("ТОЛЬКО"))
        assertTrue(prompt.contains("Ничего не добавляй"))
        assertTrue(prompt.contains("нет данных"))
        // Запрет полей-заготовок: именно из-за них модель выдавала «кто — компьютер».
        assertTrue(prompt.contains("Не используй поля"))
    }

    @Test
    fun finalPromptRequiresFixedSections() {
        val prompt = SummaryPrompts.finalFromTranscript(transcript)
        listOf("ИТОГ:", "ДОГОВОРЁННОСТИ:", "ЗАДАЧИ:", "ОТКРЫТЫЕ ВОПРОСЫ:").forEach { section ->
            assertTrue("нет раздела $section", prompt.contains(section))
        }
    }

    @Test
    fun noteUpdateCarriesPreviousNotesAndNewChunk() {
        val prompt = SummaryPrompts.noteUpdate("- уже записанный факт", transcript)
        assertTrue(prompt.contains("уже записанный факт"))
        assertTrue(prompt.contains("созвониться по отчёту"))
        // Пустой протокол не должен превращаться в пустую строку-заглушку.
        assertTrue(prompt.contains("нет данных"))
        assertTrue(SummaryPrompts.noteUpdate("", transcript).contains("нет данных"))
    }

    @Test
    fun correctionPromptNamesProblems() {
        val prompt = SummaryPrompts.correctSummary(
            draft = "итог 10:00",
            source = "протокол",
            problems = listOf("Чисел 10 нет в источнике.")
        )
        assertTrue(prompt.contains("10"))
        assertTrue(prompt.contains("ошибки"))
        assertFalse(prompt.isBlank())
    }
}
