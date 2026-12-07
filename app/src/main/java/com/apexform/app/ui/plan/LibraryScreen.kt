package com.apexform.app.ui.plan

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.ExerciseType
import com.apexform.app.data.LibraryExercise
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.theme.ApexColors

/** Pick an exercise from the library for a day, or create your own. */
@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onAdded: (Long) -> Unit,
    vm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LibraryExercise?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Add exercise", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        if (creating) {
            CustomExerciseForm(
                initialName = ui.query,
                onCancel = { creating = false },
                onCreate = { name, cue, type, save -> vm.createCustom(name, cue, type, save, onAdded) },
            )
            return@Column
        }

        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search ${ui.total} exercises") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            trailingIcon = {
                if (ui.query.isNotEmpty()) {
                    IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = ApexColors.TextDim)
                    }
                }
            },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (listOf<String?>(null) + ui.categories).forEach { category ->
                FilterChip(
                    selected = ui.category == category,
                    onClick = { vm.setCategory(category) },
                    label = { Text(category ?: "All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ApexColors.Accent,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ui.results.isEmpty()) {
                item {
                    ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
                        Text("Nothing found", fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Gap(4.dp)
                        Text(
                            "No exercise matches \"${ui.query}\". Create it as your own exercise.",
                            color = ApexColors.TextDim,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            items(ui.results, key = { (if (it.custom != null) "mine-" else "lib-") + it.name }) { entry ->
                ApexCard(Modifier.fillMaxWidth(), onClick = { vm.add(entry, onAdded) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (entry.cue.isNotBlank()) {
                                Text(entry.cue, color = ApexColors.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Gap(6.dp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill(entry.category, highlighted = entry.custom != null)
                                if (entry.equipment.isNotBlank()) Pill(entry.equipment)
                                if (entry.type != ExerciseType.REPS) Pill(entry.type.label)
                            }
                        }
                        if (entry.custom != null) {
                            IconButton(onClick = { deleting = entry }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove ${entry.name} from library", tint = ApexColors.TextDim)
                            }
                        }
                    }
                }
            }
            item { Gap(4.dp) }
        }

        BigButton(
            "Create custom exercise",
            onClick = { creating = true },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            primary = ui.results.isEmpty(),
        )
    }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = ApexColors.Card,
            title = { Text("Remove ${entry.name}?") },
            text = { Text("It is removed from your library. Plans that already use it keep it.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteCustom(entry); deleting = null }) { Text("Remove", color = ApexColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CustomExerciseForm(
    initialName: String,
    onCancel: () -> Unit,
    onCreate: (name: String, cue: String, type: ExerciseType, saveToLibrary: Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var cue by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(ExerciseType.REPS) }
    var save by rememberSaveable { mutableStateOf(true) }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Custom exercise", fontSize = 28.sp, fontWeight = FontWeight.Black)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value = cue,
                onValueChange = { cue = it.take(200) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tip (optional)") },
                placeholder = { Text("Short form reminder") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            TypeSelector(type, onSelect = { type = it })
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Keep in my library", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("So you can add it to other days and plans", color = ApexColors.TextDim, fontSize = 13.sp)
                    }
                    Switch(checked = save, onCheckedChange = { save = it })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("Back", onClick = onCancel, modifier = Modifier.weight(0.4f), primary = false)
            BigButton(
                "Add to day",
                onClick = { onCreate(name, cue, type, save) },
                modifier = Modifier.weight(0.6f),
                enabled = name.isNotBlank(),
            )
        }
    }
}

/** The exercise types as big chips, two per row so the labels fit at phone width. */
@Composable
fun TypeSelector(selected: ExerciseType, onSelect: (ExerciseType) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        ExerciseType.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { type ->
                    FilterChip(
                        selected = selected == type,
                        onClick = { onSelect(type) },
                        label = { Text(type.label, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ApexColors.Accent,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
        }
    }
}
