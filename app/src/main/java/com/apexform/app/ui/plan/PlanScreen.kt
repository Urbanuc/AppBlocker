package com.apexform.app.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.ALL_MODES
import com.apexform.app.data.Exercise
import com.apexform.app.data.WorkoutDay
import com.apexform.app.data.formatWeight
import com.apexform.app.data.inMode
import com.apexform.app.data.swapOptions
import com.apexform.app.data.targetsLabel
import com.apexform.app.data.weekdayList
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.theme.ApexColors

private val weekdayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onEditExercise: (Long) -> Unit,
    vm: PlanViewModel = viewModel(factory = PlanViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<WorkoutDay?>(null) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Plans", color = ApexColors.TextDim, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (ui.plan?.active == true) {
                Pill("ACTIVE", highlighted = true)
            } else if (ui.plan != null) {
                BigButton("Set active", onClick = vm::setActive, primary = false, height = 40.dp)
            }
        }
        Text(ui.plan?.name.orEmpty(), fontSize = 32.sp, fontWeight = FontWeight.Black)
        if (!ui.plan?.note.isNullOrBlank()) {
            Text(ui.plan?.note.orEmpty(), color = ApexColors.TextDim, fontSize = 14.sp)
        }

        ui.days.forEach { plan ->
            DayHeader(plan.day, onRename = { renaming = plan.day }, onToggleWeekday = { vm.toggleWeekday(plan.day, it) })
            plan.exercises.forEachIndexed { i, ex ->
                ExerciseRow(
                    ex = ex,
                    day = plan.day,
                    useLb = ui.useLb,
                    canMoveUp = i > 0,
                    canMoveDown = i < plan.exercises.lastIndex,
                    onClick = { onEditExercise(ex.id) },
                    onMove = { up -> vm.move(ex, up) },
                )
            }
            BigButton(
                "Add exercise",
                onClick = { vm.addExercise(plan.day.id, onEditExercise) },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                height = 52.dp,
            )
            Gap(8.dp)
        }

        if (ui.plan?.templateKey != null) {
            BigButton(
                "Reset to original",
                onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                danger = true,
                height = 52.dp,
            )
        }
        Gap(12.dp)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = ApexColors.Card,
            title = { Text("Reset plan?") },
            text = { Text("All exercises, targets, rest times and the schedule go back to the original plan. Your workout history is kept.") },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.resetPlan() }) {
                    Text("Reset", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }

    renaming?.let { day ->
        var name by remember(day.id) { mutableStateOf(day.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = ApexColors.Card,
            title = { Text("Rename workout") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, shape = RoundedCornerShape(16.dp))
            },
            confirmButton = { TextButton(onClick = { vm.renameDay(day, name); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DayHeader(day: WorkoutDay, onRename: () -> Unit, onToggleWeekday: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(day.name, fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            IconButton(onClick = onRename) {
                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = ApexColors.TextDim, modifier = Modifier.size(20.dp))
            }
        }
        val active = day.weekdayList()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weekdayLetters.forEachIndexed { i, letter ->
                val on = (i + 1) in active
                Surface(
                    onClick = { onToggleWeekday(i + 1) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (on) ApexColors.Accent else ApexColors.Card,
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(letter, fontWeight = FontWeight.Bold, color = if (on) Color.White else ApexColors.TextDim)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseRow(
    ex: Exercise,
    day: WorkoutDay,
    useLb: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMove: (Boolean) -> Unit,
) {
    ApexCard(Modifier.fillMaxWidth(), onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = listOfNotNull(
                    ex.weightKg?.let { formatWeight(it, useLb) },
                    ex.cue.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (detail.isNotBlank()) {
                    Text(detail, color = ApexColors.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Gap(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(ex.targetsLabel(), highlighted = true)
                    Pill("rest ${ex.restSec} s")
                    if (ex.optional) Pill("optional")
                }
                val options = day.swapOptions()
                if (options.size > 1 && (ex.modes and ALL_MODES) != ALL_MODES) {
                    Gap(6.dp)
                    Pill("only: " + options.filterIndexed { i, _ -> ex.inMode(i) }.joinToString(", ").ifBlank { "never" })
                }
            }
            Column {
                IconButton(onClick = { onMove(true) }, enabled = canMoveUp) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Move up",
                        tint = if (canMoveUp) ApexColors.Text else ApexColors.TextFaint,
                    )
                }
                IconButton(onClick = { onMove(false) }, enabled = canMoveDown) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Move down",
                        tint = if (canMoveDown) ApexColors.Text else ApexColors.TextFaint,
                    )
                }
            }
        }
    }
}
