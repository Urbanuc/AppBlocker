package com.lockin.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lockin.app.ui.common.formatDuration
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Mist
import kotlin.math.ceil

private val MinuteAxes = longArrayOf(20, 40, 60, 80, 100)
private val HourAxes = longArrayOf(4, 8, 12, 16, 20, 24, 32, 40, 60, 80, 100)
private val DayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

/** Top of the y axis, chosen so the four grid lines fall on round numbers. */
private fun axisMaxMs(maxMs: Long): Long {
    val minutes = maxMs / 60_000.0
    MinuteAxes.firstOrNull { it >= minutes }?.let { return it * 60_000L }
    val hours = maxMs / 3_600_000.0
    val nice = HourAxes.firstOrNull { it >= hours } ?: (ceil(hours / 20.0).toLong() * 20)
    return nice * 3_600_000L
}

private fun axisLabel(ms: Long): String {
    if (ms <= 0L) return "0"
    if (ms < 3_600_000L) return "${ms / 60_000}m"
    val hours = ms / 3_600_000.0
    return if (hours % 1.0 == 0.0) "${hours.toInt()}h" else String.format(java.util.Locale.US, "%.1fh", hours)
}

/** Cumulative focus time across Monday..Sunday: this week in gold, last week as a dashed grey line for comparison. */
@Composable
fun WeeklyChart(
    thisWeek: List<Long?>,
    lastWeek: List<Long>,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = Mist)
    val highest = maxOf(thisWeek.filterNotNull().maxOrNull() ?: 0L, lastWeek.maxOrNull() ?: 0L)
    val axisMax = axisMaxMs(maxOf(highest, 1L))
    val thisTotal = thisWeek.filterNotNull().lastOrNull() ?: 0L
    val lastIndex = thisWeek.indexOfLast { it != null }.coerceAtLeast(0)
    val lastWeekSamePoint = lastWeek.getOrElse(lastIndex) { 0L }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Legend(Gold, "This week", formatDuration(thisTotal))
            Legend(Mist, "Last week, same point", formatDuration(lastWeekSamePoint))
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(190.dp),
        ) {
            val left = 34.dp.toPx()
            val right = 8.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = 22.dp.toPx()
            val plotW = size.width - left - right
            val plotH = size.height - top - bottom

            fun xAt(i: Int) = left + plotW * i / 6f
            fun yAt(ms: Long) = top + plotH * (1f - ms.toFloat() / axisMax)

            // Grid + y labels.
            for (i in 0..3) {
                val y = top + plotH * (1f - i / 3f)
                drawLine(Hairline, Offset(left, y), Offset(size.width - right, y), strokeWidth = 1.dp.toPx())
                val label = measurer.measure(axisLabel(axisMax * i / 3), labelStyle)
                drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
            }
            // Day letters.
            DayLetters.forEachIndexed { i, letter ->
                val label = measurer.measure(letter, labelStyle)
                drawText(label, topLeft = Offset(xAt(i) - label.size.width / 2f, size.height - bottom + 5.dp.toPx()))
            }

            // Last week.
            val lastPath = Path()
            lastWeek.forEachIndexed { i, ms ->
                if (i == 0) lastPath.moveTo(xAt(i), yAt(ms)) else lastPath.lineTo(xAt(i), yAt(ms))
            }
            drawPath(
                lastPath,
                color = Mist.copy(alpha = 0.55f),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
                ),
            )

            // This week, only up to today.
            val points = thisWeek.mapIndexedNotNull { i, ms -> ms?.let { Offset(xAt(i), yAt(it)) } }
            if (points.isNotEmpty()) {
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(points.last().x, top + plotH)
                    lineTo(points.first().x, top + plotH)
                    close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(Gold.copy(alpha = 0.28f), Gold.copy(alpha = 0f)), startY = top, endY = top + plotH))
                drawPath(line, GoldBright, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                points.forEach { p ->
                    drawCircle(Bone, radius = 4.5.dp.toPx(), center = p)
                    drawCircle(Gold, radius = 3.dp.toPx(), center = p)
                }
            }
        }
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 14.dp, height = 3.dp)) { drawRect(color) }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Mist)
            Text(value, style = MaterialTheme.typography.titleSmall, color = Bone)
        }
    }
}
