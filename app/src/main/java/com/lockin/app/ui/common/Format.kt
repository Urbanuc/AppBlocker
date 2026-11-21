package com.lockin.app.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 24:56 or 1:05:12 - used for the big timer and durations. */
fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

/** 1h 05m / 24m / 45s - for compact totals. */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    return when {
        h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
        m > 0 -> "${m}m"
        else -> "${total}s"
    }
}

/** Sessions saved before a subject was picked (or never) show up under this name. */
fun displayCategory(name: String): String = name.ifBlank { "Uncategorized" }

fun formatHours(ms: Long): String = String.format(Locale.US, "%.1fh", ms / 3_600_000.0)

private val dateTimeFormat: DateTimeFormatter
    get() = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.getDefault())

fun formatDateTime(epochMs: Long): String =
    dateTimeFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun epochToLocalDate(epochMs: Long): LocalDate =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
