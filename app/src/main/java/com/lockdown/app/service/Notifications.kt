package com.lockdown.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.lockdown.app.MainActivity
import com.lockdown.app.R

data class StatusInfo(val title: String, val text: String, val countdownTo: Long?)

object Notifications {
    const val CHANNEL_STATUS = "status"
    const val CHANNEL_ALERTS = "alerts"
    const val ID_STATUS = 1
    const val ID_ALERT = 2

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val status = NotificationChannel(CHANNEL_STATUS, "Timer status", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows the time left while Lockdown is running"
            setShowBadge(false)
        }
        // Lockdown plays its own sound and vibration, so the channel itself stays quiet.
        val alerts = NotificationChannel(CHANNEL_ALERTS, "Study & break alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Tells you when study or break time ends"
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(status)
        nm.createNotificationChannel(alerts)
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun status(context: Context, info: StatusInfo) =
        NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(info.title)
            .setContentText(info.text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
            .apply {
                if (info.countdownTo != null) {
                    setWhen(info.countdownTo)
                    setShowWhen(true)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                } else {
                    setShowWhen(false)
                }
            }
            .build()

    fun alert(context: Context, title: String, text: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notify(ID_ALERT, notification)
        }
    }
}
