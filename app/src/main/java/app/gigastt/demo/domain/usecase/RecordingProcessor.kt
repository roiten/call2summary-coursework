package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.service.SpeechRecognizer
import app.gigastt.demo.domain.service.Summarizer
import app.gigastt.demo.domain.summarizer.LlmBudget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class ProcessingStage {
    Transcribing,
    Summarizing
}

data class ProcessingProgress(
    val stage: ProcessingStage,
    /** 0..100 либо null, если точный процент неизвестен. */
    val percent: Int? = null
)

/**
 * Сценарий «расшифровать и (опционально) составить резюме».
 * Ведёт статусы записи, хранит прогресс для UI и поддерживает отмену.
 */
class RecordingProcessor(
    private val recordings: RecordingRepository,
    private val recognizer: SpeechRecognizer,
    private val summarizer: Summarizer
) {
    private val running = ConcurrentHashMap<Long, CompletableJob>()

    private val _progress = MutableStateFlow<Map<Long, ProcessingProgress>>(emptyMap())
    val progress: StateFlow<Map<Long, ProcessingProgress>> = _progress.asStateFlow()

    private val _streamingSummaries = MutableStateFlow<Map<Long, String>>(emptyMap())
    val streamingSummaries: StateFlow<Map<Long, String>> = _streamingSummaries.asStateFlow()

    fun isRunning(id: Long): Boolean = running.containsKey(id)

    fun isIdle(): Boolean = running.isEmpty()

    fun cancel(id: Long) {
        running[id]?.cancel()
    }

    fun cancelAll() {
        running.values.forEach { it.cancel() }
    }

    /** Отменяет обработку и дожидается восстановления статуса записи. */
    suspend fun cancelAndWait(id: Long) {
        val job = running[id] ?: return
        job.cancel()
        job.join()
    }

    /** Отменяет все активные обработки и дожидается их завершения. */
    suspend fun cancelAllAndWait() {
        val jobs = running.values.toList()
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
    }

    /**
     * Полная обработка записи. Возвращает ошибку либо null при успехе/дубликате.
     * Отмена корутины пробрасывается (CancellationException).
     */
    suspend fun process(id: Long, autoSummarize: Boolean): Throwable? = tracked(id) {
        recordings.setStatus(id, RecordingStatus.PROCESSING)
        setProgress(id, ProcessingProgress(ProcessingStage.Transcribing, null))
        try {
            val recording = recordings.get(id)
                ?: throw IllegalStateException("Запись не найдена")
            val segments = recognizer.transcribe(recording.fileUri) { transcriptionProgress ->
                if (transcriptionProgress < 0f) {
                    setProgress(id, ProcessingProgress(ProcessingStage.Transcribing, null))
                } else {
                    setProgress(
                        id,
                        ProcessingProgress(
                            ProcessingStage.Transcribing,
                            (transcriptionProgress * 100f).toInt().coerceIn(0, 100)
                        )
                    )
                }
            }
            if (segments.isEmpty()) {
                throw IllegalStateException("В записи не удалось распознать речь.")
            }
            recordings.saveSegments(id, segments)
            val duration = maxOf(recording.duration, segments.lastOrNull()?.endMs ?: 0L)
            if (duration > 0) recordings.updateDuration(id, duration)
            if (autoSummarize) {
                summarizeInternal(id, segments) {}
            }
            recordings.setStatus(id, RecordingStatus.DONE)
            null
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { restoreStatus(id, failed = false) }
            throw cancelled
        } catch (error: Throwable) {
            withContext(NonCancellable) { restoreStatus(id, failed = true) }
            error
        }
    }

    /**
     * Строит резюме для уже расшифрованной записи. Ошибки пробрасываются вызывающему.
     */
    suspend fun summarize(
        id: Long,
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit = {}
    ) {
        tracked(id) {
            recordings.setStatus(id, RecordingStatus.PROCESSING)
            setProgress(id, ProcessingProgress(ProcessingStage.Summarizing, null))
            try {
                summarizeInternal(id, segments, onToken)
                withContext(NonCancellable) { restoreStatus(id, failed = false) }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { restoreStatus(id, failed = false) }
                throw cancelled
            } catch (error: Throwable) {
                withContext(NonCancellable) { restoreStatus(id, failed = true) }
                throw error
            }
        }
    }

    private suspend fun summarizeInternal(
        id: Long,
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit
    ) {
        setProgress(id, ProcessingProgress(ProcessingStage.Summarizing, 0))
        var tokens = 0
        val answerTokens = LlmBudget.ANSWER_TOKENS
        try {
            val summary = summarizer.summarize(segments) { piece ->
                tokens++
                val percent = (tokens * 100 / answerTokens).coerceIn(0, 95)
                setProgress(id, ProcessingProgress(ProcessingStage.Summarizing, percent))
                _streamingSummaries.update { map ->
                    map + (id to ((map[id] ?: "") + piece))
                }
                onToken(piece)
            }
            recordings.saveSummary(id, summary)
            setProgress(id, ProcessingProgress(ProcessingStage.Summarizing, 100))
        } finally {
            // Если резюме строилось внутри process(), прогресс сбрасывается в конце process().
        }
    }

    private suspend fun restoreStatus(id: Long, failed: Boolean) {
        val hasTranscript = recordings.hasSegments(id)
        val status = when {
            hasTranscript -> RecordingStatus.DONE
            failed -> RecordingStatus.FAILED
            else -> RecordingStatus.NEW
        }
        recordings.setStatus(id, status)
    }

    private suspend fun <T> tracked(id: Long, block: suspend () -> T): T? {
        val job = Job(currentCoroutineContext().job)
        if (running.putIfAbsent(id, job) != null) {
            job.complete()
            return null
        }
        try {
            return withContext(job) { block() }
        } finally {
            running.remove(id, job)
            job.complete()
            clearProgress(id)
            _streamingSummaries.update { it - id }
        }
    }

    private fun setProgress(id: Long, progress: ProcessingProgress) {
        _progress.update { map -> map + (id to progress) }
    }

    private fun clearProgress(id: Long) {
        _progress.update { map -> map - id }
    }
}
