package app.gigastt.demo.presentation

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.App
import app.gigastt.demo.background.BackgroundScan
import app.gigastt.demo.data.FolderObserver
import app.gigastt.demo.data.FolderSync
import app.gigastt.demo.domain.model.Recording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.gigastt.demo.presentation.Screen.Onboarding.Step

/** Список записей, онбординг и настройки. */
class MainViewModel(private val app: App) : ViewModel() {

    var state by mutableStateOf(ListUiState())
        private set

    private var allRecordings: List<Recording> = emptyList()
    private var folderJob: Job? = null
    private var observerJob: Job? = null

    /**
     * URI файлов, которые уже были в папке в момент последней полной синхронизации.
     * Только файлы, добавленные ПОСЛЕ этого снимка, будут запускать автообработку.
     */
    private var knownFileUris: Set<String> = emptySet()

    init {
        val settings = app.settings.get()
        state = state.copy(
            consent = settings.consentAccepted,
            folderUri = settings.folderUri?.let(Uri::parse),
            autoTranscribe = settings.autoTranscribe,
            autoSummary = settings.autoSummary
        )
        viewModelScope.launch {
            app.recordings.observeAll().collect {
                allRecordings = it
                publish()
            }
        }
        viewModelScope.launch { restoreSession() }
    }

    private suspend fun restoreSession() {
        val folder = state.folderUri
        state = state.copy(modelsReady = app.downloader.speechReady(), llmReady = app.downloader.llmReady())
        if (!state.consent || folder == null) return
        when {
            !state.modelsReady || !state.llmReady -> state = state.copy(screen = Screen.Onboarding(Step.Models))
            !hasFolderAccess(folder) -> state = state.copy(
                screen = Screen.Onboarding(Step.Folder),
                error = "Доступ к папке был отозван системой. Выберите её снова."
            )
            else -> {
                state = state.copy(screen = Screen.Recordings)
                loadFolder(folder)
            }
        }
    }

    private fun hasFolderAccess(uri: Uri): Boolean = runCatching {
        app.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }.getOrDefault(false)

    private fun publish() {
        val folder = state.folderUri
        state = state.copy(recordings = allRecordings.filter { FolderSync.belongs(it.fileUri, folder) })
    }

    fun start() {
        if (state.screen == Screen.Onboarding(Step.Welcome)) {
            state = state.copy(screen = Screen.Onboarding(Step.Consent), error = null)
        }
    }

    fun setConsent(value: Boolean) {
        state = state.copy(consent = value, error = null)
    }

    fun acceptConsent() {
        if (!state.consent) {
            state = state.copy(error = "Подтвердите согласие, чтобы продолжить.")
            return
        }
        app.settings.setConsent(true)
        state = state.copy(screen = Screen.Onboarding(Step.Folder), error = null)
    }

    fun selectFolder(uri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        loadFolder(uri)
    }

    fun refreshRecordings() {
        state.folderUri?.let(::loadFolder)
    }

    /** Сохраняет папку, регистрирует её файлы и запускает фоновую проверку. */
    private fun loadFolder(uri: Uri) {
        folderJob?.cancel()
        observerJob?.cancel()
        app.settings.setFolder(uri.toString())
        state = state.copy(folderUri = uri, folderName = "", loading = true, error = null)
        publish()
        folderJob = viewModelScope.launch {
            try {
                val folder = withContext(Dispatchers.IO) { app.folderSync.sync(uri) }
                // После полной синхронизации запоминаем, какие URI уже были в папке.
                // Только файлы, появившиеся ПОСЛЕ этого момента, будут новыми.
                knownFileUris = folder.files.map { it.uri }.toHashSet()
                state = state.copy(folderName = folder.name, loading = false)
                // Запускаем подписку на изменения в папке (пока приложение открыто)
                startFolderObserver(uri)
                BackgroundScan.runNow(app)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (failure is SecurityException) {
                    app.settings.setFolder(null)
                    state = state.copy(
                        screen = Screen.Onboarding(Step.Folder),
                        folderUri = null,
                        loading = false,
                        error = "Нет доступа к папке. Выберите её снова."
                    )
                    publish()
                } else {
                    state = state.copy(loading = false, error = failureMessage(failure))
                }
            }
        }
    }

