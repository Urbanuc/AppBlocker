package com.apexform.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.apexform.app.timer.TimerState
import com.apexform.app.ui.theme.ApexColors

/**
 * Circular countdown. It only renders `endAt - now` every frame, so it is always right after the
 * screen was off or the timer was changed from the notification.
 */
@Composable
fun CountdownRing(
    timer: TimerState,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    content: @Composable (remainingMs: Long) -> Unit,
) {
    val remaining by produceState(timer.remainingMs(), timer) {
        while (true) {
            withFrameMillis { value = timer.remainingMs() }
        }
    }
    val progress = if (timer.totalMs > 0) (remaining.toFloat() / timer.totalMs).coerceIn(0f, 1f) else 0f
    Box(modifier.widthIn(max = 320.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = ApexColors.Card,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            drawArc(
                color = if (dimmed) ApexColors.TextDim else ApexColors.Accent,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        content(remaining)
    }
}
