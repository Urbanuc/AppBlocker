package com.apexform.app.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.apexform.app.data.hasSetWeights
import com.apexform.app.data.inMode
import com.apexform.app.data.swapOptions
import com.apexform.app.data.targetsLabel
import com.apexform.app.data.weekdayList
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.ReorderableColumn
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

private val weekdayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

/** Editor of one workout day: weekdays and the ordered list of exercises. */
@Composable
fun DayScreen(
    onBack: () -> Unit,
    onEditExercise: (Long) -> Unit,
    onAddExercise: (Long) -> Unit,
    vm: DayViewModel = viewModel(factory = DayViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val day = ui.day
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Workout day", color = ApexColors.TextDim, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Day options", tint = ApexColors.TextDim)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(
                        text = { Text("Delete day", color = ApexColors.Danger) },
                        onClick = { menu = false; confirmDelete = true },
                    )
                }
            }
        }
        if (day == null) return@Column

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(day.name, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black)

            SectionLabel("Train on")
            WeekdayChips(day, onToggle = vm::toggleWeekday)

            SectionLabel("Exercises")
            if (ui.exercises.isEmpty()) {
                ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
                    Text("No exercises yet", fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Gap(4.dp)
                    Text(
                        "Pick from the library or create your own. You set sets, reps and rest for each.",
                        color = ApexColors.TextDim,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            } else {
                Text("Drag the handle to reorder, tap to edit.", color = ApexColors.TextFaint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
            }
            ReorderableColumn(
                items = ui.exercises,
                key = { it.id },
                onReorder = vm::reorder,
            ) { ex, dragging, handle ->
                ExerciseRow(ex, day, ui.useLb, dragging, handle, onClick = { onEditExercise(ex.id) })
            }
            Gap(4.dp)
        }

        BigButton(
            "Add exercise",
            onClick = { onAddExercise(day.id) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }

    if (renaming && day != null) {
        TextDialog(
            title = "Rename workout day",
            label = "Name",
            initial = day.name,
            confirm = "Save",
            onDismiss = { renaming = false },
            onConfirm = {
                vm.rename(it)
                renaming = false
            },
        )
    }
    if (confirmDelete && day != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = ApexColors.Card,
            title = { Text("Delete ${day.name}?") },
            text = {
                Text(
                    "The day and its ${ui.exercises.size} exercise${if (ui.exercises.size == 1) "" else "s"} are " +
                        "removed from the plan. Workouts you already did stay in your history.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) {
                    Text("Delete", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WeekdayChips(day: WorkoutDay, onToggle: (Int) -> Unit) {
    val active = day.weekdayList()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        weekdayLetters.forEachIndexed { i, letter ->
            val on = (i + 1) in active
            Surface(
                onClick = { onToggle(i + 1) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics { contentDescription = weekdayNames[i] + if (on) ", on" else ", off" },
                shape = RoundedCornerShape(14.dp),
                color = if (on) ApexColors.Accent else ApexColors.Card,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(letter, fontWeight = FontWeight.Bold, color = if (on) Color.White else ApexColors.TextDim)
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
    dragging: Boolean,
    handle: Modifier,
    onClick: () -> Unit,
) {
    ApexCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        color = if (dragging) ApexColors.CardHigh else ApexColors.Card,
        padding = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = listOfNotNull(
                    if (ex.hasSetWeights()) "weight per set" else ex.weightKg?.let { formatWeight(it, useLb) },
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
                val notes = listOfNotNull(
                    "superset with next".takeIf { ex.supersetWithNext },
                    ("only: " + options.filterIndexed { i, _ -> ex.inMode(i) }.joinToString(", ").ifBlank { "never" })
                        .takeIf { options.size > 1 && (ex.modes and ALL_MODES) != ALL_MODES },
                )
                if (notes.isNotEmpty()) {
                    Gap(6.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { notes.forEach { Pill(it) } }
                }
            }
            Box(
                handle
                    .size(48.dp)
                    .semantics { contentDescription = "Drag ${ex.name} to reorder" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Menu, contentDescription = null, tint = if (dragging) ApexColors.Accent else ApexColors.TextDim)
            }
        }
    }
}
