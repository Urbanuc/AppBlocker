package com.lockdown.app.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object Day {
    fun today(): String = LocalDate.now().toString()

    fun of(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    fun startOf(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun startOfToday(): Long = startOf(LocalDate.now())

    fun nextMidnight(): Long = startOf(LocalDate.now().plusDays(1))
}

/** 18:32 or 1:05:09 — for countdowns. */
fun formatClock(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

/** 1h 5m, 45m, <1m — for amounts of screen time. */
fun formatDuration(millis: Long): String {
    val totalMinutes = millis / 60_000L
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m"
        millis > 0 -> "<1m"
        else -> "0m"
    }
}
