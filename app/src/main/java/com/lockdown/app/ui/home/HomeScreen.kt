package com.lockdown.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.LockdownState
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.PhaseKind
import com.lockdown.app.engine.formatClock
import com.lockdown.app.engine.phaseAt
import com.lockdown.app.data.AppInfoCache
import com.lockdown.app.data.BlockList
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.pushup.PushupActivity
import com.lockdown.app.service.LockdownService
import com.lockdown.app.ui.study.StartSessionDialog
import com.lockdown.app.engine.RewardsCalc
import com.lockdown.app.engine.formatDuration
import com.lockdown.app.ui.stats.StreakCards
import com.lockdown.app.ui.Tab
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.ExtraTimeButton
import com.lockdown.app.ui.limits.rememberTodayUsage
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.theme.LockdownColors
import com.lockdown.app.util.PermissionStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    state: LockdownState,
    now: Long,
    permissions: PermissionStatus,
    onOpenSetup: () -> Unit,
    onOpenTab: (Tab) -> Unit,
) {
    val usage = rememberTodayUsage()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Lockdown", style = MaterialTheme.typography.headlineMedium)
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!permissions.essentialsGranted || permissions.missingCount > 0) {
            item { PermissionCard(permissions, onOpenSetup) }
        }
        item { StatusHero(state, now) }
        item { StreakCards(RewardsCalc.summarize(state)) }
        item { PushupCard(state) }
        item { ExtraTimeCard(state, now) }
        if (!BlockEngine.sessionActive(state, now)) {
            item { QuickStart(state, onOpenStudy = { onOpenTab(Tab.Study) }) }
        }
        if (state.limits.isNotEmpty()) {
            item { LimitsSummary(state, usage, onManage = { onOpenTab(Tab.Limits) }) }
        }
    }
}

@Composable
private fun PushupCard(state: LockdownState) {
    val context = LocalContext.current
    SectionCard {
        Text("Earn unlock time", style = MaterialTheme.typography.titleMedium)
        Text(
            "${LockdownStore.PUSHUPS_PER_MINUTE} push-ups = 1 minute of all apps. The time starts as soon as you finish.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.pushupCarry > 0) {
            Text(
                "${state.pushupCarry} push-up${if (state.pushupCarry == 1) "" else "s"} saved toward the next minute",
                style = MaterialTheme.typography.bodySmall,
                color = LockdownColors.Unlock,
            )
        }
        Spacer(Modifier.height(12.dp))
        BigButton(
            text = "Do push-ups",
            onClick = { context.startActivity(PushupActivity.intent(context)) },
            icon = Icons.Rounded.FitnessCenter,
            container = LockdownColors.Unlock,
            content = Color(0xFF00281A),
        )
    }
}

@Composable
private fun ExtraTimeCard(state: LockdownState, now: Long) {
    SectionCard {
        Text("Extra time", style = MaterialTheme.typography.titleMedium)
        Text(
            "Need an app for something important? Get 30 minutes, twice a day. " +
                "It only counts down while you're in a blocked app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        ExtraTimeButton(state, now)
    }
}

@Composable
private fun QuickStart(state: LockdownState, onOpenStudy: () -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<BlockList?>(null) }
    val d = state.studyDefaults
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Quick start", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${d.studyMinutes} min study · ${d.breakMinutes} min break · ${d.rounds} rounds",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onOpenStudy) { Text("Change") }
        }
        Spacer(Modifier.height(12.dp))
        if (state.blockLists.isEmpty()) {
            BigButton("Create a block list", onClick = onOpenStudy, icon = Icons.Rounded.Add)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.blockLists.forEach { list ->
                    BigButton(
                        text = "Start ${list.name}",
                        onClick = { confirm = list },
                        icon = Icons.Rounded.PlayArrow,
                        enabled = list.packages.isNotEmpty(),
                    )
                }
            }
        }
    }
    val list = confirm
    if (list != null) {
        StartSessionDialog(
            list = list,
            studyMinutes = d.studyMinutes,
            breakMinutes = d.breakMinutes,
            rounds = d.rounds,
            onDismiss = { confirm = null },
            onStart = {
                confirm = null
                LockdownStore.startSession(list, d.studyMinutes, d.breakMinutes, d.rounds)
                LockdownService.sync(context)
            },
        )
    }
}

