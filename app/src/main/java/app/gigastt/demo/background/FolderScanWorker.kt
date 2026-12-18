package app.gigastt.demo.background

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.gigastt.demo.App
import app.gigastt.demo.LlmEngine
import app.gigastt.demo.data.FolderSync
import app.gigastt.demo.domain.model.Recording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Фоновая проверка выбранной папки: находит новые файлы и, если включена
 * авторасшифровка, обрабатывает их, не дожидаясь открытия приложения.
 */
class FolderScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as App
        val settings = app.settings.get()
        val folder = settings.folderUri?.let(Uri::parse)
        if (!settings.consentAccepted || folder == null) return Result.success()

        try {
            app.folderSync.sync(folder)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            return Result.success()
        }
        if (!settings.autoTranscribe || !app.downloader.allReady()) return Result.success()

        val pending = app.recordings.observeAll().first().filter {
            it.status == Recording.Status.NEW && FolderSync.belongs(it.fileUri, folder) &&
                !app.recordings.hasSegments(it.id) &&
                // Только файлы, появившиеся ПОСЛЕ последнего включения авторасшифровки.
                // Это гарантирует, что записи, которые уже лежали в папке до включения
                // галочки, не будут автоматически поставлены в очередь.
                it.date >= app.settings.autoTranscribeEnabledAt()
        }
        if (pending.isEmpty()) return Result.success()

        runCatching { setForeground(foregroundInfo()) }
        try {
            for (recording in pending) {
                val current = app.settings.get()
                if (!current.autoTranscribe) break
                try {
                    app.processor.process(recording.id, current.autoSummary)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    android.util.Log.e("GigaStt", "Фоновая обработка: ${recording.title}", failure)
                }
            }
        } finally {
            if (app.processor.isIdle()) LlmEngine.release()
        }
        return Result.success()
    }

    private fun foregroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Расшифровка записей", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Расшифровываем новые записи")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private companion object {
        const val CHANNEL = "transcription"
        const val NOTIFICATION_ID = 1
    }
}
