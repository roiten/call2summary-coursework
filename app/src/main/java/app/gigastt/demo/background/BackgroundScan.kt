package app.gigastt.demo.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Расписание фоновой проверки папки: раз в 15 минут и по требованию. */
object BackgroundScan {
    private const val PERIODIC = "folder-scan-periodic"
    private const val NOW = "folder-scan-now"

    private val constraints = Constraints.Builder().setRequiresBatteryNotLow(true).build()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<FolderScanWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Внеочередной проход: например, сразу после выбора папки или включения авторасшифровки. */
    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<FolderScanWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }
}
