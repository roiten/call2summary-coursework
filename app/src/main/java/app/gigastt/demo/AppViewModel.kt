package app.gigastt.demo

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.gigastt_uniffi.Engine

enum class AppScreen { Welcome, Consent, Folder, Models, Recordings, Detail }

data class AppUiState(
    val screen: AppScreen = AppScreen.Welcome,
    val consent: Boolean = false,
    val modelsReady: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: String = "",
    val error: String? = null,
    val folderUri: Uri? = null,
    val folderName: String = "",
    val loadingFiles: Boolean = false,
    val recordings: List<Recording> = emptyList(),
    val selectedRecording: Recording? = null,
    val transcriptions: Map<String, Transcription> = emptyMap()
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    var state by mutableStateOf(AppUiState())
        private set

    private val applicationContext = app.applicationContext
    private var folderJob: Job? = null
    private var continueJob: Job? = null
    private var folderLoaded = false

    init {
        viewModelScope.launch {
            try {
                val ready = withContext(Dispatchers.IO) { ModelStore.isReady(applicationContext) }
                state = state.copy(modelsReady = state.modelsReady || ready)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(error = failureMessage(failure))
            }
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
        state = if (state.consent) {
            state.copy(screen = AppScreen.Folder, error = null)
        } else {
            state.copy(error = "Подтвердите согласие, чтобы продолжить.")
        }
    }

    fun selectFolder(uri: Uri) {
        if (state.screen == AppScreen.Folder || state.screen == AppScreen.Recordings) loadFolder(uri)
    }

    fun continueFromFolder() {
        if (state.screen != AppScreen.Folder || state.loadingFiles || continueJob?.isActive == true) return
        if (!state.consent || !folderLoaded || state.folderUri == null) {
            state = state.copy(error = "Выберите доступную папку с аудиозаписями.")
            return
        }
        continueJob = viewModelScope.launch {
            try {
                val ready = withContext(Dispatchers.IO) { ModelStore.isReady(applicationContext) }
                state = state.copy(
                    modelsReady = ready,
                    screen = if (ready) AppScreen.Recordings else AppScreen.Models,
                    error = null
                )
                if (!ready) downloadModels()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(error = failureMessage(failure))
            }
        }
    }

    fun downloadModels() {
        if (state.screen != AppScreen.Models || state.downloading) return
        state = state.copy(downloading = true, downloadProgress = "Подготовка моделей…", error = null)
        viewModelScope.launch {
            try {
                withContext(NativeWorker.dispatcher) {
                    ensureActive()
                    if (!ModelStore.isReady(applicationContext)) {
                        val context = currentCoroutineContext()
                        ModelStore.download(applicationContext) { progress ->
                            context.ensureActive()
                            launch(Dispatchers.Main.immediate) {
                                state = state.copy(downloadProgress = progress)
                            }
                        }
                    }
                    ensureActive()
                    if (!ModelStore.isReady(applicationContext)) {
                        throw IOException("Не все модели загружены. Повторите загрузку.")
                    }
                }
                state = state.copy(
                    screen = AppScreen.Recordings,
                    modelsReady = true,
                    downloading = false,
                    downloadProgress = "Модели готовы",
                    error = null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(downloading = false, error = failureMessage(failure))
            }
        }
    }

    fun openRecording(recording: Recording) {
        if (state.screen != AppScreen.Recordings && state.screen != AppScreen.Detail) return
        state = state.copy(screen = AppScreen.Detail, selectedRecording = recording, error = null)
        if (recording.uri.toString() !in state.transcriptions) transcribe(recording)
    }

    fun retryTranscription() {
        if (state.screen != AppScreen.Detail) return
        val recording = state.selectedRecording ?: return
        if (state.transcriptions[recording.uri.toString()] is Transcription.Failed) {
            transcribe(recording)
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
        state = state.copy(
            screen = destination,
            selectedRecording = null,
            loadingFiles = false,
            error = null
        )
    }

    fun refreshRecordings() {
        if (state.screen != AppScreen.Folder && state.screen != AppScreen.Recordings) return
        state.folderUri?.let { loadFolder(it) }
    }

    private fun loadFolder(uri: Uri) {
        folderJob?.cancel()
        continueJob?.cancel()
        folderLoaded = false
        state = state.copy(
            folderUri = uri,
            folderName = "",
            loadingFiles = true,
            recordings = emptyList(),
            error = null
        )
        folderJob = viewModelScope.launch {
            try {
                val folder = withContext(Dispatchers.IO) { queryFolder(applicationContext, uri) }
                folderLoaded = true
                state = state.copy(
                    folderName = folder.name,
                    recordings = folder.recordings,
                    loadingFiles = false,
                    error = null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                state = state.copy(loadingFiles = false, error = failureMessage(failure))
            }
        }
    }

    private fun transcribe(recording: Recording) {
        val key = recording.uri.toString()
        state = state.copy(
            transcriptions = state.transcriptions + (key to Transcription.Processing),
            error = null
        )
        viewModelScope.launch {
            val result = try {
                NativeWorker.transcribe(applicationContext, recording)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                Transcription.Failed(failureMessage(failure))
            } catch (failure: LinkageError) {
                currentCoroutineContext().ensureActive()
                Transcription.Failed(failureMessage(failure))
            }
            currentCoroutineContext().ensureActive()
            state = state.copy(transcriptions = state.transcriptions + (key to result))
        }
    }
}

private data class RecordingFolder(val name: String, val recordings: List<Recording>)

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
    return RecordingFolder(name, sortedAudioDocuments(documents).map {
        Recording(
            DocumentsContract.buildDocumentUriUsingTree(treeUri, it.documentId),
            it.name, it.modifiedAt, it.sizeBytes
        )
    })
}

// A single process-lifetime queue also prevents concurrent model installs across ViewModels.
private object NativeWorker {
    val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "gigastt-worker")
    }.asCoroutineDispatcher()

    private var engine: Engine? = null

    suspend fun transcribe(context: Context, recording: Recording): Transcription.Ready =
        withContext(dispatcher) {
            ensureActive()
            val temporary = File.createTempFile("recording-", ".${extensionFor(context, recording)}", context.cacheDir)
            try {
                context.contentResolver.openInputStream(recording.uri)?.use { input ->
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
                Transcription.Ready(
                    groupTranscriptTurns(transcript.words.map {
                        TranscriptWord(it.text, it.startS, it.endS, it.speaker)
                    }),
                    transcript.durationS
                )
            } finally {
                temporary.delete()
            }
        }

    private fun extensionFor(context: Context, recording: Recording): String {
        val extension = recording.name.substringAfterLast('.', "")
        if (extension.length in 1..10 && extension.all { it.isLetterOrDigit() }) return extension
        val mime = context.contentResolver.getType(recording.uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    }
}

private fun failureMessage(failure: Throwable): String {
    val causes = generateSequence(failure) { it.cause }.take(10).toList()
    return when {
        causes.any { it is UnknownHostException } ->
            "Нет подключения к интернету. Он нужен только для первой загрузки моделей."
        causes.any { it is LinkageError || it.javaClass.name.startsWith("com.sun.jna") } ->
            "Не удалось загрузить нативную библиотеку gigastt/onnxruntime. Для распознавания нужно устройство arm64: ${failure.message.orEmpty()}"
        causes.any { it.javaClass.name.contains("InvalidAudio") } ->
            "Не удалось прочитать аудио: формат не поддерживается или файл повреждён."
        causes.any { it.javaClass.name.contains("ModelNotFound") } ->
            "Не удалось загрузить модель: ${failure.message.orEmpty()}"
        causes.any { it is SecurityException } ->
            "Нет доступа к папке или записи. Выберите папку заново."
        else -> failure.message ?: "Не удалось выполнить операцию. Повторите попытку."
    }
}
