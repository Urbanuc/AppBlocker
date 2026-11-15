package com.apexform.app.domain

import com.apexform.app.data.Session
import com.apexform.app.data.SetLog
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Pure calculations shared by the Progress and Friends features. */
object Stats {

    fun dateOf(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Reps counted for totals: timed holds are excluded. */
    fun reps(logs: List<SetLog>): Int = logs.filter { !it.timed }.sumOf { it.actual }

    /**
     * Streak of planned training days completed in a row. Rest days never break it, and today
     * only counts once the workout is done.
     */
    fun streak(sessions: List<Session>, trainingWeekdays: Set<Int>, today: LocalDate = LocalDate.now()): Int {
        val done = sessions.filter { it.finishedAt != null }.map { dateOf(it.startedAt) }.toSet()
        if (done.isEmpty()) return 0
        val oldest = done.min()
        var streak = 0
        var date = today
        while (!date.isBefore(oldest)) {
            val planned = date.dayOfWeek.value in trainingWeekdays
            when {
                date in done -> streak++
                planned && date != today -> return streak
            }
            date = date.minusDays(1)
        }
        return streak
    }

    data class Week(val start: LocalDate, val sessions: Int, val reps: Int)

    /** The last [count] weeks (oldest first), including empty ones. */
    fun weeks(
        sessions: List<Session>,
        logs: List<SetLog>,
        count: Int,
        today: LocalDate = LocalDate.now(),
    ): List<Week> {
        val finished = sessions.filter { it.finishedAt != null }
        val repsBySession = logs.groupBy { it.sessionId }.mapValues { reps(it.value) }
        val byWeek = finished.groupBy { weekStart(dateOf(it.startedAt)) }
        val thisWeek = weekStart(today)
        return (count - 1 downTo 0).map { back ->
            val start = thisWeek.minusWeeks(back.toLong())
            val list = byWeek[start].orEmpty()
            Week(start, list.size, list.sumOf { repsBySession[it.id] ?: 0 })
        }
    }

    data class PersonalBest(
        val exerciseName: String,
        val bestSet: Int,
        val bestSetAt: Long,
        val bestTotal: Int,
        val timed: Boolean,
    )

    fun personalBests(logs: List<SetLog>): List<PersonalBest> =
        logs.groupBy { it.exerciseName }.map { (name, list) ->
            val best = list.maxBy { it.actual }
            val bestTotal = list.groupBy { it.sessionId }.values.maxOf { s -> s.sumOf { it.actual } }
            PersonalBest(name, best.actual, best.loggedAt, bestTotal, best.timed)
        }.sortedBy { it.exerciseName }

    data class ExercisePoint(val date: LocalDate, val total: Int, val best: Int)

    /** One point per session for an exercise (matched by name so renamed ids still line up). */
    fun exerciseHistory(name: String, sessions: List<Session>, logs: List<SetLog>): List<ExercisePoint> {
        val sessionDates = sessions.filter { it.finishedAt != null }.associate { it.id to dateOf(it.startedAt) }
        return logs.filter { it.exerciseName == name && it.sessionId in sessionDates }
            .groupBy { it.sessionId }
            .map { (id, list) -> ExercisePoint(sessionDates.getValue(id), list.sumOf { it.actual }, list.maxOf { it.actual }) }
            .sortedBy { it.date }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
