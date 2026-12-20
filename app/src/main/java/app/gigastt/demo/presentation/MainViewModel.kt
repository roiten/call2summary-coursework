package app.gigastt.demo.presentation

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.App
import app.gigastt.demo.background.BackgroundScan
import app.gigastt.demo.background.ProgressNotifications
import app.gigastt.demo.data.local.AppDatabase
import app.gigastt.demo.data.scanner.FolderObserver
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import app.gigastt.demo.domain.usecase.RecordingProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.job

@OptIn(FlowPreview::class)
class MainViewModel(private val app: App) : ViewModel() {

    private val recordings: RecordingRepository = app.container.recordings
    private val settingsRepo: SettingsRepository = app.container.settings
    private val downloader = app.container.downloader
    private val folderSync = app.container.folderSync
    private val processor: RecordingProcessor = app.container.processor

    private val _state = MutableStateFlow(ListUiState())
    val state: StateFlow<ListUiState> = _state.asStateFlow()

    private var started = false
    private var sessionReady = false
    private var activeFolderUri: Uri? = null
    private var folderJob: Job? = null
    private var observerJob: Job? = null
    private var downloadJob: Job? = null
    private val downloadGeneration = AtomicLong(0L)

    fun start() {
        if (started) return
        started = true

        viewModelScope.launch {
            recordings.observeAll().collect { list ->
                _state.update {
                    it.copy(
                        recordings = list,
                        loading = false,
                        storageBytes = currentDatabaseBytes()
                    )
                }
            }
        }

        viewModelScope.launch {
            processor.progress.collect { map ->
                _state.update { it.copy(progress = map) }
            }
        }

        viewModelScope.launch {
            settingsRepo.settings.collect { settings ->
                val parsed = settings.folderUri?.let(Uri::parse)
                val accessible = parsed != null && hasFolderAccess(parsed)
                if (sessionReady && parsed != null && parsed != activeFolderUri && accessible) {
                    activeFolderUri = parsed
                    observerJob?.cancel()
                    folderJob?.cancel()
                    folderJob = viewModelScope.launch { syncFolder(parsed) }
                    startFolderObserver(parsed)
                } else if (parsed == null) {
                    activeFolderUri = null
                    observerJob?.cancel()
                }
                _state.update {
                    it.copy(
                        consent = settings.consentAccepted,
                        autoTranscribe = settings.autoTranscribe,
                        autoSummary = settings.autoSummary,
                        folderUri = parsed.takeIf { accessible },
                        folderName = if (accessible) it.folderName else "",
                        folderFileCount = if (accessible) it.folderFileCount else 0
                    )
                }
            }
        }

        viewModelScope.launch {
            val settings = settingsRepo.current()
            val speech = downloader.speechReady()
            val llm = downloader.llmReady()
            val speechSizeMb = downloader.speechSizeMb()
            val llmSizeMb = downloader.llmSizeMb()
            val speechProgress = if (speech) 1f else downloader.speechProgressOnDisk()
            val llmProgress = if (llm) 1f else downloader.llmProgressOnDisk()
            _state.update {
                it.copy(
                    consent = settings.consentAccepted,
                    autoTranscribe = settings.autoTranscribe,
                    autoSummary = settings.autoSummary,
                    speechReady = speech,
                    llmReady = llm,
                    modelsReady = speech && llm,
                    llmSizeMb = llmSizeMb,
                    speechSizeMb = speechSizeMb,
                    speechProgress = speechProgress,
                    llmProgress = llmProgress,
                    overallProgress = if (speech && llm) 1f else overallProgress(
                        speechProgress,
                        llmProgress,
                        speechSizeMb,
                        llmSizeMb
                    )
                )
            }
            val parsed = settings.folderUri?.let(Uri::parse)
            if (parsed != null) {
                if (hasFolderAccess(parsed)) {
                    activeFolderUri = parsed
                    syncFolder(parsed)
                    startFolderObserver(parsed)
                    BackgroundScan.runNow(app)
                } else {
                    activeFolderUri = null
                    _state.update {
                        it.copy(
                            folderUri = null,
                            folderName = "",
                            folderFileCount = 0,
                            folderError = "Нет доступа к папке. Выберите папку с записями снова."
                        )
                    }
                }
            }
            sessionReady = true
            _state.update { it.copy(initialized = true) }
        }
    }

    private fun hasFolderAccess(uri: Uri): Boolean =
        runCatching {
            app.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        }.getOrDefault(false)

