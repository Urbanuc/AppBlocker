package com.apexform.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.Plan
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.ScreenHeader
import com.apexform.app.ui.theme.ApexColors

/** The Plan tab: every saved plan, one of them active. */
@Composable
fun PlansScreen(
    onOpenPlan: (Long) -> Unit,
    onNewPlan: () -> Unit,
    vm: PlansViewModel = viewModel(factory = PlansViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<Plan?>(null) }
    var deleting by remember { mutableStateOf<Plan?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        ScreenHeader(title = "Plans", subtitle = "Today follows the active plan")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!ui.loading && ui.plans.isEmpty()) {
                ApexCard(Modifier.fillMaxWidth(), padding = 28.dp) {
                    Text("No plans yet", fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Gap(6.dp)
                    Text(
                        "A plan is your week: which workout on which day, and the exercises, sets, reps " +
                            "and rest for each. Build one from scratch or start from a template.",
                        color = ApexColors.TextDim,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
            ui.plans.forEach { summary ->
                PlanCard(
                    summary = summary,
                    onOpen = { onOpenPlan(summary.plan.id) },
                    onSetActive = { vm.setActive(summary.plan) },
                    onRename = { renaming = summary.plan },
                    onDuplicate = { vm.duplicate(summary.plan) },
                    onDelete = { deleting = summary.plan },
                )
            }
            Gap(4.dp)
        }
        BigButton("New plan", onClick = onNewPlan, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }

    renaming?.let { plan ->
        PlanNameDialog(
            title = "Rename plan",
            initialName = plan.name,
            initialNote = plan.note,
            confirm = "Save",
            onDismiss = { renaming = null },
            onConfirm = { name, note ->
                vm.rename(plan, name, note)
                renaming = null
            },
        )
    }
    deleting?.let { plan ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = ApexColors.Card,
            title = { Text("Delete ${plan.name}?") },
            text = {
                Text(
                    "The plan with its workout days and exercises is removed. Workouts you already did " +
                        "stay in your history and charts.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.delete(plan); deleting = null }) { Text("Delete", color = ApexColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PlanCard(
    summary: PlanSummary,
    onOpen: () -> Unit,
    onSetActive: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val plan = summary.plan
    var menu by remember { mutableStateOf(false) }
    ApexCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        border = if (plan.active) BorderStroke(2.dp, ApexColors.Accent) else null,
        padding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(plan.name, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (summary.workouts == 0) {
                        "Empty: add a workout day"
                    } else {
                        "${summary.workouts} workout${if (summary.workouts == 1) "" else "s"} · " +
                            "${summary.daysPerWeek} day${if (summary.daysPerWeek == 1) "" else "s"} a week · " +
                            "${summary.exercises} exercises"
                    },
                    color = ApexColors.TextDim,
                    fontSize = 13.sp,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${plan.name}", tint = ApexColors.TextDim)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                    if (!plan.active) {
                        DropdownMenuItem(text = { Text("Set active") }, onClick = { menu = false; onSetActive() })
                    }
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(
                        text = { Text("Delete", color = ApexColors.Danger) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
        if (plan.note.isNotBlank()) {
            Gap(4.dp)
            Text(plan.note, color = ApexColors.TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Gap(10.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (plan.active) {
                Pill("ACTIVE", highlighted = true)
            } else {
                BigButton("Set active", onClick = onSetActive, primary = false, height = 40.dp)
            }
        }
    }
}

/** Name + optional note, used for "New plan" and "Rename". */
@Composable
fun PlanNameDialog(
    title: String,
    initialName: String,
    initialNote: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, note: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var note by rememberSaveable { mutableStateOf(initialNote) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApexColors.Card,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Plan name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Note (optional)") },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, note) }, enabled = name.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
