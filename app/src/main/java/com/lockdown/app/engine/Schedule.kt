package com.lockdown.app.engine

import com.lockdown.app.data.AppLimit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Weekly rhythm for daily limits:
 * - Friday from 14:00 until midnight: all limits are off.
 * - Saturday and Sunday: every limit is 30% longer.
 * - Monday to Friday 14:00: limits as set.
 */
object Schedule {
    const val WEEKEND_BONUS = 1.3
    const val FRIDAY_FREE_FROM_HOUR = 14

    fun limitsPaused(at: LocalDateTime = LocalDateTime.now()): Boolean =
        at.dayOfWeek == DayOfWeek.FRIDAY && at.hour >= FRIDAY_FREE_FROM_HOUR

    fun isWeekend(date: LocalDate = LocalDate.now()): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    /** The limit that applies on [date]: 30% more on weekends. */
    fun minutesFor(limit: AppLimit, date: LocalDate = LocalDate.now()): Int =
        if (isWeekend(date)) (limit.minutesPerDay * WEEKEND_BONUS).roundToInt() else limit.minutesPerDay

    /** Short note for the UI about today's rule, or null on normal days. */
    fun todayNote(at: LocalDateTime = LocalDateTime.now()): String? = when {
        limitsPaused(at) -> "Friday afternoon: all limits are off until midnight"
        isWeekend(at.toLocalDate()) -> "Weekend: +30% on every limit"
        else -> null
    }
}
