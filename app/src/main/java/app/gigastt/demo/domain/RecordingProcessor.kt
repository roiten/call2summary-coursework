package app.gigastt.demo.domain

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.service.Summarizer
import app.gigastt.demo.domain.service.SpeechRecognizer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/**
 * Обработка одной записи: расшифровка и резюме.
 *
 * Нужна, потому что обработку запускают сразу три места: экран записи, список
 * (новые файлы при открытом приложении) и фоновый воркер. Статус записи в БД —
 * единственное состояние: все три видят одно и то же.
 */
class RecordingProcessor(
    private val recordings: RecordingRepository,
    private val recognizer: SpeechRecognizer,
    private val summarizer: Summarizer
) {
    private val running = ConcurrentHashMap<Long, Job>()

    fun isRunning(id: Long): Boolean = running.containsKey(id)

    fun isIdle(): Boolean = running.isEmpty()

    /** Отменяет обработку записи, где бы она ни была запущена. */
    fun cancel(id: Long) {
        running[id]?.cancel()
    }

    /**
     * Расшифровывает запись и (если [withSummary]) строит резюме.
     * Ошибку расшифровки бросает, ошибку резюме возвращает: расшифровка к тому моменту уже сохранена.
     */
    suspend fun process(id: Long, withSummary: Boolean): Throwable? = tracked(id) {
        val recording = recordings.get(id) ?: return@tracked null
        recordings.setStatus(id, Recording.Status.PROCESSING)
        try {
            val segments = recognizer.transcribe(recording.fileUri)
            recordings.saveSegments(id, segments)
            val durationMs = segments.lastOrNull()?.endMs ?: 0
            if (recording.duration == 0L && durationMs > 0) {
                recordings.save(recording.copy(duration = durationMs))
            }
            if (!withSummary || segments.isEmpty()) {
                recordings.setStatus(id, Recording.Status.DONE)
                return@tracked null
            }
            try {
                recordings.saveSummary(id, summarizer.summarize(segments))
                null
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                failure
            } finally {
                withContext(NonCancellable) { recordings.setStatus(id, Recording.Status.DONE) }
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { restoreStatus(id, failed = true) }
            throw cancelled
        } catch (failure: Exception) {
            withContext(NonCancellable) { restoreStatus(id, failed = true) }
            throw failure
        }
    }

    /** Резюме по уже готовой расшифровке. */
    suspend fun summarize(
        id: Long,
        segments: List<app.gigastt.demo.domain.model.TranscriptSegment>,
        onToken: suspend (String) -> Unit = {}
    ) {
        tracked(id) {
            recordings.setStatus(id, Recording.Status.PROCESSING)
            try {
                recordings.saveSummary(id, summarizer.summarize(segments, onToken))
            } finally {
                withContext(NonCancellable) { recordings.setStatus(id, Recording.Status.DONE) }
            }
        }
    }

    /** Без расшифровки запись возвращается в NEW (после ошибки — в FAILED). */
    private suspend fun restoreStatus(id: Long, failed: Boolean = false) {
        val hasSegments = recordings.hasSegments(id)
        recordings.setStatus(
            id,
            when {
                hasSegments -> Recording.Status.DONE
                failed -> Recording.Status.FAILED
                else -> Recording.Status.NEW
            }
        )
    }

    private suspend fun <T> tracked(id: Long, block: suspend () -> T): T? {
        val child = Job(currentCoroutineContext().job)
        if (running.putIfAbsent(id, child) != null) {
            child.complete()
            return null
        }
        try {
            return withContext(child) { block() }
        } finally {
            running.remove(id, child)
            child.complete()
        }
    }
}



