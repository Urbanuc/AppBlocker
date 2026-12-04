package com.lockdown.app.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.BlockList
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.data.StudySession
import com.lockdown.app.engine.PhaseKind
import com.lockdown.app.engine.SessionPhase
import com.lockdown.app.engine.endsAt
import com.lockdown.app.engine.formatClock
import com.lockdown.app.engine.phaseAt
import com.lockdown.app.service.LockdownService
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.components.SectionTitle
import com.lockdown.app.ui.theme.LockdownColors
import java.text.DateFormat
import java.util.Date

@Composable
fun StudyScreen(state: LockdownState, now: Long) {
    val session = state.session
    val phase = session?.phaseAt(now)
    if (session != null && phase != null && phase.kind != PhaseKind.DONE) {
        ActiveSession(session, phase, now)
    } else {
        SessionSetup(state)
    }
}

// ---------------------------------------------------------------- running session

@Composable
private fun ActiveSession(session: StudySession, phase: SessionPhase, now: Long) {
    val study = phase.kind == PhaseKind.STUDY
    val accent = if (study) MaterialTheme.colorScheme.primary else LockdownColors.Unlock
    val phaseLength = (if (study) session.studyMinutes else session.breakMinutes) * 60_000L
    val left = (phase.endsAt - now).coerceAtLeast(0L)
    val progress = if (phaseLength > 0) 1f - left.toFloat() / phaseLength else 1f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                if (study) "STUDY" else "BREAK",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.15f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        item {
            Box(Modifier.fillMaxWidth(0.85f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                val track = MaterialTheme.colorScheme.surfaceContainerHigh
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 18.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    drawArc(
                        accent, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatClock(left),
                        style = MaterialTheme.typography.displayLarge,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        "Round ${phase.round} of ${session.rounds}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { RoundDots(session, phase) }
        item {
            SectionCard {
                Text(
                    if (study) "${session.listName}: ${session.packages.size} apps blocked" else "Break: your apps are open",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Session ends at ${timeOf(session.endsAt())}. " +
                        "${session.studyMinutes} min study · ${session.breakMinutes} min break.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (session.packages.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    AppIconRow(session.packages)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Strict mode: a running session can't be stopped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RoundDots(session: StudySession, phase: SessionPhase) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (round in 1..session.rounds) {
            val done = round < phase.round || (round == phase.round && phase.kind == PhaseKind.BREAK)
            val current = round == phase.round && phase.kind == PhaseKind.STUDY
            Box(
                Modifier
                    .size(if (current) 14.dp else 10.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            done -> MaterialTheme.colorScheme.primary
                            current -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
            )
        }
    }
}

// ---------------------------------------------------------------- setup

@Composable
private fun SessionSetup(state: LockdownState) {
    val context = LocalContext.current
    val defaults = state.studyDefaults
    var studyMinutes by remember { mutableIntStateOf(defaults.studyMinutes) }
    var breakMinutes by remember { mutableIntStateOf(defaults.breakMinutes) }
    var rounds by remember { mutableIntStateOf(defaults.rounds) }
    var selectedId by remember { mutableStateOf(defaults.listId ?: state.blockLists.firstOrNull()?.id) }
    var editing by remember { mutableStateOf<BlockList?>(null) }
    var confirming by remember { mutableStateOf(false) }

    val selected = state.blockLists.firstOrNull { it.id == selectedId } ?: state.blockLists.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Study session", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Apps on the list are blocked while you study. During breaks every app is open, even ones over their limit.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { SectionTitle("Block lists") }
        if (state.blockLists.isEmpty()) {
            item {
                SectionCard {
                    Text("No lists yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Make one like \"School\" (games and social media) or \"Total\" (everything that distracts you).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(state.blockLists, key = { it.id }) { list ->
            BlockListCard(
                list = list,
                selected = list.id == selected?.id,
                onSelect = { selectedId = list.id },
                onEdit = { editing = list },
            )
        }
        item {
            TextButton(onClick = { editing = BlockList(id = newId(), name = "", packages = emptyList()) }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("New block list")
            }
        }
        item { SectionTitle("Timer") }
        item {
            SectionCard {
                Stepper("Study", "$studyMinutes min", onMinus = { studyMinutes = (studyMinutes - 5).coerceAtLeast(5) }) {
                    studyMinutes = (studyMinutes + 5).coerceAtMost(180)
                }
                Spacer(Modifier.height(8.dp))
                Stepper("Break", "$breakMinutes min", onMinus = { breakMinutes = (breakMinutes - 1).coerceAtLeast(1) }) {
                    breakMinutes = (breakMinutes + 1).coerceAtMost(60)
                }
                Spacer(Modifier.height(8.dp))
                Stepper("Rounds", "$rounds", onMinus = { rounds = (rounds - 1).coerceAtLeast(1) }) {
                    rounds = (rounds + 1).coerceAtMost(12)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(25, 5, 4), Triple(50, 10, 2), Triple(45, 15, 3)).forEach { (s, b, r) ->
                        FilterChip(
                            selected = studyMinutes == s && breakMinutes == b && rounds == r,
                            onClick = { studyMinutes = s; breakMinutes = b; rounds = r },
                            label = { Text("$s/$b × $r") },
                        )
                    }
                }
            }
        }
        item {
            val total = (studyMinutes * rounds + breakMinutes * (rounds - 1)) * 60_000L
            Text(
                "Total ${formatClock(total)} · ends around ${timeOf(System.currentTimeMillis() + total)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            BigButton(
                text = if (selected == null) "Create a block list first" else "Start: ${selected.name}",
                onClick = { confirming = true },
                enabled = selected != null && selected.packages.isNotEmpty(),
                icon = Icons.Rounded.PlayArrow,
            )
        }
    }

    val list = editing
    if (list != null) {
        BlockListEditor(
            initial = list,
            isNew = state.blockLists.none { it.id == list.id },
            onDismiss = { editing = null },
            onSave = {
                LockdownStore.saveBlockList(it)
                selectedId = it.id
                editing = null
            },
            onDelete = {
                LockdownStore.deleteBlockList(list.id)
                editing = null
            },
        )
    }

    if (confirming && selected != null) {
        StartSessionDialog(
            list = selected,
            studyMinutes = studyMinutes,
            breakMinutes = breakMinutes,
            rounds = rounds,
            onDismiss = { confirming = false },
            onStart = {
                confirming = false
                LockdownStore.startSession(selected, studyMinutes, breakMinutes, rounds)
                LockdownService.sync(context)
            },
        )
    }
}

@Composable
fun StartSessionDialog(
    list: BlockList,
    studyMinutes: Int,
    breakMinutes: Int,
    rounds: Int,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
) {
    val total = (studyMinutes * rounds + breakMinutes * (rounds - 1)) * 60_000L
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        title = { Text("Start ${list.name}?") },
        text = {
            Text(
                "$rounds × $studyMinutes min study with $breakMinutes min breaks. " +
                    "${list.packages.size} apps get blocked while you study.\n\n" +
                    "Strict mode: you can't stop this session. It ends at ${timeOf(System.currentTimeMillis() + total)}.",
            )
        },
        confirmButton = { TextButton(onClick = onStart) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
private fun BlockListCard(list: BlockList, selected: Boolean, onSelect: () -> Unit, onEdit: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onSelect),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(list.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${list.packages.size} app${if (list.packages.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onEdit) { Text("Edit") }
            }
            if (list.packages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                AppIconRow(list.packages)
            }
        }
    }
}

@Composable
fun AppIconRow(packages: List<String>, max: Int = 7) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        packages.take(max).forEach { AppIcon(it, size = 28.dp) }
        if (packages.size > max) {
            Text(
                "+${packages.size - max}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = onMinus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = "Less $label")
        }
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(96.dp),
        )
        FilledTonalIconButton(onClick = onPlus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = "More $label")
        }
    }
}

private fun newId(): String = java.util.UUID.randomUUID().toString()

fun timeOf(millis: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

