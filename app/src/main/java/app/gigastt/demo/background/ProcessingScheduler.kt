package app.gigastt.demo.background

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.gigastt.demo.data.download.ModelDownloader
import app.gigastt.demo.data.processing.ProcessingStateStore
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.SettingsRepository

enum class ProcessingMode {
    /** Полная обработка: расшифровка и, если включено, резюме. */
    PROCESS,
    /** Только расшифровка (ручной запуск из карточки). */
    TRANSCRIBE,
    /** Только резюме по уже готовой расшифровке (ручной запуск из карточки). */
    SUMMARIZE
}

/**
 * Единая точка постановки задач обработки в WorkManager.
 *
 * Автоматические задачи образуют одну уникальную последовательную цепочку
 * [QUEUE_NAME] (APPEND_OR_REPLACE), поэтому выполняются строго по одной в
 * порядке поступления. Ручные задачи из открытой карточки записи ставятся в
 * отдельную независимую ветку WorkManager и выполняются вне общей очереди.
 */
class ProcessingScheduler(
    context: Context,
    private val settings: SettingsRepository,
    private val downloader: ModelDownloader,
    private val stateStore: ProcessingStateStore
) {

    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext)

    /**
     * Регистрирует новые файлы в очереди автообработки. Повторные вызовы
     * безопасны: WorkManager-задачи создаются только для реально новых записей,
     * прошедших проверку согласия, настроек, готовности ASR и времени включения.
     */
    suspend fun enqueueNewRecordings(newRecordings: List<Recording>) {
        if (newRecordings.isEmpty()) return
        val current = settings.current()
        val autoEnabled = current.consentAccepted &&
            current.autoTranscribe &&
            current.autoTranscribeEnabledAt > 0L
        if (!autoEnabled) return
        if (!downloader.speechReady()) return

        val pending = newRecordings.filter { it.date >= current.autoTranscribeEnabledAt }
        for (recording in pending) {
            val requestedAt = stateStore.nextRequestTimestamp()
            val data = workerData(
                recordingId = recording.id,
                mode = ProcessingMode.PROCESS,
                requestedAt = requestedAt
            )
            val request = baseRequest(data)
                .addTag(TAG_AUTO_QUEUE)
                .addTag(recordingTag(recording.id))
                .build()
            workManager.enqueueUniqueWork(
                QUEUE_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }

    /**
     * Ручная обработка записи через WorkManager.
     * При [outsideQueue] = true (карточка открыта в Activity) задача идёт
     * отдельной независимой веткой вне общей очереди; иначе добавляется в
     * конец общей последовательной очереди.
     */
    suspend fun enqueueManual(
        recordingId: Long,
        mode: ProcessingMode,
        outsideQueue: Boolean = true
    ) {
        require(mode != ProcessingMode.PROCESS) { "Для ручного запуска используйте TRANSCRIBE или SUMMARIZE" }
        val requestedAt = stateStore.nextRequestTimestamp()
        val data = workerData(recordingId, mode, requestedAt)
        if (outsideQueue) {
            val request = baseRequest(data)
                .addTag(TAG_MANUAL)
                .addTag(manualTag(recordingId))
                .addTag(recordingTag(recordingId))
                .build()
            workManager.enqueueUniqueWork(
                manualWorkName(recordingId, mode),
                ExistingWorkPolicy.KEEP,
                request
            )
        } else {
            val request = baseRequest(data)
                .addTag(recordingTag(recordingId))
                .build()
            workManager.enqueueUniqueWork(
                QUEUE_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }

    /**
     * Отменяет ранее поставленные задачи записи. Уникальную цепочку WorkManager
     * не трогаем (её отмена затронула бы соседние задачи), вместо этого ставим
     * метку отмены в DataStore и отменяем независимые ручные задачи записи.
     */
    suspend fun cancelForRecording(recordingId: Long) {
        stateStore.markCancelled(recordingId)
        workManager.cancelAllWorkByTag(manualTag(recordingId))
    }

    /** Отменяет все ранее поставленные задачи (например, при очистке результатов). */
    suspend fun cancelAll() {
        stateStore.markAllCancelled()
        workManager.cancelAllWorkByTag(TAG_MANUAL)
    }

    private fun workerData(recordingId: Long, mode: ProcessingMode, requestedAt: Long): Data =
        Data.Builder()
            .putLong(ProcessingWorker.KEY_RECORDING_ID, recordingId)
            .putString(ProcessingWorker.KEY_MODE, mode.name)
            .putLong(ProcessingWorker.KEY_REQUESTED_AT, requestedAt)
            .build()

    private fun baseRequest(data: Data): OneTimeWorkRequest.Builder =
        OneTimeWorkRequestBuilder<ProcessingWorker>()
            .setInputData(data)

    private fun recordingTag(recordingId: Long) = "recording_$recordingId"
    private fun manualTag(recordingId: Long) = "manual_recording_$recordingId"
    private fun manualWorkName(recordingId: Long, mode: ProcessingMode) =
        "manual_${recordingId}_${mode.name}"

    companion object {
        const val QUEUE_NAME = "recording_processing_queue"
        const val TAG_AUTO_QUEUE = "processing_auto_queue"
        const val TAG_MANUAL = "processing_manual"
    }
}
