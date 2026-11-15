package com.apexform.app.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexform.app.ui.theme.ApexColors
import kotlin.math.abs
import kotlin.math.max

/** One value of a chart with the text shown when it is selected, e.g. "12 Nov". */
data class ChartPoint(val value: Int, val label: String)

/**
 * Header shared by both charts: the title names the single series (so no legend is needed) and the
 * value shown is the selected point, or the latest one by default. Values wear text colours; only
 * the marks use the accent.
 */
@Composable
private fun ChartHeader(title: String, unit: String, point: ChartPoint?) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, color = ApexColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (point != null) "${point.value} $unit" else "–",
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                color = ApexColors.Text,
            )
        }
        if (point != null) {
            Text(point.label, color = ApexColors.TextDim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** A "nice" axis maximum at or above [value], so the grid lines land on round numbers. */
private fun niceMax(value: Int): Int {
    if (value <= 4) return 4
    var magnitude = 1
    while (magnitude * 10 <= value) magnitude *= 10
    for (m in listOf(1, 2, 3, 4, 5, 6, 8, 10)) {
        if (m * magnitude >= value) return m * magnitude
    }
    return 10 * magnitude
}

/**
 * Single-series line chart: 2 dp line, 8 dp markers with a surface ring, hairline grid and a zero
 * baseline. Tap or drag across it to read any point.
 */
@Composable
fun LineChart(title: String, unit: String, points: List<ChartPoint>, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val shown = selected?.let { points.getOrNull(it) } ?: points.lastOrNull()
    Column(modifier) {
        ChartHeader(title, unit, shown)
        if (points.isEmpty()) return@Column
        val top = niceMax(points.maxOf { it.value })
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(top = 10.dp)
                .pointerInput(points) {
                    detectTapGestures { pos -> selected = nearest(pos.x, size.width.toFloat(), points.size) }
                }
                .pointerInput(points) {
                    detectDragGestures(onDragEnd = { selected = null }) { change, _ ->
                        selected = nearest(change.position.x, size.width.toFloat(), points.size)
                    }
                },
        ) {
            val pad = 6.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            fun x(i: Int) = pad + if (points.size == 1) w / 2 else w * i / (points.size - 1)
            fun y(v: Int) = pad + h - h * v / top

            // Recessive grid: baseline, middle and top, solid hairlines.
            for (g in 0..2) {
                val gy = pad + h * g / 2
                drawLine(ApexColors.Outline, Offset(pad, gy), Offset(size.width - pad, gy), strokeWidth = 1.dp.toPx())
            }
            if (points.size > 1) {
                val path = Path()
                points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.value)) else path.lineTo(x(i), y(p.value)) }
                drawPath(path, ApexColors.Accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val active = selected ?: points.lastIndex
            points.forEachIndexed { i, p ->
                // Markers only where they fit; the active one is always drawn, larger.
                if (i == active || points.size <= 16) {
                    val r = if (i == active) 6.dp.toPx() else 4.dp.toPx()
                    drawCircle(ApexColors.Card, r + 2.dp.toPx(), Offset(x(i), y(p.value)))
                    drawCircle(ApexColors.Accent, r, Offset(x(i), y(p.value)))
                }
            }
            selected?.let { i ->
                drawLine(ApexColors.TextFaint, Offset(x(i), pad), Offset(x(i), pad + h), strokeWidth = 1.dp.toPx())
                drawCircle(ApexColors.Card, 8.dp.toPx(), Offset(x(i), y(points[i].value)))
                drawCircle(ApexColors.Accent, 6.dp.toPx(), Offset(x(i), y(points[i].value)))
            }
        }
        AxisLabels(points.first().label, points.last().label.takeIf { points.size > 1 }, "0 – $top $unit")
    }
}

/**
 * Bar chart: thin bars (≤ 24 dp) growing from one baseline with a rounded data end, the latest bar
 * in full accent and earlier ones dimmed. Tap a bar to read it.
 */
@Composable
fun BarChart(title: String, unit: String, points: List<ChartPoint>, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val shown = selected?.let { points.getOrNull(it) } ?: points.lastOrNull()
    Column(modifier) {
        ChartHeader(title, unit, shown)
        if (points.isEmpty()) return@Column
        val top = niceMax(max(1, points.maxOf { it.value }))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(top = 10.dp)
                .pointerInput(points) {
                    detectTapGestures { pos ->
                        val slot = size.width.toFloat() / points.size
                        val i = (pos.x / slot).toInt().coerceIn(0, points.lastIndex)
                        selected = if (selected == i) null else i
                    }
                },
        ) {
            val slot = size.width / points.size
            val barWidth = minOf(24.dp.toPx(), slot - 2.dp.toPx())
            val radius = 4.dp.toPx()
            val active = selected ?: points.lastIndex
            for (g in 0..2) {
                val gy = size.height * g / 2
                drawLine(ApexColors.Outline, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
            }
            points.forEachIndexed { i, p ->
                if (p.value <= 0) return@forEachIndexed
                val barHeight = max(radius * 2, size.height * p.value / top)
                val left = slot * i + (slot - barWidth) / 2
                val color = if (i == active) ApexColors.Accent else ApexColors.Accent.copy(alpha = 0.45f)
                // Rounded at the data end, square at the baseline.
                drawRoundRect(color, Offset(left, size.height - barHeight), Size(barWidth, barHeight), CornerRadius(radius))
                drawRect(color, Offset(left, size.height - radius), Size(barWidth, radius))
            }
        }
        AxisLabels(points.first().label, points.last().label.takeIf { points.size > 1 }, "0 – $top $unit")
    }
}

@Composable
private fun AxisLabels(first: String, last: String?, range: String) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(first, color = ApexColors.TextFaint, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(range, color = ApexColors.TextFaint, fontSize = 11.sp)
        Text(
            last.orEmpty(),
            color = ApexColors.TextFaint,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

private fun nearest(x: Float, width: Float, count: Int): Int? {
    if (count == 0 || width <= 0f) return null
    if (count == 1) return 0
    val step = width / (count - 1)
    return (0 until count).minBy { abs(it * step - x) }
}
