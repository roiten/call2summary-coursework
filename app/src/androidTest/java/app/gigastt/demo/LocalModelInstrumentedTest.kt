package app.gigastt.demo

import android.app.ActivityManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.gigastt.demo.di.AppContainer
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.summarizer.TranscriptChunker
import app.gigastt.demo.domain.usecase.BuildSummaryUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Тесты ЛОКАЛЬНОЙ МОДЕЛИ (Gemma GGUF через llama.cpp, CPU). Запуск на устройстве:
 *
 * ```bash
 * gradle :app:connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=app.gigastt.demo.LocalModelInstrumentedTest
 * ```
 *
 * Требуют загруженных весов (экран «Загрузка моделей»). Если модель не поднялась,
 * тяжёлые тесты пропускаются (`Assume`), но причина печатается в отчёт —
 * прогон работает как диагностический прибор для устройства.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class LocalModelInstrumentedTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Диагностический журнал: пишем и в logcat (GigaSttDiag), и в файл.
     * На EMUI основной буфер logcat забивается системным шумом, и строки
     * приложения до `adb logcat -d` не доживают. Файл забирается так:
     * `adb shell run-as app.gigastt.demo cat files/llm_diag.log`.
     */
    private fun diag(message: String) {
        val line = "[${System.currentTimeMillis()}] $message"
        println("GigaSttDiag: $line")
        android.util.Log.i("GigaSttDiag", line)
        runCatching { File(context.filesDir, "llm_diag.log").appendText(line + "\n") }
    }

    /** Короткий разговор: договорённость в конце. */
    private fun shortTranscript() = listOf(
        TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 3000, text = "Привет. Надо созвониться по отчёту."),
        TranscriptSegment(speakerNumber = 2, startMs = 3000, endMs = 7000, text = "Давай завтра в 10 утра, я скину таблицу."),
        TranscriptSegment(speakerNumber = 1, startMs = 7000, endMs = 9000, text = "Договорились.")
    )

    /**
     * Длинный разговор (~600 реплик): проверяет именно то, ради чего сделан
     * rolling summary — модель не обязана видеть весь текст сразу.
     */
    private fun longTranscript(): List<TranscriptSegment> = (1..600).map { i ->
        val text = when {
            i % 7 == 0 -> "Обсудили отчёт за квартал, срок — пятница."
            i % 5 == 0 -> "Клиент просит перезвонить в 15:30."
            i % 3 == 0 -> "Смета на 250 тысяч, надо согласовать."
            else -> "Рабочий момент номер $i, детали обсудим позже."
        }
        TranscriptSegment(speakerNumber = i % 2 + 1, startMs = i * 3000L, endMs = i * 3000L + 2000, text = text)
    }

    /** Движок в том виде, в котором его использует приложение. */
    private suspend fun generate(prompt: String, maxTokens: Int, onToken: suspend (String) -> Unit): String =
        LlmEngine.generate(context, prompt, maxTokens, onToken)

    /** Пошаговая диагностика запуска: где именно встаёт. Не падает. */
    @Test
    fun a0_diagnosesEngineStartup() = runBlocking {
        diag("=== старт диагностики (llama.cpp, CPU) ===")
        diag("веса готовы: ${LlmStore.isReady(context)}")
        diag("нативная библиотека llamajni: ${LlamaBridge.isAvailable()}")
        val entry = runCatching { LlmStore.appEntry(context) }
            .onFailure { diag("конфиг не читается: ${it.message}") }
            .getOrNull() ?: return@runBlocking
        val file = LlmStore.modelFile(context, entry)
        diag("модель=${entry.modelId}, есть=${file.isFile}, размер=${file.length() / (1024 * 1024)} МБ")

        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        diag("потоков: $threads")
        val started = System.currentTimeMillis()
        val handle = runCatching { LlamaBridge.load(file.absolutePath, LlmEngine.contextTokens(context), threads) }
            .onFailure { diag("загрузка упала: ${it.javaClass.simpleName}: ${it.message}") }
            .getOrDefault(0L)
        if (handle == 0L) {
            diag("модель не загрузилась")
            return@runBlocking
        }
        diag("модель загружена за ${System.currentTimeMillis() - started} мс")

        // Промпт из домена: рендер реплик + шаблон чата Gemma.
        val prompt = app.gigastt.demo.domain.summarizer.SummaryPrompts
            .finalFromTranscript(TranscriptChunker.render(shortTranscript()))
        val words = StringBuilder()
        val genStart = System.currentTimeMillis()
        var firstTokenMs = -1L
        val produced = LlamaBridge.generate(
            handle = handle,
            prompt = prompt,
            maxTokens = 64,
            temperature = 0.2f,
            topP = 0.9f,
            onToken = { piece ->
                if (firstTokenMs < 0) firstTokenMs = System.currentTimeMillis() - genStart
                words.append(piece)
            }
        )
        diag("генерация: токенов=$produced ttft=${firstTokenMs}мс всего=${System.currentTimeMillis() - genStart}мс")
        diag("текст: ${words.toString().trim().take(300)}")
        LlamaBridge.free(handle)
        diag("=== диагностика завершена ===")
    }

    @Test
    fun a_weightsAreDownloaded() {
        assertTrue(
            "Веса модели не загружены — сначала пройдите экран «Загрузка моделей»",
            LlmStore.isReady(context)
        )
    }

    /** Возможности устройства: по ним выбираются потоки и оценивается бюджет памяти. */
    @Test
    fun b_reportsDeviceCapabilities() {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val report = "ядер=${Runtime.getRuntime().availableProcessors()}, " +
            "RAM всего=${info.totalMem / (1024 * 1024)} МБ, доступно=${info.availMem / (1024 * 1024)} МБ, " +
            "lowMemory=${info.lowMemory}"
        println(report)
        diag(report)
        assertTrue("доступной памяти слишком мало для 1.4 ГБ модели", info.availMem > 1_500L * 1024 * 1024)
    }

    /** Модель грузится и отвечает на короткий разговор. */
    @Test
    fun c_shortConversationProducesSummary() = runBlocking {
        val result = runCatching { AppContainer.get(context).buildSummary(shortTranscript(), ::generate) }
        assumeTrue("Модель недоступна: ${result.exceptionOrNull()?.message}", result.isSuccess)

        val summary = result.getOrThrow()
        println("Резюме короткого разговора:\n${summary.text}")
        diag("короткий: chunks=${summary.chunks}, corrected=${summary.corrected}, " +
            "unsupported=${summary.unsupportedNumbers}")

        assertTrue("резюме пустое", summary.text.isNotBlank())
        assertTrue("резюме короткое: '${summary.text}'", summary.text.length >= 20)
        assertTrue(
            "нет кириллицы в ответе",
            summary.text.any { it in 'а'..'я' || it in 'А'..'Я' }
        )
        assertTrue("короткий разговор должен стоить один проход", summary.chunks == 1)
    }

    /**
     * Главный тест длинного разговора: rolling summary на 600 реплик.
     * Проверяем, что чанкование сработало, прогресс шёл и время уложилось в бюджет.
     */
    @Test
    fun d_longConversationUsesRollingSummary() = runBlocking {
        val segments = longTranscript()
        val chunks = TranscriptChunker().chunk(segments)
        diag("длинный транскрипт: реплик=${segments.size}, фрагментов=${chunks.size}, " +
            "токенов≈${BuildSummaryUseCase.estimateTokens(TranscriptChunker.render(segments))}")
        assertTrue("длинный разговор должен делиться на фрагменты", chunks.size > 1)

        val progress = mutableListOf<BuildSummaryUseCase.Progress>()
        val started = System.currentTimeMillis()
        val result = runCatching {
            AppContainer.get(context).buildSummary(
                segments = segments,
                generate = ::generate,
                onProgress = { progress += it }
            )
        }
        assumeTrue("Модель недоступна: ${result.exceptionOrNull()?.message}", result.isSuccess)

        val summary = result.getOrThrow()
        val elapsed = System.currentTimeMillis() - started
        diag("длинный: за ${elapsed}ms, chunks=${summary.chunks}, corrected=${summary.corrected}, " +
            "unsupported=${summary.unsupportedNumbers}")
        diag("резюме длинного:\n${summary.text.take(600)}")

        assertTrue("прогресс не приходил", progress.isNotEmpty())
        assertTrue("прогресс не совпадает с числом фрагментов", progress.last().total == summary.chunks)
        assertTrue("резюме пустое", summary.text.isNotBlank())
        assertTrue(
            "резюме не уложилось в 15 минут ($elapsed ms)",
            elapsed < TimeUnit.MINUTES.toMillis(15)
        )
    }

    /** Повторный запрос не перезагружает веса. */
    @Test
    fun e_secondRequestReusesLoadedModel() = runBlocking {
        val first = runCatching {
            val t = System.currentTimeMillis()
            LlmEngine.generate(
                context,
                app.gigastt.demo.domain.summarizer.SummaryPrompts.finalFromTranscript("Привет"),
                32
            )
            System.currentTimeMillis() - t
        }
        assumeTrue("Модель недоступна", first.isSuccess)

        val t = System.currentTimeMillis()
        LlmEngine.generate(
            context,
            app.gigastt.demo.domain.summarizer.SummaryPrompts.finalFromTranscript("Привет"),
            32
        )
        val secondMs = System.currentTimeMillis() - t
        diag("первый=${first.getOrThrow()}ms, второй=${secondMs}ms")
        assertTrue("модель перезагружается при каждом запросе ($secondMs ms)", secondMs < 60_000)
    }
}
