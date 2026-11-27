package com.passion.knownow.data.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.passion.knownow.MainActivity
import com.passion.knownow.R

/**
 * One notification channel for long downloads. WorkManager promotes the worker to a
 * foreground service while a topic is downloading, which keeps a 2,000-page topic alive
 * past the ordinary worker execution window and gives the user a visible progress entry.
 */
object DownloadNotifications {
    const val CHANNEL_ID = "downloads"
    private const val CHANNEL_NAME = "Downloads"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Offline documentation downloads"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        taskId: Long,
        title: String,
        completed: Int,
        total: Int,
        skipped: Int,
    ): Notification {
        val openApp = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            total <= 0 -> "Preparing…"
            else -> buildString {
                append("$completed of $total pages")
                if (skipped > 0) append(" · $skipped unavailable")
            }
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(total.coerceAtLeast(0), completed, total <= 0)
            .build()
    }

    /**
     * One notification per task. The id must be unique across live tasks: the old modulo made
     * two tasks a thousand ids apart share a notification, so one replaced the other.
     */
    fun notificationId(taskId: Long): Int = (taskId and 0x7FFFFFFF).toInt()
}
