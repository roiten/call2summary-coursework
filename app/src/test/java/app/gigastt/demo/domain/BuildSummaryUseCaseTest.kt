package app.gigastt.demo.domain

import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.summarizer.TranscriptChunker
import app.gigastt.demo.domain.usecase.BuildSummaryUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rolling summary целиком, на фейковом движке (без устройства).
 *
 * Проверяем именно ту логику, которая делает длинный разговор возможным:
 * число проходов, прогресс, отсутствие лишних вызовов и корректирующий проход.
 */
class BuildSummaryUseCaseTest {

    private fun segment(number: Int?, text: String, startMs: Long) = TranscriptSegment(
        speakerNumber = number,
        startMs = startMs,
        endMs = startMs + 1000,
        text = text
    )

    private fun longTranscript(count: Int = 30) = (1..count).map { i ->
        segment(i % 2 + 1, "Реплика $i: обсудили отчёт и сроки", i * 1000L)
    }

    /** Фейковый движок: считает вызовы и отвечает по типу промпта. */
    private class FakeEngine(
        private val finalAnswer: String,
        private val correctedAnswer: String? = null
    ) {
        val prompts = mutableListOf<String>()
        var corrections = 0

        suspend fun generate(prompt: String, maxTokens: Int, onToken: suspend (String) -> Unit): String {
            prompts += prompt
            return when {
                // Корректирующий проход.
                prompt.contains("В черновике есть ошибки") -> {
                    corrections++
                    correctedAnswer ?: ""
                }
                // Финальная сборка: «Собери/Сделай итоговое резюме».
                prompt.contains("итоговое резюме") -> finalAnswer
                // Обновление протокола по фрагменту.
                prompt.contains("НОВЫЙ ФРАГМЕНТ") -> notesAnswer
                else -> notesAnswer
            }
        }

        companion object {
            /** Секции в правильном формате — иначе сработает ремонт и коррекция. */
            val notesAnswer = """
                ИТОГ:
                Обсудили отчёт за квартал и сроки.
                ДОГОВОРЁННОСТИ:
                Отчёт на 3 страницы.
                ЗАДАЧИ:
                нет данных
                ОТКРЫТЫЕ ВОПРОСЫ:
                нет данных
            """.trimIndent()
        }
    }

    @Test
    fun shortConversationUsesSinglePass() = runTest {
        // Корректный по формату ответ — коррекция не нужна, вызов ровно один.
        val engine = FakeEngine(
            """
            ИТОГ:
            Собеседники созвонились и договорились по отчёту.
            ДОГОВОРЁННОСТИ:
            нет данных
            ЗАДАЧИ:
            нет данных
            ОТКРЫТЫЕ ВОПРОСЫ:
            нет данных
            """.trimIndent()
        )
        val useCase = BuildSummaryUseCase(TranscriptChunker(maxTokens = 900, overlapTokens = 120))

        val result = useCase(
            segments = listOf(segment(1, "Привет", 0), segment(2, "Привет", 1000)),
            generate = engine::generate
        )

        assertEquals("короткий разговор должен стоить один вызов", 1, engine.prompts.size)
        assertEquals(1, result.chunks)
        assertTrue(result.text.contains("ИТОГ"))
        assertFalse(result.corrected)
        assertTrue(result.unsupportedNumbers.isEmpty())
    }

    @Test
    fun longConversationRunsOnePassPerChunkPlusFinal() = runTest {
        // Финальный ответ — корректного формата, иначе сработает коррекция
        // и вызовов станет на один больше (это поведение проверяется отдельно).
        val engine = FakeEngine(FakeEngine.notesAnswer)
        val useCase = BuildSummaryUseCase(TranscriptChunker(maxTokens = 40, overlapTokens = 5))

        val result = useCase(segments = longTranscript(), generate = engine::generate)

        assertTrue("ожидали разбиение на фрагменты", result.chunks > 1)
        // N обновлений протокола + 1 финальная сборка.
        assertEquals(result.chunks + 1, engine.prompts.size)
        // Первый проход идёт по пустому протоколу, дальше — с накопленными заметками.
        assertTrue(engine.prompts[0].contains("нет данных"))
        assertTrue(
            "во второй проход не попали накопленные заметки: ",
            engine.prompts[1].contains("Отчёт на 3 страницы", ignoreCase = true)
        )
    }

    @Test
    fun progressIsReportedForEveryChunk() = runTest {
        val engine = FakeEngine("ИТОГ: готово.")
        val useCase = BuildSummaryUseCase(TranscriptChunker(maxTokens = 40, overlapTokens = 5))
        val progress = mutableListOf<BuildSummaryUseCase.Progress>()

        val result = useCase(
            segments = longTranscript(),
            generate = engine::generate,
            onProgress = { progress += it }
        )

        assertEquals("прогресс на каждый фрагмент", result.chunks, progress.count { it.total > 1 })
        assertTrue(progress.all { it.total == result.chunks })
        assertEquals(1, progress.first { it.total > 1 }.done)
        assertEquals(result.chunks, progress.last { it.total > 1 }.done)
    }

    @Test
    fun inventedNumberTriggersSingleCorrectionPass() = runTest {
        val engine = FakeEngine(
            finalAnswer = """
                ИТОГ:
                Собеседник 1 попросил выключить компьютер и обсудил отчёт.
                ДОГОВОРЁННОСТИ:
                Отчёт на 999 страниц.
                ЗАДАЧИ:
                нет данных
                ОТКРЫТЫЕ ВОПРОСЫ:
                нет данных
            """.trimIndent(),
            correctedAnswer = """
                ИТОГ:
                Собеседник 1 попросил выключить компьютер и обсудил отчёт.
                ДОГОВОРЁННОСТИ:
                Отчёт на 3 страницы.
                ЗАДАЧИ:
                нет данных
                ОТКРЫТЫЕ ВОПРОСЫ:
                нет данных
            """.trimIndent()
        )
        val useCase = BuildSummaryUseCase(TranscriptChunker(maxTokens = 900, overlapTokens = 120))

        val result = useCase(
            segments = listOf(segment(1, "Отчёт на 3 страницы", 0)),
            generate = engine::generate
        )

        assertEquals("коррекция должна быть ровно одна", 1, engine.corrections)
        assertTrue(result.corrected)
        assertTrue("после коррекции чисел быть не должно", result.unsupportedNumbers.isEmpty())
        assertTrue(result.text.contains("3 страницы"))
    }

    @Test
    fun failedCorrectionKeepsDraftButReportsNumbers() = runTest {
        val engine = FakeEngine(
            finalAnswer = """
                ИТОГ:
                Собеседник 1 попросил выключить компьютер.
                ДОГОВОРЁННОСТИ:
                Отчёт на 999 страниц.
                ЗАДАЧИ:
                нет данных
                ОТКРЫТЫЕ ВОПРОСЫ:
                нет данных
            """.trimIndent(),
            correctedAnswer = null
        )
        val useCase = BuildSummaryUseCase(TranscriptChunker(maxTokens = 900, overlapTokens = 120))

        val result = useCase(
            segments = listOf(segment(1, "Отчёт на 3 страницы", 0)),
            generate = engine::generate
        )

        assertFalse(result.corrected)
        assertEquals(listOf("999"), result.unsupportedNumbers)
        // Черновик не выбрасываем: лучше резюме с пометкой, чем пустота.
        assertTrue(result.text.contains("999"))
    }
}
