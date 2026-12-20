package app.gigastt.demo.background

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.gigastt.demo.App
import app.gigastt.demo.ModelStore
import app.gigastt.demo.domain.model.Recording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Фоновая задача: сканирует выбранную SAF-папку, регистрирует новые файлы
 * и при включённой авторасшифровке обрабатывает появившиеся после её включения записи.
 */
class FolderScanWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        val settings = app.container.settings.current()
        val folderUri = settings.folderUri ?: return Result.success()
        val uri = Uri.parse(folderUri)
        val hasAccess = app.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        if (!hasAccess) return Result.success()

        try {
            setForeground(foregroundInfo())
        } catch (_: Throwable) {
            // На старых прошивках foreground может быть недоступен — продолжаем без него.
        }

        return try {
            val sync = app.container.folderSync.sync(uri)
            val speechReady = withContext(Dispatchers.IO) { ModelStore.isReady(app) }
            val auto = settings.consentAccepted &&
                settings.autoTranscribe &&
                settings.autoTranscribeEnabledAt > 0L &&
                speechReady
            if (auto) {
                val pending = sync.newRecordings.filter { it.date >= settings.autoTranscribeEnabledAt }
                if (pending.isNotEmpty()) {
                    pending.forEachIndexed { index, recording ->
                        ProgressNotifications.notifyProcessing(
                            app,
                            "Обработка записей",
                            "${recording.title} · ${index + 1} из ${pending.size}",
                            null
                        )
                        processRecording(app, recording, settings.autoSummary)
                    }
                }
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        } finally {
            ProgressNotifications.cancelProcessing(app)
        }
    }

    private suspend fun processRecording(app: App, recording: Recording, autoSummary: Boolean) {
        if (app.container.processor.isRunning(recording.id)) return
        app.container.processor.process(recording.id, autoSummary)
    }

    private fun foregroundInfo(): ForegroundInfo {
        val notification = ProgressNotifications.processingNotification(
            applicationContext,
            "Call2Summary",
            "Проверяем новые записи…"
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL = ProgressNotifications.CHANNEL
        const val NOTIFICATION_ID = 1003
    }
}
