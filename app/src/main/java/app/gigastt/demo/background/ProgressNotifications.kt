package app.gigastt.demo.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import app.gigastt.demo.R

/** Уведомления о прогрессе загрузки моделей и фоновой обработки записей. */
object ProgressNotifications {

    const val CHANNEL = "call2summary_progress"
    const val WATCH_NOTIFICATION_ID = 1000
    private const val MODEL_NOTIFICATION_ID = 1001
    private const val PROCESSING_NOTIFICATION_ID = 1002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(
            CHANNEL,
            "Загрузка и обработка",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Прогресс загрузки моделей и расшифровки записей"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyModelProgress(context: Context, title: String, text: String, percent: Int?) {
        ensureChannel(context)
        val notification = build(context, title, text, percent)
        manager(context)?.notify(MODEL_NOTIFICATION_ID, notification)
    }

    fun cancelModel(context: Context) {
        manager(context)?.cancel(MODEL_NOTIFICATION_ID)
    }

    fun notifyProcessing(context: Context, title: String, text: String, percent: Int?) {
        ensureChannel(context)
        val notification = build(context, title, text, percent)
        manager(context)?.notify(PROCESSING_NOTIFICATION_ID, notification)
    }

    fun cancelProcessing(context: Context) {
        manager(context)?.cancel(PROCESSING_NOTIFICATION_ID)
    }

    fun processingNotification(
        context: Context,
        title: String,
        text: String,
        percent: Int? = null
    ): Notification {
        ensureChannel(context)
        return build(context, title, text, percent)
    }

    /** Обновляет карточку WorkManager-обработки с тем же notificationId. */
    fun updateProcessingProgress(
        context: Context,
        notificationId: Int,
        title: String,
        text: String,
        percent: Int?
    ) {
        ensureChannel(context)
        manager(context)?.notify(notificationId, build(context, title, text, percent))
    }

    /** Постоянное уведомление Foreground Service наблюдения за папкой. */
    fun watchNotification(context: Context): Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_graphic_eq)
            .setContentTitle("Call2Summary")
            .setContentText("Наблюдение за выбранной папкой")
            .setContentIntent(contentIntent(context))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun build(context: Context, title: String, text: String, percent: Int?): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_graphic_eq)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent(context))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (percent != null) {
            builder.setProgress(100, percent.coerceIn(0, 100), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun contentIntent(context: Context): PendingIntent {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setPackage(context.packageName)
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun manager(context: Context): NotificationManager? =
        context.getSystemService(NotificationManager::class.java)
}
