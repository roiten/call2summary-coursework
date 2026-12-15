package app.gigastt.demo

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.di.AppContainer
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.Transcription
import app.gigastt.demo.domain.usecase.ProcessRecordingUseCase
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.gigastt_uniffi.Engine

/**
 * Отношение «время обработки / длительность аудио» для распознавания.
 *
 * Нужно только для оценочного прогресса: нативный `transcribeFile` блокирующий
 * и не отдаёт промежуточных событий. GigaAM v3 INT8 на arm64 обычно укладывается
 * в 0.3–0.5 реального времени; берём 0.35, а 100% ставим только по факту готовности.
 */
private const val ASR_REAL_TIME_FACTOR = 0.35

enum class AppScreen { Welcome, Consent, Folder, Models, Recordings, Detail }

data class AppUiState(
    val screen: AppScreen = AppScreen.Welcome,
    val consent: Boolean = false,
    val modelsReady: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: String = "",
    /** Отдельные строки прогресса: транскрибация и Gemma качаются параллельно. */
    val speechProgress: String = "",
    val llmProgress: String = "",
    val llmReady: Boolean = false,
    val error: String? = null,
    val folderUri: Uri? = null,
    val folderName: String = "",
    val loadingFiles: Boolean = false,
    /** Список записей приходит из БД (Room), а не собирается из SAF на каждый показ. */
    val recordings: List<Recording> = emptyList(),
    val selectedRecording: Recording? = null,
    val transcription: Transcription = Transcription.Absent,
    /** Текущее резюме записи: из БД или только что сгенерированное. */
    val summary: Summary? = null,
    /** Резюме прямо сейчас генерируется. */
    val summarizing: Boolean = false,
    /** Прогресс распознавания, 0..100 (0 — оценка ещё не готова) */
    val transcriptionPercent: Int = 0,
    /** Текст прогресса для длинного разговора: «Фрагмент 3 из 15» */
    val summaryProgress: String = "",
    val summaryError: String? = null
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val container = AppContainer.get(app)

    var state by mutableStateOf(AppUiState())
        private set

    private val applicationContext = app.applicationContext
    private var folderJob: Job? = null
    private var continueJob: Job? = null
    private var summaryJob: Job? = null
    /** Конвейер обработки записи (распознавание + авторезюме) — его и отменяем. */
    private var processingJob: Job? = null
    private var detailsJob: Job? = null
    private var recordingsJob: Job? = null
    private var folderLoaded = false
    /** Пользователь отменил расшифровку этой записи — автозапуск при открытии не нужен. */
    private var transcriptionCancelled = false

    init {
        viewModelScope.launch {
            try {
                val settings = container.settings.current()
                val speechReady = withContext(Dispatchers.IO) { ModelStore.isReady(applicationContext) }
                val llmReady = withContext(Dispatchers.IO) { LlmStore.isReady(applicationContext) }
                state = state.copy(
                    modelsReady = speechReady,
                    llmReady = llmReady,
                    consent = settings.consentAccepted,
                    folderUri = settings.audioDirUri?.let(Uri::parse)
                )
                restoreSession(settings.audioDirUri, speechReady, llmReady)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(error = failureMessage(failure))
            }
        }
    }

    /**
     * Возвращает пользователя на экран записей после повторного запуска.
     * Согласие и папка берутся из DataStore, поэтому онбординг заново не проходится.
     */
    private fun restoreSession(folderUri: String?, speechReady: Boolean, llmReady: Boolean) {
        if (!state.consent || folderUri.isNullOrBlank()) return
        val uri = runCatching { Uri.parse(folderUri) }.getOrNull() ?: return
        folderLoaded = false
        // Модели могут быть ещё не скачаны — тогда ведём на их экран,
        // но сохранённую папку не теряем (иначе пользователь выбирает её заново).
        if (!speechReady || !llmReady) {
            state = state.copy(screen = AppScreen.Models, error = null)
            return
        }
        // Разрешение могло быть отозвано (очистка данных, сброс прав) — тогда
        // честно просим выбрать папку снова, а не показываем пустой список.
        if (!hasFolderAccess(uri)) {
            state = state.copy(
                screen = AppScreen.Folder,
                error = "Доступ к папке был отозван системой. Выберите её снова."
            )
            return
        }
        state = state.copy(
            screen = AppScreen.Recordings,
            loadingFiles = true,
            error = null
        )
        observeRecordings()
        loadFolder(uri)
    }

    /** Есть ли у приложения постоянный доступ к папке (SAF). */
    private fun hasFolderAccess(uri: Uri): Boolean = runCatching {
        applicationContext.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
    }.getOrDefault(false)

    /**
     * Запрашивает постоянный доступ к папке.
     *
     * Разрешение из `ACTION_OPEN_DOCUMENT_TREE` по умолчанию временное — оно живёт,
     * пока жив процесс. Без `takePersistableUriPermission` после перезапуска
     * приложение теряет папку, и пользователь вынужден выбирать её каждый раз.
     */
    private fun persistFolderAccess(uri: Uri) {
        runCatching {
            applicationContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun start() {
        if (state.screen == AppScreen.Welcome) {
            state = state.copy(screen = AppScreen.Consent, error = null)
        }
    }

    fun setConsent(value: Boolean) {
        state = state.copy(consent = value, error = null)
    }

    fun acceptConsent() {
        if (state.screen != AppScreen.Consent) return
        if (!state.consent) {
            state = state.copy(error = "Подтвердите согласие, чтобы продолжить.")
            return
        }
        state = state.copy(screen = AppScreen.Folder, error = null)
        viewModelScope.launch { container.settings.setConsentAccepted(true) }
    }

    fun selectFolder(uri: Uri) {
        if (state.screen == AppScreen.Folder || state.screen == AppScreen.Recordings) {
            persistFolderAccess(uri)
            loadFolder(uri)
        }
    }

    fun continueFromFolder() {
        if (state.screen != AppScreen.Folder || state.loadingFiles || continueJob?.isActive == true) return
        if (!state.consent || !folderLoaded || state.folderUri == null) {
            state = state.copy(error = "Выберите доступную папку с аудиозаписями.")
            return
        }
        continueJob = viewModelScope.launch {
            try {
                val ready = withContext(Dispatchers.IO) {
                    ModelStore.isReady(applicationContext) && LlmStore.isReady(applicationContext)
                }
                state = state.copy(
                    modelsReady = ModelStore.isReady(applicationContext),
                    llmReady = LlmStore.isReady(applicationContext),
                    screen = if (ready) AppScreen.Recordings else AppScreen.Models,
                    error = null
                )
                if (!ready) downloadModels() else observeRecordings()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(error = failureMessage(failure))
            }
        }
    }

    /**
     * Скачивает обе модели параллельно — GigaAM/WeSpeaker (распознавание) и Gemma (резюме) —
     * и показывает один общий прогресс.
     */
    fun downloadModels() {
        if (state.screen != AppScreen.Models || state.downloading) return
        state = state.copy(
            downloading = true,
            downloadProgress = "Подготовка моделей…",
            speechProgress = "",
            llmProgress = "",
            error = null
        )
        viewModelScope.launch {
            try {
                val speechDeferred = async(Dispatchers.IO) {
                    if (!ModelStore.isReady(applicationContext)) {
                        ModelStore.download(applicationContext) { progress ->
                            viewModelScope.launch(Dispatchers.Main.immediate) {
                                updateDownloads(speech = progress)
                            }
                        }
                    }
                }
                val llmDeferred = async(Dispatchers.IO) {
                    if (!LlmStore.isReady(applicationContext)) {
                        LlmStore.download(applicationContext) { progress ->
                            viewModelScope.launch(Dispatchers.Main.immediate) {
                                updateDownloads(llm = progress)
                            }
                        }
                    }
                }
                // Ошибка одной из загрузок не должна теряться — дожидаемся обеих.
                val failures = listOf(speechDeferred, llmDeferred)
                    .mapNotNull { deferred -> runCatching { deferred.await() }.exceptionOrNull() }
                currentCoroutineContext().ensureActive()
                failures.firstOrNull()?.let { throw it }

                val speechReady = withContext(Dispatchers.IO) { ModelStore.isReady(applicationContext) }
                val llmReady = withContext(Dispatchers.IO) { LlmStore.isReady(applicationContext) }
                if (!speechReady) throw IOException("Не все модели распознавания загружены. Повторите загрузку.")
                if (!llmReady) throw IOException("Модель Gemma загружена не полностью. Повторите загрузку.")

                state = state.copy(
                    screen = AppScreen.Recordings,
                    modelsReady = true,
                    llmReady = true,
                    downloading = false,
                    downloadProgress = "Модели готовы",
                    speechProgress = "",
                    llmProgress = "",
                    error = null
                )
                observeRecordings()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(downloading = false, error = failureMessage(failure))
            }
        }
    }

    /** Склеивает два параллельных прогресса в одну строку. */
    private fun updateDownloads(speech: String? = null, llm: String? = null) {
        val newSpeech = speech ?: state.speechProgress
        val newLlm = llm ?: state.llmProgress
        val parts = listOfNotNull(
            newSpeech.takeIf { it.isNotBlank() },
            newLlm.takeIf { it.isNotBlank() }
        )
        state = state.copy(
            speechProgress = newSpeech,
            llmProgress = newLlm,
            downloadProgress = if (parts.isEmpty()) state.downloadProgress else parts.joinToString(" · ")
        )
    }

    /** Подписка на список записей из БД (Room сам присылает изменения). */
    private fun observeRecordings() {
        if (recordingsJob?.isActive == true) return
        recordingsJob = viewModelScope.launch {
            container.observeRecordings.invoke()
                .catch { failure ->
                    currentCoroutineContext().ensureActive()
                    state = state.copy(error = failureMessage(failure))
                }
                .collect { recordings ->
                    state = state.copy(recordings = recordings)
                }
        }
    }

    fun openRecording(recording: Recording) {
        if (state.screen != AppScreen.Recordings && state.screen != AppScreen.Detail) return
        // Другая запись — своя история отмены.
        if (state.selectedRecording?.id != recording.id) transcriptionCancelled = false
        state = state.copy(
            screen = AppScreen.Detail,
            selectedRecording = recording,
            transcription = Transcription.Absent,
            summary = null,
            summaryError = null,
            error = null
        )
        observeDetails(recording)
        // Если расшифровки ещё нет — запускаем конвейер (транскрибация [+ резюме по настройке]).
        // Отменённую расшифровку повторно не запускаем автоматически: пользователь
        // прервал её намеренно и должен сам решить, начинать ли заново.
        viewModelScope.launch {
            val details = container.observeRecordingDetails(recording.id).first()
            val needsProcessing = details.transcription is Transcription.Absent
            if (needsProcessing && !transcriptionCancelled && recording.status.allowsTranscription) {
                process(recording, autoSummary = false)
            }
        }
    }

    fun retryTranscription() {
        if (state.screen != AppScreen.Detail) return
        // Явный повтор — значит автозапуск снова разрешён.
        transcriptionCancelled = false
        val recording = state.selectedRecording ?: return
        if (state.transcription is Transcription.Failed || state.transcription == Transcription.Absent) {
            process(recording, autoSummary = false)
        }
    }

    /**
     * Строит резюме из сохранённой расшифровки и сохраняет результат в БД.
     *
     * Для длинного разговора это несколько проходов модели (rolling summary),
     * поэтому прогресс отображается по фрагментам.
     */
    fun requestSummary() {
        val recording = state.selectedRecording ?: return
        val segments = (state.transcription as? Transcription.Ready)?.segments.orEmpty()
        if (segments.isEmpty() || state.summarizing) return

        summaryJob?.cancel()
        state = state.copy(
            summarizing = true,
            summary = null,
            summaryProgress = "Готовим резюме…",
            summaryError = null
        )
        summaryJob = viewModelScope.launch {
            try {
                val result = container.buildSummary(
                    segments = segments,
                    generate = { prompt, maxTokens, onToken ->
                        LlmEngine.generate(applicationContext, prompt, maxTokens) { piece ->
                            onToken(piece)
                        }
                    },
                    onProgress = { progress ->
                        withContext(Dispatchers.Main.immediate) {
                            state = state.copy(
                                summaryProgress = if (progress.total > 1) {
                                    "Обрабатываю фрагмент ${progress.done} из ${progress.total}…"
                                } else {
                                    "Готовим резюме…"
                                }
                            )
                        }
                    },
                    onToken = { piece ->
                        withContext(Dispatchers.Main.immediate) {
                            val prefix = state.summary?.text.orEmpty()
                            state = state.copy(summary = Summary(prefix + piece))
                        }
                    }
                )
                currentCoroutineContext().ensureActive()

                if (result.unsupportedNumbers.isNotEmpty()) {
                    android.util.Log.w(
                        "GigaStt",
                        "Резюме: не подтверждённые источником числа ${result.unsupportedNumbers}"
                    )
                }
                val summary = Summary(text = result.text, createdAt = System.currentTimeMillis())
                container.recordings.saveSummary(recording.id, summary)
                container.recordings.updateStatus(recording.id, Recording.RecordingStatus.Done)
                state = state.copy(
                    summary = summary,
                    summarizing = false,
                    summaryProgress = "",
                    summaryError = null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                android.util.Log.e("GigaStt", "Резюме: ошибка LLM", failure)
                state = state.copy(summarizing = false, summaryProgress = "", summaryError = failureMessage(failure))
            } catch (failure: LinkageError) {
                currentCoroutineContext().ensureActive()
                android.util.Log.e("GigaStt", "Резюме: ошибка загрузки нативной библиотеки", failure)
                state = state.copy(summarizing = false, summaryProgress = "", summaryError = failureMessage(failure))
            }
        }
    }

    fun back() {
        val destination = when (state.screen) {
            AppScreen.Detail -> AppScreen.Recordings
            AppScreen.Folder -> AppScreen.Consent
            AppScreen.Consent -> AppScreen.Welcome
            AppScreen.Models -> if (state.downloading) return else AppScreen.Folder
            else -> return
        }
        if (state.screen == AppScreen.Folder) {
            folderJob?.cancel()
            continueJob?.cancel()
        }
        if (state.screen == AppScreen.Detail) {
            summaryJob?.cancel()
            detailsJob?.cancel()
        }
        state = state.copy(
            screen = destination,
            selectedRecording = null,
            loadingFiles = false,
            summarizing = false,
            error = null
        )
    }

    fun refreshRecordings() {
        if (state.screen != AppScreen.Folder && state.screen != AppScreen.Recordings) return
        state.folderUri?.let { loadFolder(it) }
    }

    fun toggleFavourite(recording: Recording) {
        viewModelScope.launch {
            runCatching { container.toggleFavourite(recording) }
        }
    }

    /**
     * Перечитывает папку через SAF и регистрирует новые файлы в БД
     * («Обнаружение новых аудиозаписей»).
     */
    private fun loadFolder(uri: Uri) {
        folderJob?.cancel()
        continueJob?.cancel()
        folderLoaded = false
        state = state.copy(
            folderUri = uri,
            folderName = "",
            loadingFiles = true,
            error = null
        )
        folderJob = viewModelScope.launch {
            try {
                val folder = withContext(Dispatchers.IO) { queryFolder(applicationContext, uri) }
                // Сначала сохраняем папку, потом сканируем: ScanRecordingsUseCase
                // сверяется с сохранённой папкой и без неё молча возвращает пустой
                // результат. При обратном порядке (было раньше) первый выбор папки
                // ничего не регистрировал — список оставался пустым до повторного входа.
                container.settings.setAudioDirUri(uri.toString())
                // Регистрация в БД: новые файлы появятся в списке сами (Room Flow).
                val scan = container.scanRecordings(
                    folder.recordings.map { file ->
                        Recording(
                            title = file.name,
                            fileUri = file.uri.toString(),
                            dateTime = file.modifiedAt,
                            sizeBytes = file.sizeBytes
                        )
                    }
                )
                folderLoaded = true
                state = state.copy(
                    folderName = folder.name,
                    loadingFiles = false,
                    error = null
                )
                // Ранее выбранная папка могла быть не сохранена — подписка идемпотентна.
                observeRecordings()
                if (scan.added.isEmpty() && state.recordings.isEmpty()) {
                    state = state.copy(recordings = emptyList())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                // Доступ отозван — сбрасываем сохранённую папку, чтобы не зациклиться
                // на ошибке и попросить выбрать её заново.
                if (failure is SecurityException) {
                    container.settings.setAudioDirUri(null)
                    state = state.copy(
                        screen = AppScreen.Folder,
                        loadingFiles = false,
                        folderUri = null,
                        folderName = "",
                        recordings = emptyList(),
                        error = "Нет доступа к папке. Выберите её снова."
                    )
                } else {
                    state = state.copy(loadingFiles = false, error = failureMessage(failure))
                }
            }
        }
    }

    /** Наблюдение за карточкой записи: расшифровка и резюме приходят из БД. */
    private fun observeDetails(recording: Recording) {
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            container.observeRecordingDetails(recording.id)
                .catch { failure ->
                    currentCoroutineContext().ensureActive()
                    state = state.copy(error = failureMessage(failure))
                }
                .collect { details ->
                    // Резюме, которое сейчас генерируется, не перетираем промежуточным значением.
                    val summary = if (state.summarizing) state.summary ?: details.summary else details.summary
                    state = state.copy(
                        selectedRecording = details.recording,
                        transcription = details.transcription,
                        summary = summary
                    )
                }
        }
    }

    /**
     * Запускает конвейер обработки через domain-слой.
     * Транскрибация и резюме остаются в приложении (gigastt и llama.cpp), но управление
     * порядком, статусами и сохранением — в [ProcessRecordingUseCase].
     */
    private fun process(recording: Recording, autoSummary: Boolean) {
        processingJob?.cancel()
        processingJob = viewModelScope.launch {
            state = state.copy(transcription = Transcription.Processing, transcriptionPercent = 0, error = null)
            // Нативный движок работает одним блокирующим вызовом и прогресса не отдаёт.
            // Показываем оценочный процент: длительность аудио × реальный коэффициент
            // обработки (ASR обычно быстрее реального времени). До 100% не доводим —
            // 100% ставим только по факту готовности.
            val durationMs = withContext(Dispatchers.IO) { audioDurationMs(recording.fileUri) }
            val progress = launch {
                val estimatedMs = (durationMs * ASR_REAL_TIME_FACTOR).toLong().coerceAtLeast(3_000)
                val startedAt = System.currentTimeMillis()
                state = state.copy(transcriptionPercent = 1)
                while (true) {
                    val elapsed = System.currentTimeMillis() - startedAt
                    val percent = (elapsed * 100 / estimatedMs).toInt().coerceIn(1, 95)
                    state = state.copy(transcriptionPercent = percent)
                    kotlinx.coroutines.delay(400)
                }
            }
            try {
                val result = container.processRecording(
                    recording = recording,
                    transcribe = { target -> NativeWorker.transcribe(applicationContext, target) },
                    summarize = { segments ->
                        // Авторезюме идёт тем же путём, что и ручное: чанкование +
                        // rolling summary. Стримить в UI здесь некому, колбэк пустой.
                        container.buildSummary(
                            segments = segments,
                            generate = { prompt, maxTokens, onToken ->
                                LlmEngine.generate(applicationContext, prompt, maxTokens) { piece ->
                                    onToken(piece)
                                }
                            }
                        ).text
                    },
                    autoSummary = autoSummary && state.llmReady
                )
                currentCoroutineContext().ensureActive()
                if (result.error != null) {
                    state = state.copy(error = failureMessage(result.error), transcriptionPercent = 0)
                } else {
                    state = state.copy(transcriptionPercent = 100)
                }
            } finally {
                progress.cancel()
            }
        }
    }

    /** Длительность аудио — нужна для оценки прогресса распознавания. */
    private fun audioDurationMs(uri: String): Long = runCatching {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(applicationContext, Uri.parse(uri))
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    /**
     * Отменяет идущую расшифровку. В отличие от «назад», пользователь остаётся
     * на карточке записи и может запустить распознавание заново.
     *
     * Отменяется весь конвейер: если авторезюме уже началось, оно тоже
     * прерывается — без расшифровки строить его не из чего. Недообработанная
     * запись возвращается в статус `New`, иначе в списке она навсегда останется
     * со статусом «Распознаётся».
     */
    fun cancelTranscription() {
        if (state.screen != AppScreen.Detail) return
        val recording = state.selectedRecording ?: return
        val running = state.transcription is Transcription.Processing ||
            recording.status == Recording.RecordingStatus.Transcribing ||
            recording.status == Recording.RecordingStatus.Summarizing
        if (!running) return

        transcriptionCancelled = true
        processingJob?.cancel()
        processingJob = null
        summaryJob?.cancel()
        summaryJob = null
        // Отмена кооперативная: `Engine.transcribeFile` в gigastt-uniffi блокирующий
        // и не умеет себя прервать, поэтому текущий файл досчитается в фоновом
        // потоке, а его результат просто не будет сохранён. Пользователь при этом
        // не ждёт: сразу видит «отменено» и может вернуться к списку.
        // Если запустить расшифровку заново, она встанет в очередь за текущей —
        // воркер однопоточный, чтобы две модели не делили память телефона.
        state = state.copy(
            transcription = Transcription.Failed(TRANSCRIPTION_CANCELLED_MESSAGE),
            summarizing = false,
            summaryError = null,
            error = null
        )
        viewModelScope.launch {
            // Отменённый processingJob мёртв, поэтому статус откатываем отдельно.
            runCatching {
                container.recordings.updateStatus(recording.id, Recording.RecordingStatus.New)
            }
        }
    }
}

/** Показывается на карточке после отмены — тем же путём, что и ошибки распознавания. */
private const val TRANSCRIPTION_CANCELLED_MESSAGE = "Расшифровка отменена."

private data class RecordingFolderFile(val uri: Uri, val name: String, val modifiedAt: Long, val sizeBytes: Long)

private data class RecordingFolder(val name: String, val recordings: List<RecordingFolderFile>)

private suspend fun queryFolder(context: Context, treeUri: Uri): RecordingFolder {
    val coroutineContext = currentCoroutineContext()
    coroutineContext.ensureActive()
    val resolver = context.contentResolver
    val documentId = DocumentsContract.getTreeDocumentId(treeUri)
    val directoryUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
    val name = resolver.query(
        directoryUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
        null, null, null
    )?.use { cursor ->
        if (!cursor.moveToFirst() || cursor.getString(1) != DocumentsContract.Document.MIME_TYPE_DIR) {
            throw IOException("Выбранная папка недоступна.")
        }
        cursor.getString(0) ?: documentId.substringAfterLast(':')
    } ?: throw IOException("Не удалось открыть выбранную папку.")

    coroutineContext.ensureActive()
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
    val documents = resolver.query(
        childrenUri,
        arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        ),
        null, null, null
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val modifiedColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        buildList<AudioDocument> {
            while (cursor.moveToNext()) {
                coroutineContext.ensureActive()
                val id = cursor.getString(idColumn) ?: continue
                val displayName = cursor.getString(nameColumn) ?: "audio"
                add(
                    AudioDocument(
                        id, displayName, cursor.getString(mimeColumn),
                        if (modifiedColumn < 0 || cursor.isNull(modifiedColumn)) 0L
                        else cursor.getLong(modifiedColumn).coerceAtLeast(0L),
                        if (sizeColumn < 0 || cursor.isNull(sizeColumn)) 0L
                        else cursor.getLong(sizeColumn).coerceAtLeast(0L)
                    )
                )
            }
        }
    } ?: throw IOException("Не удалось прочитать список записей. Выберите папку заново.")

    coroutineContext.ensureActive()
    return RecordingFolder(
        name,
        sortedAudioDocuments(documents).map {
            RecordingFolderFile(
                DocumentsContract.buildDocumentUriUsingTree(treeUri, it.documentId),
                it.name, it.modifiedAt, it.sizeBytes
            )
        }
    )
}

// A single process-lifetime queue also prevents concurrent model installs across ViewModels.
private object NativeWorker {
    val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "gigastt-worker")
    }.asCoroutineDispatcher()

    private var engine: Engine? = null

    /** Распознавание речи: возвращает сегменты и соответствие «номер спикера → код». */
    suspend fun transcribe(context: Context, recording: Recording): ProcessRecordingUseCase.RecognitionOutput =
        withContext(dispatcher) {
            ensureActive()
            val uri = Uri.parse(recording.fileUri)
            val temporary = File.createTempFile("recording-", ".${extensionFor(context, uri, recording.title)}", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: throw IOException("Не удалось открыть аудиозапись. Проверьте доступ к папке.")
                ensureActive()
                val loadedEngine = engine ?: Engine(ModelStore.dir(context).absolutePath).also { engine = it }
                ensureActive()
                val transcript = loadedEngine.transcribeFile(temporary.absolutePath)
                ensureActive()
                // Диаризация склонна дробить голоса: короткие «Ага», «Хорошо»
                // получают новый номер. Нормализуем до сохранения, иначе
                // лишние спикеры попадают и в UI, и в промпт резюме.
                val segments = app.gigastt.demo.domain.transcription.SpeakerNormalizer.normalize(
                    groupTranscriptSegments(transcript.words.map {
                        TranscriptWord(it.text, it.startS, it.endS, it.speaker)
                    })
                )
                ProcessRecordingUseCase.RecognitionOutput(
                    segments = segments,
                    durationMs = (transcript.durationS * 1000).toLong(),
                    // Код спикера стабилен между запусками: «S<номер>».
                    speakerCodes = segments.mapNotNull { it.speakerNumber }.distinct()
                        .associateWith { "S$it" }
                )
            } finally {
                temporary.delete()
            }
        }

    private fun extensionFor(context: Context, uri: Uri, name: String): String {
        val extension = name.substringAfterLast('.', "")
        if (extension.length in 1..10 && extension.all { it.isLetterOrDigit() }) return extension
        val mime = context.contentResolver.getType(uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    }
}

private fun failureMessage(failure: Throwable): String {
    val causes = generateSequence(failure) { it.cause }.take(10).toList()
    // Нативная ошибка распознавания: именно JNA/uniffi не смогли загрузить свои .so.
    // TVM (`org.apache.tvm.*`) — это LLM-движок, и сюда его относить нельзя.
    val isSpeechLinkage = causes.any {
        it.javaClass.name.startsWith("com.sun.jna") ||
            it.javaClass.name.startsWith("uniffi")
    }
    return when {
        causes.any { it is UnknownHostException } ->
            "Нет подключения к интернету. Он нужен только для первой загрузки моделей."
        isSpeechLinkage ->
            "Не удалось загрузить нативную библиотеку gigastt/onnxruntime. Для распознавания нужно устройство arm64: " +
                rootCauseText(failure)
        causes.any { it.javaClass.name.contains("InvalidAudio") } ->
            "Не удалось прочитать аудио: формат не поддерживается или файл повреждён."
        causes.any { it.javaClass.name.contains("ModelNotFound") } ->
            "Не удалось загрузить модель: " + rootCauseText(failure)
        causes.any { it is SecurityException } ->
            "Нет доступа к папке или записи. Выберите папку заново."
        else -> rootCauseText(failure)
    }
}

/**
 * Самая информативная часть цепочки: класс и сообщение корневой причины.
 * Без этого пользователь видит только ыысшую обёртку (например, `ExceptionInInitializerError`).
 */
private fun rootCauseText(failure: Throwable): String {
    val root = generateSequence(failure) { it.cause }.last()
    val message = root.message?.takeIf { it.isNotBlank() }
    return if (message != null) "${root.javaClass.simpleName}: $message" else root.javaClass.simpleName
}
