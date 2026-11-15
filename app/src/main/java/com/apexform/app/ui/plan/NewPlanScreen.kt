package com.apexform.app.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.SectionLabel
import com.apexform.app.ui.onboarding.TemplateCards
import com.apexform.app.ui.theme.ApexColors

/** "New plan": build your own, start from a template, or import one. */
@Composable
fun NewPlanScreen(
    onBack: () -> Unit,
    onCreated: (Long) -> Unit,
    onImport: () -> Unit,
    vm: PlansViewModel = viewModel(factory = PlansViewModel.Factory),
) {
    var naming by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Plans", color = ApexColors.TextDim, fontWeight = FontWeight.SemiBold)
        }
        Text("New plan", fontSize = 32.sp, fontWeight = FontWeight.Black)
        Gap(12.dp)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ApexCard(Modifier.fillMaxWidth(), onClick = { naming = true }) {
                Text("Build your own", fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text(
                    "Start empty: add workout days, pick exercises, set reps and rest.",
                    color = ApexColors.TextDim,
                    fontSize = 14.sp,
                )
            }
            ApexCard(Modifier.fillMaxWidth(), onClick = onImport) {
                Text("Import a plan", fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text(
                    "Paste a share code or pick a plan file someone sent you.",
                    color = ApexColors.TextDim,
                    fontSize = 14.sp,
                )
            }
            SectionLabel("Templates")
            TemplateCards(onPick = { template -> vm.createFromTemplate(template, onCreated) })
            Gap(8.dp)
        }
    }

    if (naming) {
        PlanNameDialog(
            title = "Name your plan",
            initialName = "My plan",
            initialNote = "",
            confirm = "Create",
            onDismiss = { naming = false },
            onConfirm = { name, note ->
                naming = false
                vm.create(name) { id ->
                    if (note.isNotBlank()) vm.setNote(id, name, note)
                    onCreated(id)
                }
            },
        )
    }
}
