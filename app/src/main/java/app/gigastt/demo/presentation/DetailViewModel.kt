package app.gigastt.demo.presentation

import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.App
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import app.gigastt.demo.domain.usecase.ProcessingStage
import app.gigastt.demo.domain.usecase.RecordingProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DetailViewModel(
    private val app: App,
    private val id: Long
) : ViewModel() {

    private val recordings: RecordingRepository = app.container.recordings
    private val settingsRepo: SettingsRepository = app.container.settings
    private val processor: RecordingProcessor = app.container.processor

    private val errorFlow = MutableStateFlow<String?>(null)
    private val busyFlow = MutableStateFlow(false)
    private val stageFlow = MutableStateFlow<ProcessingStage?>(null)

    val streamingSummary: MutableStateFlow<String> = MutableStateFlow("")

    private data class DetailData(
        val recording: Recording?,
        val segments: List<TranscriptSegment>,
        val summary: Summary,
        val speakerNames: Map<Int, String>
    )

    private val dataFlow = combine(
        recordings.observeOne(id),
        recordings.observeSegments(id),
        recordings.observeSummary(id),
        settingsRepo.observeSpeakerNames(id)
    ) { recording, segments, summary, names ->
        DetailData(recording, segments, summary, names)
    }

    val state: StateFlow<DetailUiState> = combine(
        dataFlow,
        processor.progress,
        busyFlow,
        stageFlow,
        errorFlow
    ) { data, progressMap, busy, stageOverride, error ->
        val entry = progressMap[id]
        val stage = entry?.stage ?: stageOverride
        val recording = data.recording
        DetailUiState(
            loading = false,
            recording = recording,
            segments = data.segments,
            summary = data.summary,
            busy = busy || entry != null || recording?.status == Recording.Status.PROCESSING,
            stage = stage,
            progress = entry?.percent,
            error = error ?: if (recording == null) "Запись не найдена или удалена." else null,
            speakerNames = data.speakerNames
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState()
    )

    init {
        viewModelScope.launch {
            val recording = recordings.get(id) ?: return@launch
            val settings = settingsRepo.current()
            if (recording.status == Recording.Status.NEW &&
                settings.autoTranscribe &&
                settings.consentAccepted
            ) {
                val speechReady = app.container.downloader.speechReady()
                if (speechReady && !processor.isRunning(id)) {
                    transcribe()
                }
            }
        }
    }

    fun transcribe() {
        if (busyFlow.value) return
        viewModelScope.launch {
            errorFlow.value = null
            busyFlow.value = true
            stageFlow.value = ProcessingStage.Transcribing
            try {
                val error = processor.process(id, autoSummarize = false)
                if (error != null) errorFlow.value = failureMessage(error)
            } catch (_: CancellationException) {
                errorFlow.value = null
            } finally {
                busyFlow.value = false
                stageFlow.value = null
            }
        }
    }

    fun summarize() {
        if (busyFlow.value) return
        val segments = state.value.segments
        if (segments.isEmpty()) {
            errorFlow.value = "Сначала выполните расшифровку записи."
            return
        }
        viewModelScope.launch {
            errorFlow.value = null
            busyFlow.value = true
            stageFlow.value = ProcessingStage.Summarizing
            streamingSummary.value = ""
            try {
                processor.summarize(id, segments) { piece ->
                    streamingSummary.update { it + piece }
                }
            } catch (_: CancellationException) {
                errorFlow.value = null
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            } finally {
                busyFlow.value = false
                stageFlow.value = null
                streamingSummary.value = ""
            }
        }
    }

    fun retry() {
        if (state.value.hasTranscript) summarize() else transcribe()
    }

    fun cancel() {
        processor.cancel(id)
        errorFlow.value = null
    }

    fun clearError() {
        errorFlow.value = null
    }

    fun toggleFavourite() {
        val recording = state.value.recording ?: return
        viewModelScope.launch {
            runCatching { recordings.setFavourite(id, !recording.isFavourite) }
                .onFailure { errorFlow.value = failureMessage(it) }
        }
    }

    fun deleteSummary() {
        viewModelScope.launch {
            runCatching { recordings.deleteSummary(id) }
                .onFailure { errorFlow.value = failureMessage(it) }
        }
    }

    fun saveSpeakerNames(names: Map<Int, String>) {
        viewModelScope.launch {
            runCatching {
                names.forEach { (speaker, name) ->
                    settingsRepo.setSpeakerName(id, speaker, name)
                }
            }.onFailure { errorFlow.value = failureMessage(it) }
        }
    }

    fun delete(deleteAudio: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            val recording = state.value.recording ?: return@launch
            try {
                processor.cancel(id)
                if (deleteAudio) {
                    try {
                        DocumentsContract.deleteDocument(
                            app.contentResolver,
                            Uri.parse(recording.fileUri)
                        )
                    } catch (_: Throwable) {
                        errorFlow.value = "Не удалось удалить аудиофайл из папки записей."
                        return@launch
                    }
                }
                recordings.delete(id)
                onDone()
            } catch (_: CancellationException) {
                // Пользователь ушёл с экрана — запись уже удаляется в фоне.
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
        }
    }
}
