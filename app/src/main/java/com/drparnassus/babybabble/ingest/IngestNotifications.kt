package com.drparnassus.babybabble.ingest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import com.drparnassus.babybabble.R

object IngestNotifications {
    const val CHANNEL_WORKING = "working"
    const val CHANNEL_ALERTS = "alerts"
    const val WORKING_NOTIFICATION_ID = 1001
    private const val ALERT_NOTIFICATION_ID = 1002

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_WORKING,
                context.getString(R.string.notification_channel_working),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.notification_channel_alerts),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    fun workingForegroundInfo(context: Context): ForegroundInfo {
        val notification = workingNotification(context)
        return ForegroundInfo(
            WORKING_NOTIFICATION_ID,
            notification,
            ingestForegroundType(),
        )
    }

    fun workingNotification(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_WORKING)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(context.getString(R.string.notification_working_title))
            .setContentText(context.getString(R.string.notification_working_body))
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    fun recordingNotification(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_WORKING)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(context.getString(R.string.notification_recording_title))
            .setContentText(context.getString(R.string.notification_recording_body))
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    fun notifyDone(context: Context, enabled: Boolean) {
        if (!enabled) return
        notifyAlert(
            context,
            context.getString(R.string.notification_done_title),
            context.getString(R.string.notification_done_body),
        )
    }

    fun notifyFailed(context: Context, enabled: Boolean, errorMessage: String?) {
        if (!enabled) return
        notifyAlert(
            context,
            context.getString(R.string.notification_failed_title),
            errorMessage?.ifBlank { null } ?: context.getString(R.string.notification_failed_body),
        )
    }

    private fun notifyAlert(context: Context, title: String, body: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ALERT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied: the session row still records the outcome.
        }
    }

    fun ingestForegroundType(): Int =
        if (Build.VERSION.SDK_INT >= 35) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
}
