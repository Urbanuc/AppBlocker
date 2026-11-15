package com.apexform.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexform.app.data.PlanTemplate
import com.apexform.app.data.PlanTemplates
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.theme.ApexColors

private const val WELCOME = 0
private const val CHOOSE = 1
private const val TEMPLATES = 2
private const val OWN = 3

/**
 * First start on a fresh install: a short safety note, then "Build your own plan" or
 * "Start from a template". [onPlanCreated] gets the new plan and whether to open its editor.
 */
@Composable
fun OnboardingScreen(vm: OnboardingViewModel, onPlanCreated: (planId: Long, openEditor: Boolean) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(WELCOME) }
    BackHandler(enabled = page != WELCOME) { page = if (page == CHOOSE) WELCOME else CHOOSE }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        when (page) {
            WELCOME -> Welcome(onContinue = { page = CHOOSE })
            CHOOSE -> Choose(onOwn = { page = OWN }, onTemplate = { page = TEMPLATES }, onSkip = vm::skip)
            TEMPLATES -> Templates(
                onBack = { page = CHOOSE },
                onPick = { template -> vm.startFromTemplate(template) { onPlanCreated(it, false) } },
            )
            else -> Own(onBack = { page = CHOOSE }, onCreate = { name -> vm.buildOwn(name) { onPlanCreated(it, true) } })
        }
    }
}

@Composable
private fun Welcome(onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Gap(28.dp)
            Text("Apex Form", fontSize = 44.sp, fontWeight = FontWeight.Black)
            Text(
                "Your training plan, your numbers. Count reps, time your rest, watch yourself get stronger.",
                color = ApexColors.TextDim,
                fontSize = 17.sp,
                lineHeight = 24.sp,
            )
            Gap(8.dp)
            SafetyNote()
        }
        BigButton("I understand", onClick = onContinue, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}

/** The one-time note every new user sees before anything else. */
@Composable
fun SafetyNote(modifier: Modifier = Modifier) {
    ApexCard(modifier.fillMaxWidth(), border = BorderStroke(1.dp, ApexColors.AccentDim), padding = 20.dp) {
        Text("Before you start", color = ApexColors.Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Gap(6.dp)
        Text(
            "Apex Form gives general fitness guidance. It is not medical advice.",
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        )
        Gap(8.dp)
        listOf(
            "Warm up and stay within what you can do with good form.",
            "Stop if something hurts. Pain is not the same as effort.",
            "With an injury or a health condition, ask a doctor before you train.",
        ).forEach {
            Text("•  $it", color = ApexColors.TextDim, fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun Choose(onOwn: () -> Unit, onTemplate: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Gap(28.dp)
            Text("How do you want to start?", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black)
            Text("You can change everything later.", color = ApexColors.TextDim, fontSize = 15.sp)
            Gap(4.dp)
            ApexCard(Modifier.fillMaxWidth(), onClick = onOwn, padding = 24.dp) {
                Text("Build your own plan", fontWeight = FontWeight.Black, fontSize = 22.sp)
                Gap(4.dp)
                Text(
                    "Choose your training days, pick exercises from the library, set reps and rest.",
                    color = ApexColors.TextDim,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }
            ApexCard(Modifier.fillMaxWidth(), onClick = onTemplate, padding = 24.dp) {
                Text("Start from a template", fontWeight = FontWeight.Black, fontSize = 22.sp)
                Gap(4.dp)
                Text(
                    "Full body, push / pull / legs, upper / lower, calisthenics. Edit it to fit you.",
                    color = ApexColors.TextDim,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }
        }
        TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp)) {
            Text("Skip for now", color = ApexColors.TextDim)
        }
    }
}

@Composable
private fun Templates(onBack: () -> Unit, onPick: (PlanTemplate) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Gap(28.dp)
        Text("Pick a template", fontSize = 32.sp, fontWeight = FontWeight.Black)
        Gap(12.dp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TemplateCards(onPick)
            Gap(4.dp)
        }
        BigButton("Back", onClick = onBack, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), primary = false)
    }
}

/** One card per template; used by onboarding and by "New plan". */
@Composable
fun TemplateCards(onPick: (PlanTemplate) -> Unit) {
    PlanTemplates.all.forEach { template ->
        ApexCard(Modifier.fillMaxWidth(), onClick = { onPick(template) }, padding = 18.dp) {
            Text(template.title, fontWeight = FontWeight.Black, fontSize = 19.sp)
            Text(template.summary, color = ApexColors.TextDim, fontSize = 14.sp, lineHeight = 20.sp)
            if (template.spec.days.isNotEmpty()) {
                Gap(6.dp)
                Text(
                    template.spec.days.joinToString("   ") { "${it.name}: ${it.exercises.size} exercises" },
                    color = ApexColors.TextFaint,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun Own(onBack: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("My plan") }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Gap(28.dp)
            Text("Name your plan", fontSize = 32.sp, fontWeight = FontWeight.Black)
            Text(
                "Next you add workout days (like Push or Legs), fill them with exercises and put them on weekdays.",
                color = ApexColors.TextDim,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Plan name") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BigButton("Back", onClick = onBack, modifier = Modifier.weight(0.4f), primary = false)
            BigButton("Create plan", onClick = { onCreate(name) }, modifier = Modifier.weight(0.6f), enabled = name.isNotBlank())
        }
    }
}
