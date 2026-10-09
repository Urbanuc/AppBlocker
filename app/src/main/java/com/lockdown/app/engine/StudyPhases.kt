package com.lockdown.app.engine

import com.lockdown.app.data.StudySession

enum class PhaseKind { STUDY, BREAK, DONE }

/** [index] counts phases from 0: study 1 = 0, break 1 = 1, study 2 = 2, … ; DONE is the last index. */
data class SessionPhase(val kind: PhaseKind, val round: Int, val endsAt: Long, val index: Int)

private const val MINUTE = 60_000L

fun StudySession.totalMillis(): Long =
    rounds * studyMinutes * MINUTE + (rounds - 1).coerceAtLeast(0) * breakMinutes * MINUTE

fun StudySession.endsAt(): Long = startedAt + totalMillis()

fun StudySession.phaseAt(now: Long): SessionPhase {
    val studyMs = studyMinutes * MINUTE
    val breakMs = breakMinutes * MINUTE
    val cycle = studyMs + breakMs
    val total = totalMillis()
    val elapsed = (now - startedAt).coerceAtLeast(0L)
    if (elapsed >= total || cycle <= 0L) {
        return SessionPhase(PhaseKind.DONE, rounds, startedAt + total, rounds * 2 - 1)
    }
    val roundIndex = (elapsed / cycle).toInt()
    val roundStart = startedAt + roundIndex * cycle
    val inCycle = elapsed - roundIndex * cycle
    return if (inCycle < studyMs) {
        SessionPhase(PhaseKind.STUDY, roundIndex + 1, roundStart + studyMs, roundIndex * 2)
    } else {
        SessionPhase(PhaseKind.BREAK, roundIndex + 1, roundStart + cycle, roundIndex * 2 + 1)
    }
}
