package com.lockdown.app.ui.limits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.AppInfoCache
import com.lockdown.app.data.AppLimit
import com.lockdown.app.data.LimitChange
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.data.UsageRepository
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.formatDuration
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.AppPickerDialog
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.theme.LockdownColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Today's screen time per app, refreshed every [refreshMillis]. Null while loading. */
@Composable
fun rememberTodayUsage(refreshMillis: Long = 30_000L): Map<String, Long>? {
    val context = LocalContext.current
    val usage by produceState<Map<String, Long>?>(null) {
        while (true) {
            value = withContext(Dispatchers.IO) { UsageRepository.todayTimes(context) }
            delay(refreshMillis)
        }
    }
    return usage
}

@Composable
fun LimitsScreen(state: LockdownState) {
    val usage = rememberTodayUsage()
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val exhausted = BlockEngine.exhaustedToday(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Daily limits", style = MaterialTheme.typography.headlineMedium)
            com.lockdown.app.engine.Schedule.todayNote()?.let { note ->
                Text(note, style = MaterialTheme.typography.titleSmall, color = LockdownColors.Unlock)
            }
            Text(
                "When an app's time is used up, it stays blocked until midnight. " +
                    "Friday from 14:00 limits are off; on weekends you get 30% more.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
        if (state.limits.isEmpty()) {
            item {
                SectionCard {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text("No limits yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Pick an app like Instagram and give it, say, 30 minutes a day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(state.limits, key = { it.packageName }) { limit ->
            LimitRow(
                limit = limit,
                usedMillis = usage?.get(limit.packageName) ?: 0L,
                exhausted = limit.packageName in exhausted,
                onClick = { editing = limit.packageName },
            )
        }
        item {
            Spacer(Modifier.height(4.dp))
            BigButton("Add app limit", onClick = { picking = true }, icon = Icons.Rounded.Add)
            Spacer(Modifier.height(8.dp))
            Text(
                "Strict mode: lowering a limit works right away. Raising or removing one only starts tomorrow.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (picking) {
        AppPickerDialog(
            title = "Limit which app?",
            multiSelect = false,
            exclude = state.limits.map { it.packageName }.toSet(),
            onDismiss = { picking = false },
            onConfirm = { picked ->
                picking = false
                editing = picked.firstOrNull()
            },
        )
    }

    val editPkg = editing
    if (editPkg != null) {
        val existing = state.limits.firstOrNull { it.packageName == editPkg }
        LimitDialog(
            packageName = editPkg,
            existing = existing,
            onDismiss = { editing = null },
            onSave = { minutes ->
                editing = null
                val result = LockdownStore.setLimit(editPkg, minutes)
                if (result == LimitChange.TOMORROW) {
                    val name = AppInfoCache.label(context, editPkg)
                    info = if (minutes <= 0) {
                        "The limit for $name will be removed tomorrow. Today it stays at ${existing?.minutesPerDay} min."
                    } else {
                        "$name gets $minutes min from tomorrow. Today the limit stays at ${existing?.minutesPerDay} min."
                    }
                }
            },
        )
    }

    val message = info
    if (message != null) {
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text("Starts tomorrow") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { info = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun LimitRow(limit: AppLimit, usedMillis: Long, exhausted: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val todayMinutes = com.lockdown.app.engine.Schedule.minutesFor(limit)
    val paused = com.lockdown.app.engine.Schedule.limitsPaused()
    val limitMillis = todayMinutes * 60_000L
    val fraction = if (exhausted) 1f else (usedMillis.toFloat() / limitMillis).coerceIn(0f, 1f)
    val barColor = when {
        exhausted -> LockdownColors.Danger
        fraction > 0.8f -> LockdownColors.Warning
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(limit.packageName, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(AppInfoCache.label(context, limit.packageName), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (paused) "${formatDuration(usedMillis)} today · no limit this afternoon"
                        else "${formatDuration(usedMillis)} of $todayMinutes min today",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (exhausted) "Blocked" else "${formatDuration((limitMillis - usedMillis).coerceAtLeast(0L))} left",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (exhausted) LockdownColors.Danger else MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            val pending = limit.pendingMinutes
            if (pending != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (pending <= 0) "Removed from tomorrow" else "Changes to $pending min tomorrow",
                    style = MaterialTheme.typography.bodySmall,
                    color = LockdownColors.Warning,
                )
            }
        }
    }
}

private val presets = listOf(15, 30, 45, 60, 90, 120)

@Composable
private fun LimitDialog(
    packageName: String,
    existing: AppLimit?,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val context = LocalContext.current
    var minutes by remember { mutableIntStateOf(existing?.minutesPerDay ?: 30) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(packageName, size = 48.dp) },
        title = { Text(AppInfoCache.label(context, packageName)) },
        text = {
            Column {
                Text(
                    "${formatDuration(minutes * 60_000L)} per day",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = minutes.toFloat(),
                    onValueChange = { minutes = ((it / 5f).roundToInt() * 5).coerceIn(5, 240) },
                    valueRange = 5f..240f,
                    steps = 46,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = minutes == preset,
                            onClick = { minutes = preset },
                            label = { Text(formatDuration(preset * 60_000L)) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Lower limits apply right away. Higher limits or removing one start tomorrow.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(minutes) }) { Text(if (existing == null) "Add limit" else "Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(
                        onClick = { onSave(0) },
                        colors = ButtonDefaults.textButtonColors(contentColor = LockdownColors.Danger),
                    ) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