@Composable
private fun LimitsSummary(state: LockdownState, usage: Map<String, Long>?, onManage: () -> Unit) {
    val context = LocalContext.current
    val exhausted = BlockEngine.exhaustedToday(state)
    val rows = state.limits
        .map { limit ->
            val used = usage?.get(limit.packageName) ?: 0L
            val fraction = if (limit.packageName in exhausted) 1f
            else (used.toFloat() / (com.lockdown.app.engine.Schedule.minutesFor(limit) * 60_000L)).coerceIn(0f, 1f)
            Triple(limit, used, fraction)
        }
        .sortedByDescending { it.third }
        .take(4)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today's limits", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onManage) { Text("Manage") }
        }
        com.lockdown.app.engine.Schedule.todayNote()?.let { note ->
            Text(note, style = MaterialTheme.typography.bodyMedium, color = LockdownColors.Unlock)
        }
        rows.forEach { (limit, used, fraction) ->
            val blocked = limit.packageName in exhausted
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(limit.packageName, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(
                            AppInfoCache.label(context, limit.packageName),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (blocked) "Blocked" else "${formatDuration(used)} / ${com.lockdown.app.engine.Schedule.minutesFor(limit)}m",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (blocked) LockdownColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = when {
                            blocked -> LockdownColors.Danger
                            fraction > 0.8f -> LockdownColors.Warning
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(permissions: PermissionStatus, onOpenSetup: () -> Unit) {
    val critical = !permissions.essentialsGranted
    SectionCard(container = if (critical) LockdownColors.Danger.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = if (critical) LockdownColors.Danger else LockdownColors.Warning)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (critical) "Blocking can't work yet" else "Almost set up",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${permissions.missingCount} permission${if (permissions.missingCount == 1) "" else "s"} missing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        BigButton("Fix permissions", onClick = onOpenSetup)
    }
}

@Composable
fun StatusHero(state: LockdownState, now: Long) {
    val session = state.session
    val phase = session?.phaseAt(now)
    val usedUp = BlockEngine.exhaustedToday(state)
    when {
        session != null && phase != null && phase.kind != PhaseKind.DONE -> {
            val study = phase.kind == PhaseKind.STUDY
            HeroCard(
                icon = if (study) Icons.Rounded.MenuBook else Icons.Rounded.Coffee,
                accent = if (study) MaterialTheme.colorScheme.primary else LockdownColors.Unlock,
                label = if (study) "Studying · round ${phase.round} of ${session.rounds}" else "Break · round ${phase.round} of ${session.rounds}",
                big = formatClock(phase.endsAt - now),
                caption = if (study) "${session.listName} apps are blocked" else "Apps are open until the break ends",
            )
        }
        BlockEngine.pushupUnlocked(state, now) -> HeroCard(
            icon = Icons.Rounded.LockOpen,
            accent = LockdownColors.Unlock,
            label = "Unlocked with push-ups",
            big = formatClock(state.unlockUntil - now),
            caption = "Blocking comes back when this hits zero",
        )
        BlockEngine.hasExtraTime(state) -> HeroCard(
            icon = Icons.Rounded.LockOpen,
            accent = LockdownColors.Unlock,
            label = "Extra time",
            big = formatClock(state.extensionBalanceMs),
            caption = "Only counts down while you use a blocked app",
        )
        usedUp.isNotEmpty() -> HeroCard(
            icon = Icons.Rounded.Lock,
            accent = LockdownColors.Danger,
            label = "Daily limit reached",
            big = "${usedUp.size} app${if (usedUp.size == 1) "" else "s"}",
            caption = "Blocked until midnight",
        )
        else -> HeroCard(
            icon = Icons.Rounded.CheckCircle,
            accent = LockdownColors.Unlock,
            label = "All clear",
            big = "Nothing blocked",
            caption = if (state.limits.isEmpty()) "Add a time limit or start a study session" else "Your limits are being watched",
        )
    }
}

@Composable
private fun HeroCard(icon: ImageVector, accent: Color, label: String, big: String, caption: String) {
    SectionCard(container = accent.copy(alpha = 0.12f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = accent) }
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(14.dp))
        Text(big, style = MaterialTheme.typography.displayMedium, fontFamily = FontFamily.Monospace, color = accent)
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
