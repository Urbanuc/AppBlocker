package com.apexform.app.timer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.apexform.app.MainActivity
import com.apexform.app.R

object Notifications {
    private const val CH_TIMER = "timer"
    private const val CH_DONE = "timer_done"
    private const val CH_REMINDER = "reminder"

    private const val ID_TIMER = 1
    private const val ID_DONE = 2
    private const val ID_REMINDER = 3

    private const val ACCENT = 0xFF2E7BFF.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_TIMER, "Rest countdown", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Live countdown while resting between sets"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            // Silent channel: the app plays its own beep / vibration according to its settings.
            NotificationChannel(CH_DONE, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown when the rest timer ends while the app is in the background"
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDER, "Workout reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Daily reminder on training days"
            },
        )
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, TimerReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Ongoing notification whose chronometer counts down on its own, even with the app closed. */
    @Suppress("MissingPermission")
    fun showTimer(context: Context, st: TimerState) {
        if (!canPost(context)) return
        val title = when (st.kind) {
            TimerKind.REST -> "Rest"
            TimerKind.PREP -> "Get ready"
            TimerKind.HOLD -> "Hold"
        }
        val n = NotificationCompat.Builder(context, CH_TIMER)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(st.label)
            .setColor(ACCENT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(st.endAt)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))
            .addAction(0, "−15 s", action(context, TimerReceiver.ACTION_SUB, 11))
            .addAction(0, "+15 s", action(context, TimerReceiver.ACTION_ADD, 12))
            .addAction(0, "Skip", action(context, TimerReceiver.ACTION_SKIP, 13))
            .build()
        NotificationManagerCompat.from(context).apply {
            cancel(ID_DONE)
            notify(ID_TIMER, n)
        }
    }

    fun cancelTimer(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_TIMER)
    }

    @Suppress("MissingPermission")
    fun showRestOver(context: Context, st: TimerState) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Rest over")
            .setContentText(st.label.ifBlank { "Time for the next set" })
            .setColor(ACCENT)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(10 * 60_000L)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(ID_DONE, n)
    }

    fun cancelRestOver(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_DONE)
    }

    @Suppress("MissingPermission")
    fun showReminder(context: Context, dayName: String) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("$dayName day")
            .setContentText("Your workout is waiting. Tap to start.")
            .setColor(ACCENT)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(ID_REMINDER, n)
    }
}
