package com.apexform.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.Exercise
import com.apexform.app.data.WorkoutDay
import com.apexform.app.data.formatWeight
import com.apexform.app.data.hasSetWeights
import com.apexform.app.data.swapOptions
import com.apexform.app.data.targetsLabel
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.ScreenHeader
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    onOpenWorkout: (Long) -> Unit,
    onOpenPlans: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: TodayViewModel = viewModel(factory = TodayViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refreshDate()
        onPauseOrDispose { }
    }

    val day = ui.day
    val active = ui.active
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        ScreenHeader(
            title = when {
                day != null -> day.name
                ui.plan == null || ui.allDays.isEmpty() -> "Today"
                else -> ui.restLabel.substringBefore(" /")
            },
            subtitle = ui.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())) +
                (ui.plan?.let { " · ${it.name}" } ?: ""),
            action = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = ApexColors.TextDim)
                }
            },
        )

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (active != null) {
                ApexCard(Modifier.fillMaxWidth()) {
                    Text("${active.dayName} workout in progress", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Pick up where you left off.", color = ApexColors.TextDim, fontSize = 14.sp)
                    Gap(12.dp)
                    BigButton(
                        "Discard it",
                        onClick = vm::discardActive,
                        primary = false,
                        danger = true,
                        height = 48.dp,
                    )
                }
            }

            when {
                ui.loading -> Unit
                ui.plan == null -> NoPlanCard(onOpenPlans)
                ui.allDays.isEmpty() -> EmptyPlanCard(ui.plan!!.name, onOpenPlans)
                day == null -> RestCard(ui.restLabel, ui.allDays, onPick = { vm.pickDay(it) })
                else -> {
                    if (ui.doneToday != null && active == null) {
                        ApexCard(Modifier.fillMaxWidth(), color = ApexColors.AccentDim) {
                            Text("Done for today", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "${ui.doneToday!!.dayName} is logged. Recover well.",
                                color = ApexColors.TextDim,
                                fontSize = 14.sp,
                            )
                        }
                    }
                    if (!ui.scheduledToday) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill("Not scheduled today")
                            TextButton(onClick = { vm.pickDay(null) }) { Text("Back to today") }
                        }
                    }
                    SwapToggle(day, onSelect = vm::setSwapMode)
                    ui.plan?.note?.takeIf { it.isNotBlank() }?.let { note ->
                        Text(note, color = ApexColors.TextDim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp))
                    }
                    SectionLabel("Exercises")
                    if (ui.exercises.isEmpty()) {
                        ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
                            Text("${day.name} has no exercises yet", fontWeight = FontWeight.Black, fontSize = 20.sp)
                            Gap(4.dp)
                            Text("Add some in the plan editor to start this workout.", color = ApexColors.TextDim, fontSize = 14.sp)
                            Gap(12.dp)
                            BigButton("Edit plan", onClick = onOpenPlans, modifier = Modifier.fillMaxWidth(), primary = false, height = 48.dp)
                        }
                    }
                    ui.exercises.forEachIndexed { i, ex -> ExerciseRow(i + 1, ex, ui.useLb) }
                    if (ui.exercises.any { it.estimated }) {
                        Text(
                            "* estimated – recalibrated after your first session",
                            color = ApexColors.TextFaint,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    val others = ui.allDays.filter { it.id != day.id }
                    if (others.isNotEmpty() && active == null) {
                        SectionLabel("Do another workout instead")
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            others.forEach { other ->
                                BigButton(
                                    other.name,
                                    onClick = { vm.pickDay(other.id) },
                                    modifier = Modifier.weight(1f),
                                    primary = false,
                                    height = 48.dp,
                                )
                            }
                        }
                    }
                    Gap(4.dp)
                }
            }
        }

        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            when {
                active != null -> BigButton(
                    "Resume workout",
                    onClick = { onOpenWorkout(active.id) },
                    modifier = Modifier.fillMaxWidth(),
                )

                day != null -> BigButton(
                    when {
                        ui.doneToday != null -> "Train again"
                        // Long day names ("Day B – Explosiveness + Stability") do not fit on the button.
                        day.name.length <= 18 -> "Start ${day.name}"
                        else -> "Start workout"
                    },
                    onClick = { vm.start(onOpenWorkout) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = ui.exercises.isNotEmpty(),
                    primary = ui.doneToday == null,
                )
            }
        }
    }
}

