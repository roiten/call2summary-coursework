package app.gigastt.demo

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.model.Transcription
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Call2SummaryUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun consentIsRequiredAndFolderPickerIsExplicit() {
        var state by mutableStateOf(AppUiState(modelsReady = true))
        var picked = false
        compose.setContent {
            Call2SummaryTheme {
                Call2SummaryApp(state,
                    onStart = { state = state.copy(screen = AppScreen.Consent) },
                    onConsent = { state = state.copy(consent = it) },
                    onAccept = { state = state.copy(screen = AppScreen.Folder) },
                    onPickFolder = { picked = true }, onContinue = {}, onDownload = {},
                    onRefresh = {}, onOpenRecording = {}, onRetryTranscription = {}, onCancelTranscription = {},
                    onGetSummary = {}, onBack = {})
            }
        }
        screenshot("welcome")
        compose.onNodeWithText("Начать").performClick()
        compose.onNodeWithText("Шаг 1 из 2").assertIsDisplayed()
        compose.onNodeWithText("Продолжить").assertIsNotEnabled()
        screenshot("consent")
        compose.onNodeWithTag("consent").performClick()
        compose.onNodeWithText("Продолжить").assertIsEnabled().performClick()
        compose.onNodeWithText("Шаг 2 из 2").assertIsDisplayed()
        screenshot("folder")
        compose.onNodeWithText("Выбрать папку с записями").performClick()
        compose.runOnIdle { assertTrue(picked) }
    }

    @Test fun largeTextKeepsConsentAndContinueAccessible() {
        var state by mutableStateOf(AppUiState(screen = AppScreen.Consent))
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 1.5f)
            ) {
                Call2SummaryTheme {
                    Call2SummaryApp(state, {}, { state = state.copy(consent = it) }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.onNodeWithTag("consent").assertIsDisplayed().performClick()
        compose.onNodeWithText("Продолжить").assertIsDisplayed().assertIsEnabled()
    }

    @Test fun modelDownloadShowsProgressAndCanRetryFailure() {
        var state by mutableStateOf(AppUiState(screen = AppScreen.Models, downloading = true, downloadProgress = "Загрузка: 25%"))
        var retried = false
        compose.setContent {
            Call2SummaryTheme {
                Call2SummaryApp(state, {}, {}, {}, {}, {}, { retried = true }, {}, {}, {}, {}, {}, {})
            }
        }
        compose.onNodeWithTag("model-progress").assertIsDisplayed()
        compose.onNodeWithText("Загрузка: 25%").assertIsDisplayed()
        screenshot("model-download")
        compose.runOnIdle { state = state.copy(downloading = false, error = "Нет подключения к интернету") }
        compose.onNodeWithText("Нет подключения к интернету").assertIsDisplayed()
        compose.onNodeWithText("Повторить загрузку").performClick()
        compose.runOnIdle { assertTrue(retried) }
    }

    @Test fun listShowsRealNamesAndDoesNotOfferUnimplementedSections() {
        val records = listOf(
            Recording(title = "Звонок 17 ноября.m4a", fileUri = "content://test/2", dateTime = 1794902400000, sizeBytes = 2048000),
            Recording(title = "Очень длинное имя записи разговора с несколькими участниками.wav", fileUri = "content://test/1", dateTime = 1794816000000, sizeBytes = 1024000)
        )
        var opened: Recording? = null
        compose.setContent {
            Call2SummaryTheme {
                RecordingListScreen(AppUiState(screen = AppScreen.Recordings, recordings = records,
                    folderName = "Recordings/Call"), {}, { opened = it }, {})
            }
        }
        compose.onNodeWithText("Мои записи").assertIsDisplayed()
        compose.onNodeWithText("Избранное").assertDoesNotExist()
        compose.onNodeWithText("Настройки").assertDoesNotExist()
        screenshot("recordings")
        compose.onNodeWithText(records.first().title).performClick()
        compose.runOnIdle { assertEquals(records.first(), opened) }
    }

    @Test fun listPositionSurvivesOpeningAndClosingRecording() {
        val records = (0..40).map {
            Recording(title = "Запись $it.wav", fileUri = "content://test/$it", dateTime = 1000L, sizeBytes = 100L)
        }
        var state by mutableStateOf(AppUiState(screen = AppScreen.Recordings, recordings = records, folderName = "Calls"))
        compose.setContent {
            Call2SummaryTheme {
                Call2SummaryApp(state, {}, {}, {}, {}, {}, {}, {},
                    { state = state.copy(screen = AppScreen.Detail, selectedRecording = it) }, {},
                    {},
                    {},
                    { state = state.copy(screen = AppScreen.Recordings, selectedRecording = null) })
            }
        }
        compose.onNodeWithTag("recordings-list").performScrollToIndex(25)
        compose.onNodeWithText("Запись 25.wav").performClick()
        compose.onNodeWithContentDescription("Назад к записям").performClick()
        compose.onNodeWithText("Запись 25.wav").assertIsDisplayed()
        compose.onNodeWithText("Запись 0.wav").assertDoesNotExist()
    }

    @Test fun folderAccessFailureOffersReselection() {
        var picked = false
        compose.setContent {
            Call2SummaryTheme {
                RecordingListScreen(AppUiState(folderName = "Calls", error = "Нет доступа к папке"), {}, {}, { picked = true })
            }
        }
        compose.onNodeWithText("Выбрать другую папку").performClick()
        compose.runOnIdle { assertTrue(picked) }
    }

    @Test fun emptyFolderHasRefreshAction() {
        var refreshed = false
        compose.setContent {
            Call2SummaryTheme { RecordingListScreen(AppUiState(folderName = "Empty"), { refreshed = true }, {}, {}) }
        }
        compose.onNodeWithText("Пока нет записей").assertIsDisplayed()
        compose.onNodeWithText("Обновить список").performClick()
        compose.runOnIdle { assertTrue(refreshed) }
        screenshot("empty-folder")
    }

    @Test fun detailTransitionsFromPreloaderToTranscriptAndKeepsSummaryPlaceholder() {
        val audio = audioFile()
        try {
            val recording = Recording(
                title = "Запись разговора.wav",
                fileUri = Uri.fromFile(audio).toString(),
                dateTime = 1794902400000,
                sizeBytes = audio.length()
            )
            var transcript by mutableStateOf<Transcription>(Transcription.Processing)
            var summary by mutableStateOf<Summary?>(null)
            var summaryRequests = 0
            var cancelRequests = 0
            compose.setContent {
                Call2SummaryTheme {
                    RecordingDetailScreen(
                        recording = recording,
                        transcription = transcript,
                        summary = summary,
                        summarizing = false,
                        summaryProgress = "",
                        transcriptionPercent = 0,
                        summaryError = null,
                        onRetry = {},
                        onCancel = { cancelRequests++ },
                        onGetSummary = { summaryRequests++ },
                        onBack = {}
                    )
                }
            }
            compose.onNodeWithText("Создаётся...").assertDoesNotExist()
            compose.onNodeWithTag("transcription-progress").assertIsDisplayed()
            // Кнопка резюме недоступна, пока транскрипт не готов.
            compose.onNodeWithTag("get-summary-button").assertIsNotEnabled()
            // Пока идёт распознавание, внизу есть единственное нужное действие — отмена.
            compose.onNodeWithTag("cancel-transcription-button").assertIsDisplayed()
            compose.onNodeWithText("Отменить расшифровку").assertIsDisplayed()
            compose.onNodeWithTag("cancel-transcription-button").performClick()
            compose.runOnIdle { assertEquals(1, cancelRequests) }
            screenshot("detail-processing")
            compose.runOnIdle {
                transcript = Transcription.Ready(
                    listOf(
                        TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1000, text = "Здравствуйте. Давайте обсудим встречу."),
                        TranscriptSegment(speakerNumber = 2, startMs = 1000, endMs = 2000, text = "Хорошо, завтра в десять часов.")
                    ),
                    3000
                )
            }
            compose.onNodeWithTag("transcription-progress").assertDoesNotExist()
            // Кнопка отмены исчезает вместе с индикатором — отменять уже нечего.
            compose.onNodeWithTag("cancel-transcription-button").assertDoesNotExist()
            compose.onNodeWithText("Собеседник 1").assertIsDisplayed()
            compose.onNodeWithText("Хорошо, завтра в десять часов.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Копировать расшифровку").assertIsDisplayed()
            // После готовности транскрипта кнопка активна и вызывает запрос резюме.
            compose.onNodeWithTag("get-summary-button").assertIsEnabled()
            compose.onNodeWithTag("get-summary-button").performClick()
            compose.runOnIdle { assertEquals(1, summaryRequests) }
            screenshot("detail-ready")
        } finally { audio.delete() }
    }

    @Test fun summaryStreamsIntoUiAndIsCopyable() {
        val audio = audioFile()
        try {
            var summary by mutableStateOf<Summary?>(null)
            var summarizing by mutableStateOf(false)
            var progressText by mutableStateOf("")
            val transcript = Transcription.Ready(
                listOf(TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 2000, text = "Давайте созвонимся завтра.")),
                3000
            )
            compose.setContent {
                Call2SummaryTheme {
                    RecordingDetailScreen(
                        recording = Recording(
                            title = "Запись.wav",
                            fileUri = Uri.fromFile(audio).toString(),
                            dateTime = 0,
                            sizeBytes = audio.length()
                        ),
                        transcription = transcript,
                        summary = summary,
                        summarizing = summarizing,
                        summaryProgress = progressText,
                        transcriptionPercent = 0,
                        summaryError = null,
                        onRetry = {},
                        onCancel = {},
                        onGetSummary = {},
                        onBack = {}
                    )
                }
            }
            compose.onNodeWithText("Нажмите «Получить резюме», чтобы получить краткое содержание разговора.")
                .assertIsDisplayed()
            compose.runOnIdle {
                summarizing = true
                // Так выглядит длинный разговор: UI обязан показать номер фрагмента,
                // иначе многоминутное ожидание выглядит как зависание.
                progressText = "Обрабатываю фрагмент 2 из 5…"
            }
            compose.onNodeWithText("Обрабатываю фрагмент 2 из 5…").assertIsDisplayed()
            screenshot("summary-processing")
            compose.runOnIdle {
                summarizing = false
                summary = Summary("Договорились созвониться завтра.")
            }
            compose.onNodeWithTag("summary-text").assertIsDisplayed()
            compose.onNodeWithContentDescription("Копировать резюме").assertIsDisplayed()
            screenshot("summary-ready")
        } finally { audio.delete() }
    }

    @Test fun transcriptFailureHasRetryAndEmptySpeechIsExplicit() {
        val audio = audioFile()
        try {
            var retried = false
            var transcript by mutableStateOf<Transcription>(Transcription.Failed("Файл повреждён"))
            compose.setContent {
                Call2SummaryTheme {
                    RecordingDetailScreen(
                        recording = Recording(
                            title = "Запись.wav",
                            fileUri = Uri.fromFile(audio).toString(),
                            dateTime = 0,
                            sizeBytes = audio.length()
                        ),
                        transcription = transcript,
                        summary = null,
                        summarizing = false,
                        summaryProgress = "",
                        transcriptionPercent = 0,
                        summaryError = null,
                        onRetry = { retried = true },
                        onCancel = {},
                        onGetSummary = {},
                        onBack = {}
                    )
                }
            }
            compose.onNodeWithText("Файл повреждён").assertIsDisplayed()
            compose.onNodeWithText("Повторить расшифровку").performClick()
            compose.runOnIdle {
                assertTrue(retried)
                transcript = Transcription.Ready(emptyList(), 3000)
            }
            compose.onNodeWithText("Речь не найдена. Попробуйте другую запись.").assertIsDisplayed()
        } finally { audio.delete() }
    }

    @Test fun playerPlaysPausesSeeksAndReleases() {
        val audio = audioFile()
        try {
            lateinit var player: RecordingPlayer
            var visible by mutableStateOf(true)
            compose.setContent {
                Call2SummaryTheme {
                    if (visible) {
                        player = rememberRecordingPlayer(Uri.fromFile(audio))
                        RecordingPlayerBar(player)
                    }
                }
            }
            compose.waitUntil(10_000) { player.isReady }
            compose.runOnIdle {
                assertEquals(3000, player.durationMs)
                player.seekTo(1200)
            }
            compose.waitUntil(5000) { player.positionMs in 1100..1400 }
            compose.runOnIdle { player.toggle() }
            compose.waitUntil(5000) { player.isPlaying && player.positionMs > 1400 }
            compose.runOnIdle { player.toggle() }
            compose.waitUntil(5000) { !player.isPlaying }
            compose.onNodeWithContentDescription("Назад на 10 секунд").performClick()
            compose.waitUntil(5000) { player.positionMs == 0 }
            compose.onNodeWithContentDescription("Позиция воспроизведения")
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1500f) }
            compose.waitUntil(5000) { player.positionMs in 1400..1600 }
            compose.onNodeWithContentDescription("Вперёд на 10 секунд").performClick()
            compose.waitUntil(5000) { player.positionMs >= 2900 }
            compose.onNodeWithContentDescription("Воспроизвести запись").performClick()
            compose.waitUntil(5000) { player.isPlaying && player.positionMs < 1000 }
            compose.runOnIdle { player.setForeground(false) }
            compose.waitUntil(5000) { !player.isPlaying }
            compose.runOnIdle { visible = false }
            compose.waitForIdle()
            assertFalse(player.isPlaying)
        } finally { audio.delete() }
    }

    @Test fun invalidAudioShowsPlayerErrorInsteadOfCrashing() {
        lateinit var player: RecordingPlayer
        compose.setContent {
            Call2SummaryTheme {
                player = rememberRecordingPlayer(Uri.fromFile(File(context.cacheDir, "missing-audio.wav")))
                RecordingPlayerBar(player)
            }
        }
        compose.waitUntil(10_000) { player.error != null }
        compose.runOnIdle { assertFalse(player.isReady) }
    }

    private fun screenshot(name: String) {
        val dir = File(context.getExternalFilesDir(null), "ui-screenshots").apply { mkdirs() }
        val file = File(dir, "$name.png")
        compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun audioFile(): File {
        val samples = 16000 * 3
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(samples * 2)
        return File.createTempFile("player-test-", ".wav", context.cacheDir).apply {
            outputStream().use { it.write(header.array()); it.write(ByteArray(samples * 2)) }
        }
    }
}
