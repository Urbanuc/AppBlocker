package com.lockdown.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.AppInfoCache
import com.lockdown.app.data.ScreenTime
import com.lockdown.app.engine.formatDuration
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.theme.LockdownColors
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun TodayCard(data: ScreenTime) {
    SectionCard {
        Text("Screen time today", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(formatDuration(data.todayTotal), style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(6.dp))
        val diff = data.todayTotal - data.yesterdaySoFar
        if (data.yesterdaySoFar == 0L && data.yesterdayTotal == 0L) {
            Text("No data for yesterday yet", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val less = diff <= 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (less) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = if (less) LockdownColors.Unlock else LockdownColors.Warning,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${formatDuration(abs(diff))} ${if (less) "less" else "more"} than yesterday at this time",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Yesterday in total: ${formatDuration(data.yesterdayTotal)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Seven columns; the selected day (today by default) is in the accent colour, the rest grey. Tap to inspect. */
@Composable
fun WeekChart(data: ScreenTime) {
    val week = data.week
    var selected by remember(week.size) { mutableIntStateOf(week.lastIndex) }
    val max = maxOf(week.maxOfOrNull { it.second } ?: 0L, 60_000L)
    val average = week.map { it.second }.average().toLong()
    val chartHeight = 140.dp
    val (selDay, selValue) = week[selected.coerceIn(0, week.lastIndex)]
    val selLabel = if (selected == week.lastIndex) "Today" else selDay.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

    SectionCard {
        Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
        Text(
            "$selLabel: ${formatDuration(selValue)} · daily average ${formatDuration(average)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().height(chartHeight + 20.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            week.forEachIndexed { i, (_, value) ->
                val fraction = value.toFloat() / max
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { selected = i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (i == selected) {
                        Text(
                            shortDuration(value),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Box(
                        Modifier
                            .width(24.dp)
                            .height((chartHeight * fraction).coerceAtLeast(3.dp))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                if (i == selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                            ),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            week.forEachIndexed { i, (day, _) ->
                Text(
                    if (i == week.lastIndex) "Today" else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AppUsageList(data: ScreenTime) {
    val context = LocalContext.current
    var showAll by remember { mutableStateOf(false) }
    val apps = if (showAll) data.todayApps else data.todayApps.take(10)
    val top = data.todayApps.firstOrNull()?.second ?: 1L
    SectionCard {
        Text("Apps today", style = MaterialTheme.typography.titleMedium)
        if (apps.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Nothing yet today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        apps.forEach { (pkg, millis) ->
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(
                            AppInfoCache.label(context, pkg),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Text(formatDuration(millis), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(millis.toFloat() / top)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    )
                }
            }
        }
        if (data.todayApps.size > 10) {
            TextButton(onClick = { showAll = !showAll }, modifier = Modifier.padding(top = 4.dp)) {
                Text(if (showAll) "Show less" else "Show all ${data.todayApps.size} apps")
            }
        }
    }
}

private fun shortDuration(millis: Long): String {
    val minutes = millis / 60_000L
    return if (minutes >= 60) String.format(Locale.US, "%.1fh", minutes / 60.0) else "${minutes}m"
}