    private fun currentDatabaseBytes(): Long = runCatching {
        val path = app.getDatabasePath(AppDatabase.NAME).path
        File(path).length()
    }.getOrDefault(0L)

    private suspend fun syncFolder(uri: Uri): Boolean {
        _state.update { it.copy(folderLoading = true, loading = true, folderError = null, error = null) }
        return try {
            val result = withContext(Dispatchers.IO) { folderSync.sync(uri) }
            _state.update {
                it.copy(
                    folderUri = uri,
                    folderName = result.folder.name,
                    folderFileCount = result.folder.files.size,
                    folderLoading = false,
                    loading = false,
                    storageBytes = currentDatabaseBytes()
                )
            }
            maybeAutoProcess(result.newRecordings)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val message = failureMessage(error)
            _state.update {
                it.copy(
                    folderLoading = false,
                    loading = false,
                    folderError = message,
                    error = message
                )
            }
            false
        }
    }

    private suspend fun maybeAutoProcess(newRecordings: List<Recording>) {
        if (newRecordings.isEmpty()) return
        val settings = settingsRepo.current()
        val enabled = settings.consentAccepted && settings.autoTranscribe &&
            settings.autoTranscribeEnabledAt > 0L
        if (!enabled) return
        val speechReady = downloader.speechReady()
        if (!speechReady) return
        val pending = newRecordings.filter { it.date >= settings.autoTranscribeEnabledAt }
        if (pending.isEmpty()) return
        app.appScope.launch {
            for (recording in pending) {
                if (processor.isRunning(recording.id)) continue
                ProgressNotifications.notifyProcessing(
                    app,
                    "Обработка записей",
                    recording.title,
                    null
                )
                runCatching { processor.process(recording.id, settings.autoSummary) }
            }
            ProgressNotifications.cancelProcessing(app)
        }
    }

    private fun startFolderObserver(uri: Uri) {
        observerJob?.cancel()
        observerJob = viewModelScope.launch {
            FolderObserver.observe(app, uri)
                .debounce(900)
                .collect {
                    if (activeFolderUri == uri) {
                        folderJob?.cancel()
                        folderJob = viewModelScope.launch { syncFolder(uri) }
                    }
                }
        }
    }

    fun acceptConsent() = setConsent(true)

    fun setConsent(accepted: Boolean) {
        viewModelScope.launch {
            runCatching { settingsRepo.setConsent(accepted) }
                .onFailure { _state.update { s -> s.copy(error = failureMessage(it)) } }
        }
    }

    /**
     * Вызывается после SAF-диалога выбора папки. Берёт постоянное разрешение,
     * сохраняет URI и сразу запускает синхронизацию.
     */
    fun selectFolder(uri: Uri) {
        viewModelScope.launch {
            try {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                try {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    _state.update {
                        it.copy(folderError = "Не удалось получить постоянный доступ к папке.")
                    }
                    return@launch
                }
            }
            val current = settingsRepo.current()
            if (current.autoTranscribeEnabledAt == 0L && current.autoTranscribe) {
                settingsRepo.setAutoTranscribe(true)
            }
            settingsRepo.setFolder(uri.toString())
            activeFolderUri = uri
            folderJob?.cancel()
            observerJob?.cancel()
            val synced = syncFolder(uri)
            startFolderObserver(uri)
            if (synced) BackgroundScan.runNow(app)
        }
    }

    fun refreshRecordings() {
        val uri = activeFolderUri ?: return
        viewModelScope.launch {
            folderJob?.cancel()
            folderJob = viewModelScope.launch { syncFolder(uri) }
        }
    }

    fun refreshModels() {
        viewModelScope.launch {
            val speech = downloader.speechReady()
            val llm = downloader.llmReady()
            val speechSizeMb = downloader.speechSizeMb()
            val llmSizeMb = downloader.llmSizeMb()
            val speechProgress = if (speech) 1f else downloader.speechProgressOnDisk()
            val llmProgress = if (llm) 1f else downloader.llmProgressOnDisk()
            _state.update {
                it.copy(
                    speechReady = speech,
                    llmReady = llm,
                    modelsReady = speech && llm,
                    llmSizeMb = llmSizeMb,
                    speechSizeMb = speechSizeMb,
                    speechProgress = speechProgress,
                    llmProgress = llmProgress,
                    overallProgress = if (speech && llm) 1f else overallProgress(
                        speechProgress,
                        llmProgress,
                        speechSizeMb,
                        llmSizeMb
                    )
                )
            }
        }
    }

