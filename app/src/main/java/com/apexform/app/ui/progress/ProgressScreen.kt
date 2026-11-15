package com.apexform.app.ui.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.domain.Stats
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.EmptyHint
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.ScreenHeader
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.components.StatBlock
import com.apexform.app.ui.theme.ApexColors
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val longDate = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())

@Composable
fun ProgressScreen(
    onOpenSession: (Long) -> Unit,
    vm: ProgressViewModel = viewModel(factory = ProgressViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(title = "Progress") }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("${ui.streak}", "workout streak", Modifier.weight(1f), accent = true)
                StatBlock("${ui.sessionsThisWeek}/${ui.plannedPerWeek}", "this week", Modifier.weight(1f))
                StatBlock("${ui.totalSessions}", "sessions", Modifier.weight(1f))
            }
        }

        item { StreakCalendar(ui.calendar) }

        if (!ui.loading && ui.history.isEmpty()) {
            item { EmptyHint("Finish your first workout and your charts,\npersonal bests and history show up here.") }
        } else if (!ui.loading) {
            item {
                ApexCard(Modifier.fillMaxWidth()) {
                    BarChart(
                        title = "Volume per week",
                        unit = "reps",
                        points = ui.weeks.map { ChartPoint(it.reps, "week of ${it.start.format(shortDate)}") },
                    )
                }
            }

            item { SectionLabel("Per exercise") }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.exerciseNames.forEach { name ->
                        FilterChip(
                            selected = name == ui.selectedExercise,
                            onClick = { vm.selectExercise(name) },
                            label = { Text(name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ApexColors.Accent,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }
            // Two measures on different scales: two charts sharing the time axis, never two y-axes.
            item {
                val unit = if (ui.exerciseTimed) "s" else "reps"
                ApexCard(Modifier.fillMaxWidth()) {
                    LineChart(
                        title = "Total per session",
                        unit = unit,
                        points = ui.exercisePoints.map { ChartPoint(it.total, it.date.format(shortDate)) },
                    )
                    Gap(20.dp)
                    LineChart(
                        title = "Best set",
                        unit = unit,
                        points = ui.exercisePoints.map { ChartPoint(it.best, it.date.format(shortDate)) },
                    )
                }
            }

            item { SectionLabel("Personal bests") }
            item {
                ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                    ui.bests.forEach { BestRow(it) }
                }
            }

            item { SectionLabel("History") }
            items(ui.history, key = { it.session.id }) { item ->
                ApexCard(Modifier.fillMaxWidth(), onClick = { onOpenSession(item.session.id) }, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.session.dayName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                Stats.dateOf(item.session.startedAt).format(longDate) +
                                    (item.session.planName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                color = ApexColors.TextDim,
                                fontSize = 13.sp,
                            )
                            if (item.session.note.isNotBlank()) {
                                Text(
                                    item.session.note,
                                    color = ApexColors.TextFaint,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${item.reps} reps", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${item.sets} sets", color = ApexColors.TextDim, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        item { Gap(8.dp) }
    }
}

@Composable
private fun StreakCalendar(weeks: List<List<CalendarDay>>) {
    ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text("Last ${weeks.size} weeks", color = ApexColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Gap(10.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = ApexColors.TextFaint, fontSize = 11.sp)
            }
        }
        Gap(4.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.forEach { day ->
                        Surface(
                            modifier = Modifier.weight(1f).aspectRatio(1.35f),
                            shape = RoundedCornerShape(10.dp),
                            color = when (day.state) {
                                DayState.DONE -> ApexColors.Accent
                                DayState.MISSED, DayState.PLANNED -> ApexColors.CardHigh
                                DayState.REST -> Color.Transparent
                            },
                            border = when {
                                day.isToday -> BorderStroke(2.dp, ApexColors.Text)
                                day.state == DayState.REST -> BorderStroke(1.dp, ApexColors.Outline)
                                else -> null
                            },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                // The mark is not colour-only: done days carry a tick, missed ones a dash.
                                Text(
                                    when (day.state) {
                                        DayState.DONE -> "✓"
                                        DayState.MISSED -> "–"
                                        else -> ""
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (day.state == DayState.DONE) Color.White else ApexColors.TextFaint,
                                )
                            }
                        }
                    }
                }
            }
        }
        Gap(10.dp)
        Text("✓ trained   – missed   outlined = rest", color = ApexColors.TextFaint, fontSize = 11.sp)
    }
}

@Composable
private fun BestRow(best: Stats.PersonalBest) {
    val unit = if (best.timed) "s" else "reps"
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(best.exerciseName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "best session ${best.bestTotal} $unit · ${Stats.dateOf(best.bestSetAt).format(shortDate)}",
                color = ApexColors.TextDim,
                fontSize = 12.sp,
            )
        }
        Text("${best.bestSet}", fontWeight = FontWeight.Black, fontSize = 24.sp)
        Text(" $unit", color = ApexColors.TextDim, fontSize = 13.sp)
    }
}
