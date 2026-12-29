package com.example.workers

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.example.R

object NotificationHelper {
    const val CHANNEL_ID = "apk_studio_transfers"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_transfers_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_transfers_desc)
                }
                mgr.createNotificationChannel(ch)
            }
        }
    }

    fun buildTransferForegroundInfo(
        context: Context,
        notificationId: Int,
        title: String,
        subtitle: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean = false
    ): ForegroundInfo {
        ensureChannel(context)
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress.coerceIn(0, max.coerceAtLeast(1)), indeterminate)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    fun showCompletedNotification(context: Context, notificationId: Int, title: String, message: String, isError: Boolean = false) {
        ensureChannel(context)
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val icon = if (isError) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_download_done
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        try {
            mgr.notify(notificationId, notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }
}
