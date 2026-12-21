package app.gigastt.demo.background

import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.gigastt.demo.App
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.usecase.ProcessingProgress
import app.gigastt.demo.domain.usecase.ProcessingStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Фоновая задача обработки одной записи в WorkManager.
 * Автоматические задачи приходят из уникальной последовательной очереди,
 * ручные (из открытой карточки) — из независимой ветки WorkManager.
 */
class ProcessingWorker(
    appContext: android.content.Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        val recordingId = inputData.getLong(KEY_RECORDING_ID, -1L)
        if (recordingId <= 0L) return Result.success()
        val mode = runCatching {
            ProcessingMode.valueOf(inputData.getString(KEY_MODE) ?: ProcessingMode.PROCESS.name)
        }.getOrDefault(ProcessingMode.PROCESS)
        val requestedAt = inputData.getLong(KEY_REQUESTED_AT, 0L)
        val fromAutoQueue = tags.contains(ProcessingScheduler.TAG_AUTO_QUEUE)

        if (app.container.processingState.isCancelled(recordingId, requestedAt)) {
            return Result.success()
        }
        val recording = app.container.recordings.get(recordingId) ?: return Result.success()
        val notificationId = notificationIdFor(recordingId)
        val displayTitle = "«${recording.title.take(48)}»"

        try {
            setForeground(
                foregroundInfo(
                    app = app,
                    notificationId = notificationId,
                    text = "Подготовка $displayTitle…",
                    percent = null
                )
            )
        } catch (error: Throwable) {
            Log.w(TAG, "Не удалось перевести обработку в foreground: ${error.message}")
        }

        return coroutineScope {
            val progressJob = launch {
                var lastStage: ProcessingStage? = null
                var lastPercent: Int? = Int.MIN_VALUE
                app.container.processor.progress.collect { progressMap ->
                    val progress = progressMap[recordingId] ?: return@collect
                    if (progress.stage == lastStage && progress.percent == lastPercent) return@collect
                    lastStage = progress.stage
                    lastPercent = progress.percent
                    ProgressNotifications.updateProcessingProgress(
                        context = app,
                        notificationId = notificationId,
                        title = "Обработка записей",
                        text = progressText(displayTitle, progress),
                        percent = progress.percent
                    )
                }
            }
            try {
                runProcessing(app, recording, mode, fromAutoQueue)
            } catch (cancelled: CancellationException) {
                // Если остановлена сама WorkManager-задача — пробрасываем отмену.
                if (isStopped) throw cancelled
                // Отмена RecordingProcessor — штатный сценарий (кнопка «Отмена» или удаление).
                // Возвращаем success, чтобы не ломать последовательную цепочку очереди.
                Result.success()
            } catch (error: Throwable) {
                Log.w(TAG, "Задача обработки записи ${recording.id} не выполнена: ${error.message}", error)
                // Ошибку обработки фиксирует RecordingProcessor в статусе записи;
                // цепочка очереди должна продолжить обрабатывать следующие файлы.
                Result.success()
            } finally {
                progressJob.cancel()
            }
        }
    }

    private suspend fun runProcessing(
        app: App,
        recording: Recording,
        mode: ProcessingMode,
        fromAutoQueue: Boolean
    ): Result {
        val recordingId = recording.id
        val recordings = app.container.recordings
        val settings = app.container.settings.current()

        if (fromAutoQueue) {
            val stillAuto = mode == ProcessingMode.PROCESS &&
                recording.status == RecordingStatus.NEW &&
                settings.consentAccepted &&
                settings.autoTranscribe &&
                settings.autoTranscribeEnabledAt > 0L &&
                recording.date >= settings.autoTranscribeEnabledAt
            if (!stillAuto) return Result.success()
            if (!app.container.downloader.speechReady()) return Result.success()
            val error = app.container.processor.process(recordingId, settings.autoSummary)
            if (error != null) {
                Log.w(TAG, "Автообработка записи $recordingId завершилась ошибкой: ${error.message}")
            }
        } else {
            when (mode) {
                ProcessingMode.PROCESS -> {
                    val error = app.container.processor.process(recordingId, settings.autoSummary)
                    if (error != null) {
                        Log.w(TAG, "Обработка записи $recordingId завершилась ошибкой: ${error.message}")
                    }
                }
                ProcessingMode.TRANSCRIBE -> {
                    val error = app.container.processor.process(recordingId, autoSummarize = false)
                    if (error != null) {
                        Log.w(TAG, "Расшифровка записи $recordingId завершилась ошибкой: ${error.message}")
                    }
                }
                ProcessingMode.SUMMARIZE -> {
                    val segments = recordings.getSegments(recordingId)
                    if (segments.isEmpty()) return Result.success()
                    app.container.processor.summarize(recordingId, segments)
                }
            }
        }
        return Result.success()
    }

    private fun progressText(displayTitle: String, progress: ProcessingProgress): String {
        val suffix = progress.percent?.let { " — $it%" } ?: "…"
        return when (progress.stage) {
            ProcessingStage.Transcribing -> "Расшифровка $displayTitle$suffix"
            ProcessingStage.Summarizing -> "Резюмирование $displayTitle$suffix"
        }
    }

    private fun foregroundInfo(
        app: App,
        notificationId: Int,
        text: String,
        percent: Int?
    ): ForegroundInfo {
        val notification = ProgressNotifications.processingNotification(
            app,
            "Обработка записей",
            text,
            percent
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun notificationIdFor(recordingId: Long): Int =
        PROCESSING_NOTIFICATION_BASE + (recordingId % 1000L).toInt()

    companion object {
        private const val TAG = "ProcessingWorker"
        private const val PROCESSING_NOTIFICATION_BASE = 2000

        const val KEY_RECORDING_ID = "recording_id"
        const val KEY_MODE = "mode"
        const val KEY_REQUESTED_AT = "requested_at"
    }
}
