package app.gigastt.demo.presentation

import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.App
import app.gigastt.demo.background.ProcessingMode
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import app.gigastt.demo.domain.usecase.RecordingProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetailViewModel(
    private val app: App,
    private val id: Long
) : ViewModel() {

    private val recordings: RecordingRepository = app.container.recordings
    private val settingsRepo: SettingsRepository = app.container.settings
    private val processor: RecordingProcessor = app.container.processor
    private val scheduler = app.container.processingScheduler

    private val errorFlow = MutableStateFlow<String?>(null)

    /** Стриминг резюме приходит из RecordingProcessor (общего для UI и WorkManager). */
    val streamingSummary: StateFlow<String> = processor.streamingSummaries
        .map { it[id].orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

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
        errorFlow
    ) { data, progressMap, error ->
        val entry = progressMap[id]
        val recording = data.recording
        DetailUiState(
            loading = false,
            recording = recording,
            segments = data.segments,
            summary = data.summary,
            busy = entry != null || recording?.status == RecordingStatus.PROCESSING,
            stage = entry?.stage,
            progress = entry?.percent,
            error = error ?: if (recording == null) "Запись не найдена или удалена." else null,
            speakerNames = data.speakerNames
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState()
    )

    /**
     * Ручной запуск расшифровки из открытой карточки: ставится в отдельную
     * независимую ветку WorkManager и выполняется вне общей очереди.
     */
    fun transcribe() {
        viewModelScope.launch {
            errorFlow.value = null
            try {
                scheduler.enqueueManual(id, ProcessingMode.TRANSCRIBE)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
        }
    }

    /**
     * Ручной запуск резюмирования из открытой карточки: также отдельная
     * независимая задача WorkManager вне общей очереди.
     */
    fun summarize() {
        val segments = state.value.segments
        if (segments.isEmpty()) {
            errorFlow.value = "Сначала выполните расшифровку записи."
            return
        }
        viewModelScope.launch {
            errorFlow.value = null
            try {
                scheduler.enqueueManual(id, ProcessingMode.SUMMARIZE)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
        }
    }

    fun retry() {
        if (state.value.hasTranscript) summarize() else transcribe()
    }

    fun cancel() {
        viewModelScope.launch {
            errorFlow.value = null
            try {
                processor.cancelAndWait(id)
                scheduler.cancelForRecording(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
        }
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

    /** Удаляет только обработку (расшифровку и резюме), запись и аудиофайл остаются. */
    fun deleteProcessing() {
        viewModelScope.launch {
            errorFlow.value = null
            try {
                scheduler.cancelForRecording(id)
                processor.cancelAndWait(id)
                recordings.clearResults(id)
                settingsRepo.clearSpeakerNames(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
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

    /** Удаляет запись вместе с обработкой; аудиофайл удаляется только по флагу. */
    fun delete(deleteAudio: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            val recording = state.value.recording ?: return@launch
            try {
                scheduler.cancelForRecording(id)
                processor.cancelAndWait(id)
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
                settingsRepo.clearSpeakerNames(id)
                onDone()
            } catch (_: CancellationException) {
                // Пользователь ушёл с экрана — запись уже удаляется в фоне.
            } catch (error: Throwable) {
                errorFlow.value = failureMessage(error)
            }
        }
    }
}
