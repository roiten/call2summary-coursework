package app.gigastt.demo.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import app.gigastt.demo.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Поднимает Foreground Service наблюдения за папкой после перезагрузки устройства. */
class FolderWatchBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? App ?: return@launch
                val settings = app.container.settings.current()
                val folderUri = settings.folderUri?.let(Uri::parse) ?: return@launch
                val hasAccess = appContext.contentResolver.persistedUriPermissions.any {
                    it.uri == folderUri && it.isReadPermission
                }
                if (hasAccess) {
                    FolderWatchService.start(appContext)
                }
            } catch (error: Throwable) {
                Log.w(TAG, "Не удалось запустить наблюдение за папкой после перезагрузки: ${error.message}", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "FolderWatchBoot"
    }
}
