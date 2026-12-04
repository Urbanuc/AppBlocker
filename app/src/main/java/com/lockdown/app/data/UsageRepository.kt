package com.lockdown.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.lockdown.app.engine.Day
import java.time.LocalDate

data class ScreenTime(
    val todayTotal: Long,
    /** Apps used today, most used first. */
    val todayApps: List<Pair<String, Long>>,
    /** Yesterday's screen time up to the same time of day as now. */
    val yesterdaySoFar: Long,
    val yesterdayTotal: Long,
    /** Oldest first; the last entry is today. */
    val week: List<Pair<LocalDate, Long>>,
)

/** Screen time per app, rebuilt from the system's raw usage events (the same source Digital Wellbeing uses). */
object UsageRepository {

    /** Packages that are not "apps you use": the home screen, system UI and Lockdown itself. */
    fun ignoredForStats(context: Context): Set<String> {
        val pm = context.packageManager
        val homes = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        return homes.toSet() + setOf(context.packageName, "com.android.systemui", "android")
    }

    /** Milliseconds each package spent in the foreground between [start] and [end]. */
    fun foregroundTimes(context: Context, start: Long, end: Long): Map<String, Long> {
        if (end <= start) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return emptyMap()

        val result = HashMap<String, Long>()
        val resumed = HashMap<String, MutableSet<String>>()
        val seen = HashSet<String>()
        var currentPkg: String? = null
        var currentStart = 0L

        fun add(pkg: String, millis: Long) {
            if (millis > 0) result[pkg] = (result[pkg] ?: 0L) + millis
        }

        fun close(at: Long) {
            val pkg = currentPkg ?: return
            add(pkg, at - currentStart)
            currentPkg = null
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val cls = event.className ?: ""
            val t = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (currentPkg != pkg) {
                        close(t)
                        currentPkg = pkg
                        currentStart = t
                    }
                    resumed.getOrPut(pkg) { HashSet() }.add(cls)
                    seen += pkg
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val open = resumed[pkg]
                    open?.remove(cls)
                    if (pkg == currentPkg) {
                        if (open.isNullOrEmpty()) close(t)
                    } else if (pkg !in seen && currentPkg == null) {
                        // The app was already open when the time window started.
                        add(pkg, t - start)
                    }
                    seen += pkg
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN,
                -> {
                    close(t)
                    resumed.clear()
                }
            }
        }
        close(end)
        return result
    }

    fun screenTime(context: Context, now: Long = System.currentTimeMillis()): ScreenTime {
        val ignored = ignoredForStats(context)
        fun relevant(times: Map<String, Long>) = times.filterKeys { it !in ignored }

        val today = LocalDate.now()
        val todayStart = Day.startOf(today)
        val todayApps = relevant(foregroundTimes(context, todayStart, now))
            .filterValues { it >= 30_000L }
            .toList()
            .sortedByDescending { it.second }
        val todayTotal = todayApps.sumOf { it.second }

        val yesterdayStart = Day.startOf(today.minusDays(1))
        val yesterdaySoFar = relevant(foregroundTimes(context, yesterdayStart, yesterdayStart + (now - todayStart))).values.sum()

        val week = (6 downTo 1).map { back ->
            val day = today.minusDays(back.toLong())
            day to relevant(foregroundTimes(context, Day.startOf(day), Day.startOf(day.plusDays(1)))).values.sum()
        } + (today to todayTotal)

        return ScreenTime(
            todayTotal = todayTotal,
            todayApps = todayApps,
            yesterdaySoFar = yesterdaySoFar,
            yesterdayTotal = week[week.size - 2].second,
            week = week,
        )
    }

    fun todayTimes(context: Context, now: Long = System.currentTimeMillis()): Map<String, Long> =
        foregroundTimes(context, Day.startOfToday(), now)

    fun usedToday(context: Context, packageName: String, now: Long = System.currentTimeMillis()): Long =
        todayTimes(context, now)[packageName] ?: 0L
}
