package com.lockdown.app.engine

import com.lockdown.app.data.LockdownState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class BadgeKind { PUSHUPS, STUDY, LIMITS }

data class Badge(
    val title: String,
    val description: String,
    val kind: BadgeKind,
    val earned: Boolean,
    /** e.g. "64 / 100" while not earned yet. */
    val progress: String,
)

data class RewardSummary(
    val studyStreak: Int,
    val bestStudyStreak: Int,
    val sessionsCompleted: Int,
    val limitStreak: Int,
    val bestLimitStreak: Int,
    /** Null when there are no limits; false once a limit ran out today. */
    val todayUnderLimits: Boolean?,
    val pushupsToday: Int,
    val pushupsWeek: Int,
    val pushupsAllTime: Int,
    val bestPushupDay: Int,
    val badges: List<Badge>,
)

object RewardsCalc {

    /** Consecutive days up to today (or up to yesterday, if today isn't done yet). */
    fun currentStreak(days: Set<String>, today: LocalDate): Int {
        var day = if (today.toString() in days) today else today.minusDays(1)
        var count = 0
        while (day.toString() in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun bestStreak(days: Collection<String>): Int {
        val sorted = days.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.distinct().sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sorted) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    fun summarize(state: LockdownState, today: LocalDate = LocalDate.now()): RewardSummary {
        val r = state.rewards
        val studyDays = r.studyDays.toSet()
        val goodLimitDays = r.limitDays.filterValues { it }.keys
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = r.pushupsByDay.entries.sumOf { (day, count) ->
            val d = runCatching { LocalDate.parse(day) }.getOrNull()
            if (d != null && !d.isBefore(monday) && !d.isAfter(today)) count else 0
        }
        val studyStreak = currentStreak(studyDays, today)
        val bestStudy = bestStreak(studyDays)
        // Limit days are judged once they're over, so the streak runs up to yesterday.
        var limitStreak = 0
        var day = today.minusDays(1)
        while (r.limitDays[day.toString()] == true) {
            limitStreak++
            day = day.minusDays(1)
        }
        val bestLimit = bestStreak(goodLimitDays)
        val todayUnder = if (state.limits.isEmpty()) null else BlockEngine.exhaustedToday(state, today.toString()).isEmpty()

        fun count(title: String, description: String, kind: BadgeKind, value: Int, goal: Int) =
            Badge(title, description, kind, value >= goal, "${minOf(value, goal)} / $goal")

        val badges = listOf(
            count("First rep", "Do your first push-up", BadgeKind.PUSHUPS, r.pushupsAllTime, 1),
            count("Century", "100 push-ups in total", BadgeKind.PUSHUPS, r.pushupsAllTime, 100),
            count("Iron arms", "500 push-ups in total", BadgeKind.PUSHUPS, r.pushupsAllTime, 500),
            count("Thousand club", "1,000 push-ups in total", BadgeKind.PUSHUPS, r.pushupsAllTime, 1000),
            count("Big day", "50 push-ups in one day", BadgeKind.PUSHUPS, r.bestPushupDay, 50),
            count("Focused", "Finish your first study session", BadgeKind.STUDY, r.sessionsCompleted, 1),
            count("Study machine", "Finish 10 study sessions", BadgeKind.STUDY, r.sessionsCompleted, 10),
            count("On a roll", "3-day study streak", BadgeKind.STUDY, bestStudy, 3),
            count("Week of focus", "7-day study streak", BadgeKind.STUDY, bestStudy, 7),
            count("In control", "7 days in a row under your limits", BadgeKind.LIMITS, bestLimit, 7),
        )

        return RewardSummary(
            studyStreak = studyStreak,
            bestStudyStreak = bestStudy,
            sessionsCompleted = r.sessionsCompleted,
            limitStreak = limitStreak,
            bestLimitStreak = bestLimit,
            todayUnderLimits = todayUnder,
            pushupsToday = r.pushupsByDay[today.toString()] ?: 0,
            pushupsWeek = week,
            pushupsAllTime = r.pushupsAllTime,
            bestPushupDay = r.bestPushupDay,
            badges = badges,
        )
    }
}