    fun downloadModels() {
        if (downloadJob?.isActive == true) return
        val previousJob = downloadJob
        val generation = downloadGeneration.incrementAndGet()

        val speechOnDisk = runCatching { downloader.speechProgressOnDisk() }.getOrDefault(0f)
        val llmOnDisk = runCatching { downloader.llmProgressOnDisk() }.getOrDefault(0f)
        _state.update { current ->
            val speechSizeMb = current.speechSizeMb
            val llmSizeMb = current.llmSizeMb
            val speechProgress = when {
                current.speechReady -> 1f
                speechOnDisk > 0f -> speechOnDisk
                else -> 0f
            }
            val llmProgress = when {
                current.llmReady -> 1f
                llmOnDisk > 0f -> llmOnDisk
                else -> 0f
            }
            current.copy(
                downloading = true,
                downloadError = null,
                downloadProgress = if (speechProgress > 0f || llmProgress > 0f) {
                    "Продолжаем загрузку…"
                } else {
                    "Подготовка к загрузке…"
                },
                speechProgress = speechProgress,
                llmProgress = llmProgress,
                overallProgress = overallProgress(
                    speechProgress = speechProgress,
                    llmProgress = llmProgress,
                    speechSizeMb = speechSizeMb,
                    llmSizeMb = llmSizeMb
                )
            )
        }

        downloadJob = viewModelScope.launch {
            // Ждём завершения предыдущей (отменённой) попытки, чтобы старый поток
            // не писал в тот же .part-файл одновременно с новым.
            if (previousJob != null) {
                runCatching { previousJob.join() }
            }
            if (downloadGeneration.get() != generation) return@launch
            val myJob = coroutineContext[Job]
            val active = { downloadGeneration.get() == generation && myJob?.isActive == true }

            try {
                downloader.downloadAll(isActive = active) { key, message ->
                    if (downloadGeneration.get() != generation) return@downloadAll
                    val percent = parsePercent(message)
                    _state.update { current ->
                        val speechProgress = when {
                            key == "speech" -> percent?.coerceIn(0f, 1f) ?: current.speechProgress
                            current.speechReady -> 1f
                            else -> current.speechProgress ?: 0f
                        }
                        val llmProgress = when {
                            key == "llm" -> percent?.coerceIn(0f, 1f) ?: current.llmProgress
                            current.llmReady -> 1f
                            else -> current.llmProgress ?: 0f
                        }
                        val overall = overallProgress(
                            speechProgress = speechProgress ?: 0f,
                            llmProgress = llmProgress ?: 0f,
                            speechSizeMb = current.speechSizeMb,
                            llmSizeMb = current.llmSizeMb
                        )
                        current.copy(
                            downloadProgress = message,
                            speechProgress = speechProgress,
                            llmProgress = llmProgress,
                            overallProgress = overall
                        )
                    }
                    val overallPercent = _state.value.overallProgress
                        ?.let { (it * 100).toInt() }
                    ProgressNotifications.notifyModelProgress(
                        app,
                        "Загрузка моделей",
                        message,
                        overallPercent
                    )
                }
                if (downloadGeneration.get() != generation) return@launch
                val speech = downloader.speechReady()
                val llm = downloader.llmReady()
                val speechProgress = if (speech) 1f else downloader.speechProgressOnDisk()
                val llmProgress = if (llm) 1f else downloader.llmProgressOnDisk()
                _state.update {
                    it.copy(
                        downloading = false,
                        speechReady = speech,
                        llmReady = llm,
                        modelsReady = speech && llm,
                        speechProgress = speechProgress,
                        llmProgress = llmProgress,
                        overallProgress = if (speech && llm) {
                            1f
                        } else {
                            overallProgress(
                                speechProgress,
                                llmProgress,
                                it.speechSizeMb,
                                it.llmSizeMb
                            )
                        },
                        downloadProgress = if (speech && llm) "Модели загружены" else "",
                        downloadError = null
                    )
                }
            } catch (cancelled: CancellationException) {
                if (downloadGeneration.get() == generation) {
                    _state.update { it.copy(downloading = false) }
                }
                throw cancelled
            } catch (error: Throwable) {
                if (downloadGeneration.get() == generation) {
                    val speech = runCatching { downloader.speechReady() }.getOrDefault(false)
                    val llm = runCatching { downloader.llmReady() }.getOrDefault(false)
                    val speechProgress = if (speech) {
                        1f
                    } else {
                        runCatching { downloader.speechProgressOnDisk() }.getOrDefault(0f)
                    }
                    val llmProgress = if (llm) {
                        1f
                    } else {
                        runCatching { downloader.llmProgressOnDisk() }.getOrDefault(0f)
                    }
                    _state.update {
                        it.copy(
                            downloading = false,
                            speechReady = speech,
                            llmReady = llm,
                            modelsReady = speech && llm,
                            speechProgress = speechProgress,
                            llmProgress = llmProgress,
                            overallProgress = overallProgress(
                                speechProgress,
                                llmProgress,
                                it.speechSizeMb,
                                it.llmSizeMb
                            ),
                            downloadError = failureMessage(error),
                            downloadProgress = ""
                        )
                    }
                }
            } finally {
                if (downloadGeneration.get() == generation) {
                    ProgressNotifications.cancelModel(app)
                }
            }
        }
    }

