package com.lockin.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lockin.app.ui.common.formatDuration
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface3
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.pow

private val HeatEmpty = Surface3
private val HeatLow = Color(0xFF4A3A14)
private val HeatHigh = Color(0xFFFFD36B)

/** Dark gold for a short day, bright gold from 3 hours up. */
fun heatColor(ms: Long): Color {
    if (ms <= 0L) return HeatEmpty
    val t = (ms / (3 * 3_600_000f)).coerceIn(0f, 1f).pow(0.65f)
    return lerp(HeatLow, HeatHigh, t)
}

/** GitHub-style calendar of daily focus time: one column per week (Mon-Sun), oldest on the left. */
@Composable
fun Heatmap(perDay: Map<LocalDate, Long>, today: LocalDate, weeks: Int = 18, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Mist)
    val start = remember(today, weeks) { mondayOf(today).minusWeeks((weeks - 1).toLong()) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val dayFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(weeks / 8.8f)
                .pointerInput(start, today) {
                    detectTapGestures { tap ->
                        val pitch = size.width / weeks.toFloat()
                        val week = (tap.x / pitch).toInt()
                        val row = ((tap.y - pitch * 1.6f) / pitch).toInt()
                        val day = if (week in 0 until weeks && row in 0..6) start.plusDays(week * 7L + row) else null
                        selected = day?.takeIf { !it.isAfter(today) }
                    }
                },
        ) {
            val pitch = size.width / weeks
            val cell = pitch * 0.84f
            val top = pitch * 1.6f
            val corner = CornerRadius(cell * 0.24f)

            // Month names above the first column of each month.
            var lastMonth = -1
            for (w in 0 until weeks) {
                val monday = start.plusDays(w * 7L)
                if (monday.monthValue != lastMonth) {
                    lastMonth = monday.monthValue
                    val farFromNext = w != 0 || start.plusWeeks(3).monthValue != monday.monthValue
                    if (farFromNext) {
                        val text = measurer.measure(monday.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()), labelStyle)
                        drawText(text, topLeft = Offset(w * pitch, (top - text.size.height) / 2f))
                    }
                }
            }

            for (w in 0 until weeks) {
                for (r in 0..6) {
                    val day = start.plusDays(w * 7L + r)
                    if (day.isAfter(today)) continue
                    val origin = Offset(w * pitch, top + r * pitch)
                    drawRoundRect(heatColor(perDay[day] ?: 0L), origin, Size(cell, cell), corner)
                    if (day == selected) {
                        drawRoundRect(Bone, origin, Size(cell, cell), corner, style = Stroke(width = 1.5.dp.toPx()))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val picked = selected
            Text(
                text = when {
                    picked == null -> "Tap a day"
                    (perDay[picked] ?: 0L) <= 0L -> "${dayFormat.format(picked)} · no focus"
                    else -> "${dayFormat.format(picked)} · ${formatDuration(perDay[picked] ?: 0L)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (picked == null) Mist else Bone,
                modifier = Modifier.weight(1f),
            )
            Text("Less", style = MaterialTheme.typography.labelSmall, color = Mist)
            Spacer(Modifier.width(6.dp))
            listOf(0L, 20L, 60L, 120L, 180L).forEach { minutes ->
                Canvas(Modifier.size(12.dp)) {
                    drawRoundRect(heatColor(minutes * 60_000L), size = size, cornerRadius = CornerRadius(3.dp.toPx()))
                }
                Spacer(Modifier.width(3.dp))
            }
            Spacer(Modifier.width(3.dp))
            Text("More", style = MaterialTheme.typography.labelSmall, color = Mist)
        }
    }
}