    /**
     * Подписывается на ContentObserver для SAF-дерева пока ViewModel жива.
     * При каждом уведомлении сканирует папку, регистрирует новые файлы и,
     * если включена авторасшифровка, запускает обработку каждого нового файла.
     *
     * Только файлы, которых не было в [knownFileUris] на момент последней синхронизации,
     * считаются «новыми» и запускают автообработку.
     */
    private fun startFolderObserver(uri: Uri) {
        observerJob?.cancel()
        observerJob = viewModelScope.launch {
            FolderObserver.observe(app, uri)
                .debounce(500) // Мультипоток уведомлений при копировании файла → один скан
                .collect {
                    try {
                        val result = withContext(Dispatchers.IO) { app.folderSync.sync(uri) }
                        val currentUris = result.files.map { it.uri }.toHashSet()
                        val newUris = currentUris - knownFileUris
                        knownFileUris = currentUris

                        if (newUris.isNotEmpty()) {
                            val settings = app.settings.get()
                            if (settings.autoTranscribe && app.downloader.allReady()) {
                                // Запускаем обработку только реально новых файлов
                                val newRecordings = allRecordings.filter { it.fileUri in newUris }
                                for (recording in newRecordings) {
                                    if (!app.processor.isRunning(recording.id)) {
                                        app.appScope.launch {
                                            runCatching {
                                                app.processor.process(recording.id, settings.autoSummary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        throw CancellationException()
                    } catch (failure: Exception) {
                        // Ошибка при фоновом скане не блокирует UI
                        android.util.Log.w("GigaStt", "Ошибка при наблюдении папки", failure)
                    }
                }
        }
    }

    fun continueFromFolder() {
        if (state.loading || state.folderUri == null || state.error != null) {
            state = state.copy(error = state.error ?: "Выберите доступную папку с аудиозаписями.")
            return
        }
        viewModelScope.launch {
            state = state.copy(modelsReady = app.downloader.speechReady(), llmReady = app.downloader.llmReady())
            if (state.modelsReady && state.llmReady) {
                state = state.copy(screen = Screen.Recordings, error = null)
                BackgroundScan.runNow(app)
            } else {
                state = state.copy(screen = Screen.Onboarding(Step.Models), error = null)
            }
        }
    }

    fun downloadModels() {
        if (state.downloading) return
        state = state.copy(downloading = true, downloadProgress = "Подготовка моделей…", error = null)
        var speech = ""
        var llm = ""
        viewModelScope.launch {
            try {
                app.downloader.downloadAll { s, l ->
                    if (s != null) speech = s
                    if (l != null) llm = l
                    val text = listOf(speech, llm).filter { it.isNotBlank() }.joinToString(" · ")
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        state = state.copy(downloadProgress = text)
                    }
                }
                state = state.copy(
                    screen = Screen.Recordings, modelsReady = true, llmReady = true,
                    downloading = false, downloadProgress = "Модели готовы"
                )
                BackgroundScan.runNow(app)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(downloading = false, error = failureMessage(failure))
            }
        }
    }

    fun openRecording(recording: Recording) {
        state = state.copy(screen = Screen.Detail(recording.id), error = null)
    }

    fun selectTab(tab: MainTab) {
        state = state.copy(
            screen = when (tab) {
                MainTab.Recordings -> Screen.Recordings
                MainTab.Favourites -> Screen.Favourites
                MainTab.Settings -> Screen.Settings
            },
            error = null
        )
    }

    fun back() {
        val destination = when (val screen = state.screen) {
            is Screen.Detail, Screen.Favourites, Screen.Settings -> Screen.Recordings
            is Screen.Onboarding -> when (screen.step) {
                Step.Consent -> Screen.Onboarding(Step.Welcome)
                Step.Folder -> Screen.Onboarding(Step.Consent)
                Step.Models -> if (state.downloading) return else Screen.Onboarding(Step.Folder)
                Step.Welcome -> return
            }
            Screen.Recordings -> return
        }
        if (state.screen is Screen.Onboarding) folderJob?.cancel()
        state = state.copy(screen = destination, loading = false, error = null)
    }

    fun toggleFavourite(recording: Recording) {
        viewModelScope.launch { app.recordings.setFavourite(recording.id, !recording.isFavourite) }
    }

    fun setAutoTranscribe(value: Boolean) {
        app.settings.setAutoTranscribe(value)
        state = state.copy(autoTranscribe = value)
        if (value) {
            // Снимок известных URI уже актуален: новыми считаются только файлы,
            // которые появятся ПОСЛЕ того, как галочка поставлена.
            BackgroundScan.runNow(app)
        }
    }

    fun setAutoSummary(value: Boolean) {
        app.settings.setAutoSummary(value)
        state = state.copy(autoSummary = value)
    }

    /** Удаляет запись из базы; [deleteAudioFile] — ещё и файл, если провайдер позволяет. */
    fun deleteRecording(recording: Recording, deleteAudioFile: Boolean) {
        app.processor.cancel(recording.id)
        viewModelScope.launch {
            runCatching { app.recordings.delete(recording.id) }
            if (deleteAudioFile) {
                runCatching { DocumentsContract.deleteDocument(app.contentResolver, Uri.parse(recording.fileUri)) }
            }
            if ((state.screen as? Screen.Detail)?.id == recording.id) state = state.copy(screen = Screen.Recordings)
        }
    }
}