@Composable
private fun NoPlanCard(onOpenPlans: () -> Unit) {
    ApexCard(Modifier.fillMaxWidth(), padding = 28.dp) {
        Text("No plan yet", fontSize = 30.sp, fontWeight = FontWeight.Black)
        Gap(8.dp)
        Text(
            "Create a plan or pick a template, and today's workout shows up here.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(16.dp)
        BigButton("Go to plans", onClick = onOpenPlans, modifier = Modifier.fillMaxWidth(), height = 56.dp)
    }
}

@Composable
private fun EmptyPlanCard(planName: String, onOpenPlans: () -> Unit) {
    ApexCard(Modifier.fillMaxWidth(), padding = 28.dp) {
        Text("$planName is empty", fontSize = 26.sp, fontWeight = FontWeight.Black, lineHeight = 30.sp)
        Gap(8.dp)
        Text(
            "Add a workout day with a few exercises and put it on the days you want to train.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Gap(16.dp)
        BigButton("Edit plan", onClick = onOpenPlans, modifier = Modifier.fillMaxWidth(), height = 56.dp)
    }
}

@Composable
private fun RestCard(label: String, days: List<WorkoutDay>, onPick: (Long) -> Unit) {
    ApexCard(Modifier.fillMaxWidth(), padding = 28.dp) {
        Text("Rest day", color = ApexColors.Accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Gap(6.dp)
        Text(label, fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 38.sp)
        Gap(8.dp)
        Text(
            "Muscles grow while you recover. Sleep, eat, stretch a little.",
            color = ApexColors.TextDim,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
    }
    if (days.isNotEmpty()) {
        SectionLabel("Train anyway")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            days.forEach { d ->
                BigButton(
                    d.name,
                    onClick = { onPick(d.id) },
                    modifier = Modifier.weight(1f),
                    primary = false,
                    height = 56.dp,
                )
            }
        }
    }
}

@Composable
private fun SwapToggle(day: WorkoutDay, onSelect: (Int) -> Unit) {
    val options = day.swapOptions()
    if (options.size < 2) return
    ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Text("Sunny-day swap", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            when (day.swapMode) {
                1 -> "Pull-ups replace Inverted Rows."
                2 -> "Chin-ups replace Inverted Rows, curls are skipped."
                else -> "Bar outside today? Swap the first exercise."
            },
            color = ApexColors.TextDim,
            fontSize = 13.sp,
        )
        Gap(10.dp)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = day.swapMode == i,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = ApexColors.Accent,
                        activeContentColor = androidx.compose.ui.graphics.Color.White,
                        inactiveContainerColor = ApexColors.Card,
                        inactiveContentColor = ApexColors.TextDim,
                        activeBorderColor = ApexColors.Accent,
                        inactiveBorderColor = ApexColors.Outline,
                    ),
                    icon = {},
                ) {
                    Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ExerciseRow(number: Int, ex: Exercise, useLb: Boolean) {
    ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$number",
                color = ApexColors.Accent,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                modifier = Modifier.padding(end = 14.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    ex.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val detail = listOfNotNull(
                    if (ex.hasSetWeights()) "weight per set" else ex.weightKg?.let { formatWeight(it, useLb) },
                    ex.cue.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (detail.isNotBlank()) {
                    Text(
                        detail,
                        color = ApexColors.TextDim,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Gap(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(ex.targetsLabel(), highlighted = true)
                    Pill("rest ${ex.restSec} s")
                    if (ex.optional) Pill("optional")
                }
            }
        }
    }
}
