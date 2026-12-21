package app.gigastt.demo.background

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import app.gigastt.demo.App
import app.gigastt.demo.data.scanner.FolderObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Постоянный Foreground Service наблюдения за выбранной SAF-папкой.
 * Держит ContentObserver (FolderObserver), при изменениях синхронизирует папку
 * и ставит новые файлы в очередь WorkManager.
 */
@OptIn(FlowPreview::class)
class FolderWatchService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateMutex = Mutex()
    private var observerJob: Job? = null
    private var initialSyncJob: Job? = null
    private var observingUri: Uri? = null

    override fun onCreate() {
        super.onCreate()
        ProgressNotifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopWatching()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val started = startForegroundSafely()
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        activeInstance = this

        serviceScope.launch {
            try {
                stateMutex.withLock { refreshWatchState() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Ошибка запуска наблюдения за папкой: ${error.message}", error)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startForegroundSafely(): Boolean = try {
        val notification = ProgressNotifications.watchNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ProgressNotifications.WATCH_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(ProgressNotifications.WATCH_NOTIFICATION_ID, notification)
        }
        true
    } catch (error: Throwable) {
        Log.w(TAG, "Не удалось запустить Foreground Service наблюдения: ${error.message}", error)
        false
    }

    private suspend fun refreshWatchState() {
        val app = application as? App
        if (app == null) {
            stopSelf()
            return
        }
        val currentSettings = runCatching { app.container.settings.current() }.getOrNull()
        if (currentSettings == null) {
            Log.w(TAG, "Не удалось прочитать настройки для наблюдения за папкой")
            stopSelf()
            return
        }
        val folderUri = currentSettings.folderUri?.let(Uri::parse)
        if (folderUri == null || !hasReadAccess(folderUri)) {
            stopWatching()
            stopForegroundCompat()
            stopSelf()
            return
        }
        if (observingUri == folderUri && observerJob?.isActive == true) {
            // Повторный запуск того же сервиса — просто обновляем foreground-уведомление.
            return
        }

        stopWatching()
        observingUri = folderUri

        observerJob = serviceScope.launch {
            try {
                FolderObserver.observe(app, folderUri)
                    .debounce(EVENT_DEBOUNCE_MS)
                    .collect {
                        if (observingUri == folderUri) {
                            syncFolder(folderUri)
                        }
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w(TAG, "Наблюдатель папки остановился с ошибкой: ${error.message}", error)
                if (observingUri == folderUri) {
                    stopWatching()
                    stopSelf()
                }
            }
        }

        // Первичная синхронизация после выбора папки / запуска приложения / перезагрузки.
        initialSyncJob = serviceScope.launch {
            syncFolder(folderUri)
        }
    }

    private suspend fun syncFolder(folderUri: Uri) {
        val app = application as? App ?: return
        try {
            app.container.folderSyncCoordinator.sync(folderUri)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w(TAG, "Синхронизация папки не удалась: ${error.message}", error)
            if (!hasReadAccess(folderUri)) {
                stopWatching()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun stopWatching() {
        observingUri = null
        observerJob?.cancel()
        initialSyncJob?.cancel()
        observerJob = null
        initialSyncJob = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        stopWatching()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun hasReadAccess(uri: Uri): Boolean = runCatching {
        contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
    }.getOrDefault(false)

    companion object {
        private const val TAG = "FolderWatchService"
        private const val ACTION_START = "app.gigastt.demo.action.START_FOLDER_WATCH"
        private const val ACTION_STOP = "app.gigastt.demo.action.STOP_FOLDER_WATCH"
        private const val EVENT_DEBOUNCE_MS = 900L

        @Volatile
        private var activeInstance: FolderWatchService? = null

        fun isRunning(): Boolean = activeInstance != null

        /**
         * Идемпотентный запуск. Повторный вызов для уже работающего сервиса
         * безопасен: onStartCommand проверит папку и не создаст второй наблюдатель.
         */
        fun start(context: Context): Boolean {
            val appContext = context.applicationContext
            val intent = Intent(appContext, FolderWatchService::class.java)
                .setAction(ACTION_START)
            return try {
                ContextCompat.startForegroundService(appContext, intent)
                true
            } catch (error: Throwable) {
                Log.w(TAG, "Не удалось запросить запуск Foreground Service: ${error.message}", error)
                false
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                appContext.startService(
                    Intent(appContext, FolderWatchService::class.java).setAction(ACTION_STOP)
                )
            }
            appContext.stopService(Intent(appContext, FolderWatchService::class.java))
        }
    }
}