    fun pauseDownload() {
        downloadGeneration.incrementAndGet()
        if (downloadJob?.isActive == true) {
            downloadJob?.cancel()
        }
        downloader.cancelActiveDownload()
        val speechOnDisk = runCatching { downloader.speechProgressOnDisk() }.getOrDefault(0f)
        val llmOnDisk = runCatching { downloader.llmProgressOnDisk() }.getOrDefault(0f)
        _state.update { current ->
            val speechProgress = if (current.speechReady) 1f else speechOnDisk
            val llmProgress = if (current.llmReady) 1f else llmOnDisk
            current.copy(
                downloading = false,
                downloadProgress = if (current.modelsReady) "" else "Загрузка приостановлена",
                speechProgress = speechProgress,
                llmProgress = llmProgress,
                overallProgress = overallProgress(
                    speechProgress,
                    llmProgress,
                    current.speechSizeMb,
                    current.llmSizeMb
                )
            )
        }
        ProgressNotifications.cancelModel(app)
    }

    fun setAutoTranscribe(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { settingsRepo.setAutoTranscribe(enabled) }
                .onFailure { _state.update { s -> s.copy(error = failureMessage(it)) } }
            if (enabled) BackgroundScan.runNow(app)
        }
    }

    fun setAutoSummary(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { settingsRepo.setAutoSummary(enabled) }
                .onFailure { _state.update { s -> s.copy(error = failureMessage(it)) } }
        }
    }

    fun toggleFavourite(recording: Recording) {
        viewModelScope.launch {
            runCatching { recordings.setFavourite(recording.id, !recording.isFavourite) }
                .onFailure { _state.update { s -> s.copy(error = failureMessage(it)) } }
        }
    }

    fun deleteRecording(recording: Recording, deleteAudio: Boolean) {
        viewModelScope.launch {
            try {
                processor.cancel(recording.id)
                if (deleteAudio) {
                    deleteAudioDocument(recording.fileUri)
                }
                recordings.delete(recording.id)
                _state.update { it.copy(storageBytes = currentDatabaseBytes()) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(error = failureMessage(error)) }
            }
        }
    }

    fun clearAllResults() {
        viewModelScope.launch {
            try {
                recordings.clearResults()
                _state.update {
                    it.copy(
                        error = null,
                        storageBytes = currentDatabaseBytes()
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { it.copy(error = failureMessage(error)) }
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun dismissFolderError() {
        _state.update { it.copy(folderError = null) }
    }

    private fun deleteAudioDocument(fileUri: String) {
        val uri = Uri.parse(fileUri)
        try {
            DocumentsContract.deleteDocument(app.contentResolver, uri)
        } catch (error: Throwable) {
            throw IllegalStateException("Не удалось удалить аудиофайл из папки записей.")
        }
    }

    private fun parsePercent(message: String): Float? {
        val match = PERCENT.find(message) ?: return if (
            message.contains("готово", ignoreCase = true) ||
            message.contains("уже загружена", ignoreCase = true)
        ) {
            1f
        } else {
            null
        }
        return (match.groupValues[1].toFloatOrNull() ?: 0f) / 100f
    }

    private fun overallProgress(
        speechProgress: Float,
        llmProgress: Float,
        speechSizeMb: Long,
        llmSizeMb: Long
    ): Float {
        val speechWeight = speechSizeMb.coerceAtLeast(1L).toFloat()
        val llmWeight = llmSizeMb.coerceAtLeast(1L).toFloat()
        val total = speechWeight + llmWeight
        return ((speechProgress.coerceIn(0f, 1f) * speechWeight) +
            (llmProgress.coerceIn(0f, 1f) * llmWeight)) / total
    }

    companion object {
        private val PERCENT = Regex("(\\d{1,3})\\s*%")
    }
}
