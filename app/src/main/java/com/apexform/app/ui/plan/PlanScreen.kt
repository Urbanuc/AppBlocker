package com.apexform.app.ui.plan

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.weekdayList
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

val weekdayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
val weekdayShort = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** One plan: name, weekly schedule and its workout days. */
@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onOpenDay: (Long) -> Unit,
    onShare: (Long) -> Unit,
    vm: PlanViewModel = viewModel(factory = PlanViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val plan = ui.plan
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var editingWarmUp by rememberSaveable { mutableStateOf(false) }
    var editingSafety by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var addingDay by rememberSaveable { mutableStateOf(false) }
    var restLabelFor by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Plans", color = ApexColors.TextDim, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (plan?.active == true) {
                Pill("ACTIVE", highlighted = true)
            } else if (plan != null) {
                BigButton("Set active", onClick = vm::setActive, primary = false, height = 40.dp)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Plan options", tint = ApexColors.TextDim)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Warm-up checklist") }, onClick = { menu = false; editingWarmUp = true })
                    DropdownMenuItem(text = { Text("Safety card") }, onClick = { menu = false; editingSafety = true })
                    DropdownMenuItem(
                        text = { Text("Share or export") },
                        onClick = { menu = false; plan?.let { onShare(it.id) } },
                    )
                    if (plan?.templateKey != null) {
                        DropdownMenuItem(
                            text = { Text("Reset to original", color = ApexColors.Danger) },
                            onClick = { menu = false; confirmReset = true },
                        )
                    }
                }
            }
        }

        if (plan == null) return@Column

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(plan.name, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black)
                if (plan.note.isNotBlank()) Text(plan.note, color = ApexColors.TextDim, fontSize = 14.sp)
            }

            SectionLabel("Workout days")
            if (ui.days.isEmpty()) {
                ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
                    Text("No workout days yet", fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Gap(4.dp)
                    Text(
                        "A workout day is one session, like Push, Legs or Full body. Add one, fill it with " +
                            "exercises, then put it on the weekdays you train.",
                        color = ApexColors.TextDim,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
            ui.days.forEach { dp ->
                ApexCard(Modifier.fillMaxWidth(), onClick = { onOpenDay(dp.day.id) }, padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(dp.day.name, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val on = dp.day.weekdayList().sorted().joinToString(", ") { weekdayShort[it - 1] }
                            Text(
                                "${dp.exercises.size} exercise${if (dp.exercises.size == 1) "" else "s"} · " +
                                    on.ifEmpty { "not scheduled" },
                                color = ApexColors.TextDim,
                                fontSize = 13.sp,
                            )
                            if (dp.exercises.isNotEmpty()) {
                                Gap(4.dp)
                                Text(
                                    dp.exercises.joinToString(" · ") { it.name },
                                    color = ApexColors.TextFaint,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = ApexColors.TextDim)
                    }
                }
            }
            BigButton(
                "Add workout day",
                onClick = { addingDay = true },
                modifier = Modifier.fillMaxWidth(),
                primary = ui.days.isEmpty(),
                height = 52.dp,
            )

            SectionLabel("Week")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                ui.week.forEach { slot ->
                    WeekdayRow(
                        slot = slot,
                        days = ui.days,
                        onAssign = { vm.assign(slot.weekday, it) },
                        onEditRestLabel = { restLabelFor = slot.weekday },
                    )
                }
            }
            Gap(12.dp)
        }
    }

    if (renaming && plan != null) {
        PlanNameDialog(
            title = "Rename plan",
            initialName = plan.name,
            initialNote = plan.note,
            confirm = "Save",
            onDismiss = { renaming = false },
            onConfirm = { name, note ->
                vm.rename(name, note)
                renaming = false
            },
        )
    }
    if (addingDay) {
        TextDialog(
            title = "New workout day",
            label = "Name, e.g. Push, Legs, Full body",
            initial = "",
            confirm = "Add",
            onDismiss = { addingDay = false },
            onConfirm = { name ->
                addingDay = false
                vm.addDay(name, onOpenDay)
            },
        )
    }
    if (editingWarmUp && plan != null) {
        TextDialog(
            title = "Warm-up checklist",
            label = "One item per line. Empty = no warm-up.",
            initial = plan.warmUp,
            confirm = "Save",
            singleLine = false,
            allowEmpty = true,
            hint = "{first} stands for the first exercise of the day.",
            onDismiss = { editingWarmUp = false },
            onConfirm = {
                editingWarmUp = false
                vm.setWarmUp(it)
            },
        )
    }
    if (editingSafety && plan != null) {
        TextDialog(
            title = "Safety card",
            label = "One rule per line. Empty = no card.",
            initial = plan.safetyNote,
            confirm = "Save",
            singleLine = false,
            allowEmpty = true,
            hint = "Shown before every workout of this plan. Saving shows it again even if it was hidden.",
            onDismiss = { editingSafety = false },
            onConfirm = {
                editingSafety = false
                vm.setSafety(it)
            },
        )
    }
    restLabelFor?.let { weekday ->
        TextDialog(
            title = "${weekdayNames[weekday - 1]} rest day",
            label = "Label, e.g. Rest / easy run",
            initial = ui.week.firstOrNull { it.weekday == weekday }?.restLabel?.takeIf { it != "Rest" }.orEmpty(),
            confirm = "Save",
            allowEmpty = true,
            onDismiss = { restLabelFor = null },
            onConfirm = {
                vm.setRestLabel(weekday, it)
                restLabelFor = null
            },
        )
    }
    if (confirmReset && plan != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = ApexColors.Card,
            title = { Text("Reset ${plan.name}?") },
            text = {
                Text(
                    "All workout days, exercises, targets, rest times and the schedule go back to the " +
                        "original. Your changes to this plan are lost. Workout history is kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.resetToOriginal() }) {
                    Text("Reset", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WeekdayRow(slot: WeekdaySlot, days: List<DayPlan>, onAssign: (Long?) -> Unit, onEditRestLabel: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(weekdayNames[slot.weekday - 1], fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Box {
            Surface(
                onClick = { menu = true },
                shape = RoundedCornerShape(14.dp),
                color = if (slot.day != null) ApexColors.AccentDim else ApexColors.CardHigh,
            ) {
                Text(
                    slot.day?.name ?: slot.restLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (slot.day != null) ApexColors.Text else ApexColors.TextDim,
                    maxLines = 1,
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                days.forEach { dp ->
                    DropdownMenuItem(text = { Text(dp.day.name) }, onClick = { menu = false; onAssign(dp.day.id) })
                }
                DropdownMenuItem(text = { Text("Rest day") }, onClick = { menu = false; onAssign(null) })
                if (slot.day == null) {
                    DropdownMenuItem(text = { Text("Rest-day label…") }, onClick = { menu = false; onEditRestLabel() })
                }
            }
        }
    }
}

/** A dialog with one text field. */
@Composable
fun TextDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    singleLine: Boolean = true,
    allowEmpty: Boolean = false,
    hint: String? = null,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApexColors.Card,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(if (singleLine) 60 else 600) },
                    label = { Text(label) },
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else 4,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (hint != null) {
                    Gap(8.dp)
                    Text(hint, color = ApexColors.TextFaint, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = allowEmpty || value.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
