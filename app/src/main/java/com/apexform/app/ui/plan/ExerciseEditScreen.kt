package com.apexform.app.ui.plan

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
import com.apexform.app.ui.components.ApexCard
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
    val unit = if (d.timed) "s" else "reps"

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
            Field("Cue", d.cue, placeholder = "Short form reminder") { v -> vm.edit { it.copy(cue = v) } }

            SectionLabel("Sets – target $unit for each")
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
                        IconButton(onClick = { vm.removeSet(i) }, enabled = d.targets.size > 1) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove set",
                                tint = if (d.targets.size > 1) ApexColors.TextDim else ApexColors.TextFaint,
                            )
                        }
                    }
                }
            }
            BigButton("Add set", onClick = vm::addSet, modifier = Modifier.fillMaxWidth(), primary = false, height = 48.dp)

            SectionLabel("Rest between sets")
            ApexCard(Modifier.fillMaxWidth(), padding = 10.dp) {
                Stepper(
                    value = "${d.restSec} s",
                    onMinus = { vm.changeRest(-15) },
                    onPlus = { vm.changeRest(15) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Field(
                label = "Weight (${if (d.useLb) "lb" else "kg"}), optional",
                value = d.weightText,
                keyboard = KeyboardType.Decimal,
            ) { v -> vm.edit { it.copy(weightText = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) } }

            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                Toggle("Timed hold", "Targets are seconds, with a countdown", d.timed) { v -> vm.edit { it.copy(timed = v) } }
                Toggle("Per arm", "Reps are done on each side", d.perSide) { v -> vm.edit { it.copy(perSide = v) } }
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
