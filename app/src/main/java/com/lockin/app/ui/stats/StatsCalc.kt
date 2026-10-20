package com.lockin.app.ui.stats

import com.lockin.app.data.SessionEntity
import com.lockin.app.ui.common.epochToLocalDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max

/** A day only counts towards the streak with at least this much focus time. */
const val STREAK_MIN_MS = 25 * 60_000L

data class Stats(
    val sessionCount: Int,
    val totalMs: Long,
    val longestMs: Long,
    /** Total divided by the days since the first session (today included). */
    val dailyAvgMs: Long,
    /** Focus time per calendar day (local time), keyed by the day a session started. */
    val perDay: Map<LocalDate, Long>,
    val currentStreak: Int,
    val bestStreak: Int,
    /** The last 7 days ending today, oldest first. */
    val last7: List<Pair<LocalDate, Long>>,
    /** Cumulative focus time Monday..Sunday of this week; null for days that haven't happened yet. */
    val thisWeekCumulative: List<Long?>,
    /** Same for last week, always 7 entries. */
    val lastWeekCumulative: List<Long>,
)

fun mondayOf(day: LocalDate): LocalDate = day.minusDays((day.dayOfWeek.value - 1).toLong())

fun computeStats(sessions: List<SessionEntity>, today: LocalDate = LocalDate.now()): Stats {
    val perDay = HashMap<LocalDate, Long>()
    var total = 0L
    var longest = 0L
    var firstDay: LocalDate? = null
    for (s in sessions) {
        val day = epochToLocalDate(s.startedAt)
        perDay[day] = (perDay[day] ?: 0L) + s.durationMs
        total += s.durationMs
        longest = max(longest, s.durationMs)
        if (firstDay == null || day.isBefore(firstDay)) firstDay = day
    }
    val dayCount = firstDay?.let { max(1L, ChronoUnit.DAYS.between(it, today) + 1) } ?: 1L

    fun qualifies(day: LocalDate) = (perDay[day] ?: 0L) >= STREAK_MIN_MS

    // Today still has time to count, so an unfinished day doesn't break a running streak.
    var current = 0
    var cursor = if (qualifies(today)) today else today.minusDays(1)
    while (qualifies(cursor)) {
        current++
        cursor = cursor.minusDays(1)
    }

    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in perDay.filterValues { it >= STREAK_MIN_MS }.keys.sorted()) {
        run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
        best = max(best, run)
        previous = day
    }

    val thisMonday = mondayOf(today)
    var running = 0L
    val thisWeek = (0 until 7).map { i ->
        val day = thisMonday.plusDays(i.toLong())
        if (day.isAfter(today)) null else {
            running += perDay[day] ?: 0L
            running
        }
    }
    running = 0L
    val lastMonday = thisMonday.minusDays(7)
    val lastWeek = (0 until 7).map { i ->
        running += perDay[lastMonday.plusDays(i.toLong())] ?: 0L
        running
    }

    val last7 = (6 downTo 0).map { back ->
        val day = today.minusDays(back.toLong())
        day to (perDay[day] ?: 0L)
    }

    return Stats(
        sessionCount = sessions.size,
        totalMs = total,
        longestMs = longest,
        dailyAvgMs = total / dayCount,
        perDay = perDay,
        currentStreak = current,
        bestStreak = best,
        last7 = last7,
        thisWeekCumulative = thisWeek,
        lastWeekCumulative = lastWeek,
    )
}
