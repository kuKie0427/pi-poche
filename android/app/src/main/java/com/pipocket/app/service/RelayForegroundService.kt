package com.pipocket.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pipocket.app.MainActivity

/**
 * Keeps the E2EE Relay WebSocket alive in the background without relying on Google FCM,
 * and posts local notifications for task completion and Bash approval requests.
 */
class RelayForegroundService : Service() {
    companion object {
        const val CHANNEL_STATUS = "pi_pocket_status"
        const val CHANNEL_ALERTS = "pi_pocket_alerts"
        const val NOTIFICATION_ID_STATUS = 1001
        private const val NOTIFICATION_ID_ALERT_BASE = 2000

        fun updateStatus(context: Context, statusText: String) {
            runCatching {
                val mgr = context.getSystemService(NotificationManager::class.java)
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notif = NotificationCompat.Builder(context, CHANNEL_STATUS)
                    .setContentTitle("Pi Poche")
                    .setContentText(statusText)
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi)
                    .build()
                mgr.notify(NOTIFICATION_ID_STATUS, notif)
            }
        }

        fun notifyAlert(context: Context, title: String, message: String, idOffset: Int = 1) {
            runCatching {
                val mgr = context.getSystemService(NotificationManager::class.java)
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    idOffset,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build()
                mgr.notify(NOTIFICATION_ID_ALERT_BASE + idOffset, notif)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForeground(NOTIFICATION_ID_STATUS, buildStatusNotification("E2EE Relay 已连接"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannels() {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "连接状态", NotificationManager.IMPORTANCE_LOW),
        )
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "审批与任务提醒", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun buildStatusNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setContentTitle("Pi Poche")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
}
