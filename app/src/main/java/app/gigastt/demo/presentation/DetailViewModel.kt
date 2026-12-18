package app.gigastt.demo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.gigastt.demo.App
import app.gigastt.demo.domain.model.Recording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Карточка записи: расшифровка, резюме и запуск обработки. */
class DetailViewModel(private val app: App, private val id: Long) : ViewModel() {

    private val error = MutableStateFlow<String?>(null)

    /**
     * Текст резюме, накапливаемый по токенам во время генерации.
     * Сбрасывается при каждом новом запуске summarize().
     * Используется экраном вместо summary.text пока busy = true,
     * чтобы пользователь видел результат по мере его появления,
     * а не только когда модель завершила генерацию.
     */
    val streamingSummary = MutableStateFlow("")

    val state: StateFlow<DetailUiState> = combine(
        app.recordings.observeOne(id),
        app.recordings.observeSegments(id),
        app.recordings.observeSummary(id),
        error
    ) { recording, segments, summary, error ->
        DetailUiState(
            recording = recording,
            segments = segments,
            summary = summary,
            busy = recording?.status == Recording.Status.PROCESSING,
            error = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    init {
        viewModelScope.launch {
            val recording = app.recordings.get(id) ?: return@launch
            val settings = app.settings.get()
            if (recording.status == Recording.Status.NEW && settings.autoTranscribe &&
                !app.recordings.hasSegments(id) && !app.processor.isRunning(id)
            ) {
                transcribe()
            }
        }
    }

    /** Обработка идёт в области приложения: выход с экрана её не прерывает. */
    fun transcribe() {
        error.value = null
        app.appScope.launch {
            try {
                app.processor.process(id, app.settings.get().autoSummary)?.let { error.value = failureMessage(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error.value = failureMessage(failure)
            }
        }
    }

    fun summarize() {
        val segments = state.value.segments
        if (segments.isEmpty() || state.value.busy) return
        error.value = null
        streamingSummary.value = ""
        app.appScope.launch {
            try {
                app.processor.summarize(id, segments, onToken = { piece ->
                    streamingSummary.value += piece
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error.value = failureMessage(failure)
            }
        }
    }

    fun cancel() {
        app.processor.cancel(id)
    }
}
