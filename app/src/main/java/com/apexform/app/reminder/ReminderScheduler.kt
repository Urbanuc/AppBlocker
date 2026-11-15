package com.apexform.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.apexform.app.ApexFormApp
import com.apexform.app.data.weekdayList
import com.apexform.app.domain.Stats
import com.apexform.app.timer.Notifications
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Schedules one alarm for the next reminder time; the receiver re-arms it every day. */
object ReminderScheduler {

    private fun intent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        100,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val app = context.applicationContext as ApexFormApp
        val settings = app.container.settings.state.value
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = intent(context)
        am.cancel(pi)
        if (!settings.reminderEnabled) return

        val time = LocalTime.of(settings.reminderMinutes / 60, settings.reminderMinutes % 60)
        var next = LocalDateTime.of(LocalDate.now(), time)
        if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // A reminder may be a few minutes late in Doze; that is fine and needs no exact alarm.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

/** Posts the reminder, but only on a training day that has not been done yet. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ApexFormApp
        val pending = goAsync()
        app.container.appScope.launch {
            try {
                val repo = app.container.repo
                val today = LocalDate.now()
                val day = repo.getActiveDays().firstOrNull { today.dayOfWeek.value in it.weekdayList() }
                val doneToday = repo.getFinishedSessions().any { Stats.dateOf(it.startedAt) == today }
                if (day != null && !doneToday) Notifications.showReminder(context, day.name)
            } finally {
                ReminderScheduler.schedule(context)
                pending.finish()
            }
        }
    }
}

/** Alarms are lost on reboot: arm the reminder again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.schedule(context)
    }
}
