package com.apexform.app.domain

import com.apexform.app.data.Session
import com.apexform.app.data.SetLog
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsTest {

    private val training = setOf(1, 2, 4, 5) // Mon, Tue, Thu, Fri

    private fun session(id: Long, date: LocalDate): Session {
        val start = date.atTime(17, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return Session(id = id, dayId = 1, dayName = "Push", startedAt = start, finishedAt = start + 45 * 60_000)
    }

    private fun log(session: Long, name: String, set: Int, actual: Int, timed: Boolean = false) =
        SetLog(sessionId = session, exerciseId = 1, exerciseName = name, setIndex = set, target = 10, actual = actual, timed = timed, loggedAt = 0)

    // 2026-11-09 is a Monday.
    private val monday = LocalDate.of(2026, 11, 9)

    @Test
    fun `rest days do not break the streak`() {
        val sessions = listOf(session(1, monday), session(2, monday.plusDays(1)), session(3, monday.plusDays(3)))
        // Thursday evening, Wednesday was a rest day.
        assertEquals(3, Stats.streak(sessions, training, today = monday.plusDays(3)))
    }

    @Test
    fun `today does not break the streak before the workout is done`() {
        val sessions = listOf(session(1, monday), session(2, monday.plusDays(1)))
        assertEquals(2, Stats.streak(sessions, training, today = monday.plusDays(3)))
    }

    @Test
    fun `a missed training day resets the streak`() {
        val sessions = listOf(session(1, monday), session(2, monday.plusDays(3)))
        // Tuesday was skipped.
        assertEquals(1, Stats.streak(sessions, training, today = monday.plusDays(3)))
        assertEquals(0, Stats.streak(emptyList(), training, today = monday))
    }

    @Test
    fun `weeks contain sessions and reps, holds excluded`() {
        val sessions = listOf(session(1, monday), session(2, monday.plusDays(1)), session(3, monday.minusDays(7)))
        val logs = listOf(
            log(1, "Dips", 0, 9), log(1, "Dips", 1, 8),
            log(2, "Rows", 0, 16), log(2, "Hold", 0, 20, timed = true),
            log(3, "Dips", 0, 7),
        )
        val weeks = Stats.weeks(sessions, logs, count = 2, today = monday.plusDays(2))
        assertEquals(listOf(monday.minusDays(7), monday), weeks.map { it.start })
        assertEquals(listOf(1, 2), weeks.map { it.sessions })
        assertEquals(listOf(7, 33), weeks.map { it.reps })
    }

    @Test
    fun `personal bests and exercise history`() {
        val sessions = listOf(session(1, monday), session(2, monday.plusDays(3)))
        val logs = listOf(log(1, "Dips", 0, 9), log(1, "Dips", 1, 8), log(2, "Dips", 0, 11), log(2, "Dips", 1, 5))
        val best = Stats.personalBests(logs).single()
        assertEquals(11, best.bestSet)
        assertEquals(17, best.bestTotal)
        val history = Stats.exerciseHistory("Dips", sessions, logs)
        assertEquals(listOf(17, 16), history.map { it.total })
        assertEquals(listOf(9, 11), history.map { it.best })
    }

    @Test
    fun `duration formatting`() {
        assertEquals("0:45", Stats.formatDuration(45_000))
        assertEquals("42:05", Stats.formatDuration((42 * 60 + 5) * 1000L))
        assertEquals("1:02:03", Stats.formatDuration((3600 + 2 * 60 + 3) * 1000L))
    }
}
