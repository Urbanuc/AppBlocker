package com.apexform.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.ExerciseType
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.HowToButton
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

@Composable
fun ExerciseEditScreen(
    onBack: () -> Unit,
    vm: ExerciseEditViewModel = viewModel(factory = ExerciseEditViewModel.Factory),
) {
    val d by vm.draft.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var removeSet by rememberSaveable { mutableStateOf<Int?>(null) }
    val unit = if (d.timed) "s" else "reps"
    val weightUnit = if (d.useLb) "lb" else "kg"

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Edit exercise", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete exercise", tint = ApexColors.Danger)
            }
        }

        if (!d.loaded) return@Column

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Field("Name", d.name) { v -> vm.edit { it.copy(name = v) } }
            Field("Tip", d.cue, placeholder = "Short form reminder, shown during the workout") { v -> vm.edit { it.copy(cue = v) } }
            HowToButton(d.name)

            SectionLabel("Type")
            TypeSelector(d.type, onSelect = vm::setType)
            Text(
                when (d.type) {
                    ExerciseType.REPS -> "Count reps for every set."
                    ExerciseType.TIMED -> "Targets are seconds; each set runs its own countdown."
                    ExerciseType.PER_SIDE -> "Targets are reps for each side: count the left, then the right, in the same set."
                    ExerciseType.TIMED_PER_SIDE -> "Targets are seconds for each side: a countdown for the left, then one for the right."
                },
                color = ApexColors.TextDim,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp),
            )

            MaxHelper(d, vm)

            SectionLabel("Sets – target ${if (d.timed) "seconds" else "reps"} for each" + if (d.type.perSide) ", per side" else "")
            d.targets.forEachIndexed { i, target ->
                ApexCard(Modifier.fillMaxWidth(), padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Set ${i + 1}",
                            color = ApexColors.TextDim,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 8.dp).width(56.dp),
                        )
                        Stepper(
                            value = "$target",
                            onMinus = { vm.changeTarget(i, -1) },
                            onPlus = { vm.changeTarget(i, 1) },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { removeSet = i }, enabled = d.targets.size > 1) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove set ${i + 1}",
                                tint = if (d.targets.size > 1) ApexColors.TextDim else ApexColors.TextFaint,
                            )
                        }
                    }
                    if (d.perSetWeights) {
                        OutlinedTextField(
                            value = d.setWeightTexts.getOrElse(i) { "" },
                            onValueChange = { vm.setWeightOfSet(i, it) },
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                            label = { Text("Set ${i + 1} weight ($weightUnit)") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
            }
            BigButton(
                "Add set",
                onClick = vm::addSet,
                modifier = Modifier.fillMaxWidth(),
                enabled = d.targets.size < ExerciseEditViewModel.MAX_SETS,
                primary = false,
                height = 48.dp,
            )

            SectionLabel("Rest between sets")
            ApexCard(Modifier.fillMaxWidth(), padding = 10.dp) {
                Stepper(
                    value = "${d.restSec} s",
                    onMinus = { vm.changeRest(-15) },
                    onPlus = { vm.changeRest(15) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionLabel("Weight")
            if (!d.perSetWeights) {
                Field(
                    label = "Weight ($weightUnit), optional",
                    value = d.weightText,
                    keyboard = KeyboardType.Decimal,
                ) { v -> vm.edit { it.copy(weightText = vm.cleanNumber(v)) } }
            }
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                Toggle("Different weight per set", "Each set gets its own weight field above", d.perSetWeights, vm::setPerSetWeights)
            }

            SectionLabel("Options")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                Toggle("Superset with next exercise", "Alternate sets with the exercise below, rest after both", d.supersetWithNext) { v ->
                    vm.edit { it.copy(supersetWithNext = v) }
                }
                Toggle("Optional", "Can be skipped with one tap", d.optional) { v -> vm.edit { it.copy(optional = v) } }
                Toggle("Estimated *", "Offer to recalibrate after the next session", d.estimated) { v ->
                    vm.edit { it.copy(estimated = v) }
                }
            }

            if (d.swapOptions.size > 1) {
                SectionLabel("Shown in these variants")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.swapOptions.forEachIndexed { i, label ->
                        FilterChip(
                            selected = d.modes and (1 shl i) != 0,
                            onClick = { vm.toggleMode(i) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ApexColors.Accent,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            Field("Note", d.note, placeholder = "Anything to remember for this exercise", singleLine = false) { v ->
                vm.edit { it.copy(note = v) }
            }
            Gap(4.dp)
        }

        BigButton(
            "Save",
            onClick = { vm.save(onBack) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            enabled = d.name.isNotBlank(),
        )
    }

    removeSet?.let { index ->
        AlertDialog(
            onDismissRequest = { removeSet = null },
            containerColor = ApexColors.Card,
            title = { Text("Remove set ${index + 1}?") },
            text = { Text("${d.name} goes from ${d.targets.size} to ${d.targets.size - 1} sets.") },
            confirmButton = {
                TextButton(onClick = { vm.removeSet(index); removeSet = null }) { Text("Remove", color = ApexColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { removeSet = null }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = ApexColors.Card,
            title = { Text("Delete ${d.name}?") },
            text = { Text("It is removed from the plan. Sets you already logged stay in your history.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) {
                    Text("Delete", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** "Test your max": type a tested maximum, get starting targets, accept or keep editing. */
@Composable
private fun MaxHelper(d: ExerciseDraft, vm: ExerciseEditViewModel) {
    if (!d.maxOpen) {
        BigButton("Test your max", onClick = { vm.setMaxOpen(true) }, modifier = Modifier.fillMaxWidth(), primary = false, height = 48.dp)
        return
    }
    val unit = if (d.timed) "s" else "reps"
    ApexCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, ApexColors.AccentDim), padding = 16.dp) {
        Text("Test your max", color = ApexColors.Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Gap(4.dp)
        Text(
            if (d.timed) {
                "Hold as long as you can with good form, once, well rested. Sets then start at 60–75 % of that."
            } else {
                "Do as many clean reps as you can in one set, well rested. Sets then start at 45–60 % of that."
            },
            color = ApexColors.TextDim,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Gap(10.dp)
        OutlinedTextField(
            value = d.maxText,
            onValueChange = vm::setMaxText,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (d.timed) "Longest hold (seconds)" else "Max reps in one set") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        val suggestion = d.maxSuggestion
        if (suggestion.isNotEmpty()) {
            Gap(10.dp)
            Text("Suggested start: ${suggestion.joinToString(" / ")} $unit", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Gap(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Use these", onClick = vm::applyMax, enabled = suggestion.isNotEmpty(), modifier = Modifier.weight(1f), height = 48.dp)
            BigButton("Not now", onClick = { vm.setMaxOpen(false) }, primary = false, modifier = Modifier.weight(1f), height = 48.dp)
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    placeholder: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = keyboard),
    )
}

@Composable
private fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", onMinus)
        Text(value, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 26.sp, fontWeight = FontWeight.Black)
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = ApexColors.CardHigh, modifier = Modifier.size(52.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = ApexColors.TextDim, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
