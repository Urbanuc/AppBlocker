package com.apexform.app.ui.plan

import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.ExerciseType
import com.apexform.app.data.PlanSpec
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.theme.ApexColors

/** Import a plan: paste a share code or pick a file, check the preview, rename it, import a copy. */
@Composable
fun ImportPlanScreen(
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    vm: ImportPlanViewModel = viewModel(factory = ImportPlanViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.previewFile(context, uri)
    }
    val preview = ui.preview

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (preview != null && ui.from == null) vm.backToInput() else onBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Import", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        if (preview == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Paste a share code", fontSize = 28.sp, fontWeight = FontWeight.Black)
                Text(
                    "Codes start with APEX1: and come from Share or export in someone's plan. You see a " +
                        "preview before anything is saved.",
                    color = ApexColors.TextDim,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                OutlinedTextField(
                    value = ui.text,
                    onValueChange = vm::setText,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 220.dp),
                    label = { Text("Share code") },
                    shape = RoundedCornerShape(20.dp),
                    isError = ui.error != null,
                )
                ui.error?.let { Text(it, color = ApexColors.Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(
                        "Paste",
                        onClick = {
                            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                            clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.let { vm.setText(it.toString()) }
                        },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        height = 52.dp,
                    )
                    BigButton(
                        "Pick a file",
                        onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        height = 52.dp,
                    )
                }
            }
            BigButton(
                "Preview",
                onClick = { vm.preview() },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                enabled = ui.text.isNotBlank(),
            )
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (ui.from != null) "${ui.from} sent you a plan" else "Check the plan",
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "It is saved as a new plan of your own. Your other plans and your history stay as they are.",
                    color = ApexColors.TextDim,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                OutlinedTextField(
                    value = ui.name,
                    onValueChange = vm::setName,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Plan name") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                PlanPreview(preview)
                ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Make it my active plan", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text("Today follows it from now on", color = ApexColors.TextDim, fontSize = 13.sp)
                        }
                        Switch(checked = ui.makeActive, onCheckedChange = vm::setMakeActive)
                    }
                }
                Gap(4.dp)
            }
            BigButton(
                "Import plan",
                onClick = { vm.import(onImported) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                enabled = ui.name.isNotBlank(),
            )
        }
    }
}

/** Read-only summary of a plan: its days, schedule and exercises. */
@Composable
fun PlanPreview(spec: PlanSpec) {
    val exercises = spec.days.sumOf { it.exercises.size }
    val perWeek = spec.days.flatMap { it.weekdays }.distinct().size
    Text(
        "${spec.days.size} workout day${if (spec.days.size == 1) "" else "s"} · $perWeek day${if (perWeek == 1) "" else "s"} a week · $exercises exercises",
        color = ApexColors.Accent,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
    )
    if (spec.note.isNotBlank()) Text(spec.note, color = ApexColors.TextDim, fontSize = 14.sp)
    if (spec.days.isEmpty()) {
        ApexCard(Modifier.fillMaxWidth(), padding = 20.dp) {
            Text("This plan is empty", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("It has a name but no workout days yet.", color = ApexColors.TextDim, fontSize = 14.sp)
        }
    }
    spec.days.forEach { day ->
        ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Text(day.name, fontWeight = FontWeight.Black, fontSize = 19.sp)
            Text(
                day.weekdays.sorted().joinToString(", ") { weekdayShort[it - 1] }.ifEmpty { "not scheduled" },
                color = ApexColors.TextDim,
                fontSize = 13.sp,
            )
            Gap(8.dp)
            day.exercises.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, modifier = Modifier.weight(1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        e.targets.joinToString("/") + when (e.type) {
                            ExerciseType.TIMED -> " s"
                            ExerciseType.PER_SIDE -> " per side"
                            ExerciseType.TIMED_PER_SIDE -> " s per side"
                            ExerciseType.REPS -> ""
                        },
                        color = ApexColors.TextDim,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
    if (spec.warmUp.isNotEmpty()) {
        SectionLabel("Warm-up")
        Text(spec.warmUp.joinToString(" · "), color = ApexColors.TextDim, fontSize = 14.sp)
    }
}
