package com.apexform.app.ui.workout

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.offset
import com.apexform.app.data.resultLabel
import com.apexform.app.ui.components.HowToButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexform.app.data.formatWeight
import com.apexform.app.data.weightFor
import com.apexform.app.domain.Stats
import com.apexform.app.timer.TimerKind
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.BigButton
import com.apexform.app.ui.components.CountdownRing
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.StatBlock
import com.apexform.app.ui.components.SuggestionCard
import com.apexform.app.ui.theme.ApexColors
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(
    onExit: () -> Unit,
    vm: WorkoutViewModel = viewModel(factory = WorkoutViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showLeave by rememberSaveable { mutableStateOf(false) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<StepUi?>(null) }

    KeepScreenOn()
    AskForNotifications(ui.askNotifications, vm::notificationsAsked)

    if (ui.phase == Phase.GONE) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    BackHandler { if (ui.phase == Phase.SUMMARY) onExit() else showLeave = true }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar(
            ui = ui,
            onClose = { if (ui.phase == Phase.SUMMARY) onExit() else showLeave = true },
            onNotes = { showNotes = true },
            onSkipExercise = vm::skipExercise,
            onEditTarget = { editTarget = ui.step },
            onFinishNow = vm::finishNow,
        )
        AnimatedContent(
            targetState = ui.phase,
            modifier = Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
            label = "phase",
        ) { phase ->
            when (phase) {
                Phase.SAFETY -> SafetyView(ui, onContinue = vm::acknowledgeSafety)
                Phase.WARMUP -> WarmUp(ui, onStart = vm::completeWarmup)
                Phase.SET -> SetView(ui, vm, onEditTarget = { editTarget = it })
                Phase.HOLD -> HoldView(ui, onStop = vm::stopHold)
                Phase.REST -> RestView(ui, vm)
                Phase.SUMMARY -> SummaryView(ui, vm, onDone = onExit)
                Phase.LOADING, Phase.GONE -> Box(Modifier.fillMaxSize())
            }
        }
    }

    if (showLeave) {
        LeaveDialog(
            onDismiss = { showLeave = false },
            onPause = { showLeave = false; onExit() },
            onFinish = { showLeave = false; vm.finishNow() },
            onDiscard = { showLeave = false; vm.discard() },
        )
    }
    if (showNotes) {
        NotesSheet(ui, onDismiss = { showNotes = false }, onSave = vm::saveNotes)
    }
    editTarget?.let { step ->
        TargetDialog(
            step = step,
            onDismiss = { editTarget = null },
            onSave = { vm.setTarget(step, it); editTarget = null },
        )
    }
}

// ---- Top bar -------------------------------------------------------------------------------

@Composable
private fun TopBar(
    ui: WorkoutUi,
    onClose: () -> Unit,
    onNotes: () -> Unit,
    onSkipExercise: () -> Unit,
    onEditTarget: () -> Unit,
    onFinishNow: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val session = ui.session
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = "Leave workout", tint = ApexColors.TextDim)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                session?.dayName.orEmpty(),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (session != null && session.finishedAt == null) {
                val now by produceState(System.currentTimeMillis()) {
                    while (true) {
                        value = System.currentTimeMillis()
                        delay(1000)
                    }
                }
                Text(Stats.formatDuration(now - session.startedAt), color = ApexColors.TextDim, fontSize = 13.sp)
            }
        }
        if (ui.phase == Phase.SUMMARY || ui.phase == Phase.WARMUP || ui.phase == Phase.SAFETY) {
            Spacer(Modifier.width(96.dp))
        } else {
            IconButton(onClick = onNotes) {
                Icon(Icons.Rounded.Edit, contentDescription = "Notes", tint = ApexColors.TextDim)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = ApexColors.TextDim)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = ApexColors.CardHigh) {
                    DropdownMenuItem(
                        text = { Text("Edit this set's target") },
                        onClick = { menu = false; onEditTarget() },
                    )
                    DropdownMenuItem(
                        text = { Text("Skip rest of this exercise") },
                        onClick = { menu = false; onSkipExercise() },
                    )
                    DropdownMenuItem(
                        text = { Text("Finish workout now") },
                        onClick = { menu = false; onFinishNow() },
                    )
                }
            }
        }
    }
}

// ---- Safety card ---------------------------------------------------------------------------

@Composable
private fun SafetyView(ui: WorkoutUi, onContinue: (hideForGood: Boolean) -> Unit) {
    var hide by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Gap(8.dp)
            Text("Train safe", fontSize = 34.sp, fontWeight = FontWeight.Black)
            ApexCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, ApexColors.AccentDim), padding = 20.dp) {
                ui.safety.forEachIndexed { i, rule ->
                    if (i > 0) Gap(12.dp)
                    Row {
                        Text("${i + 1}", color = ApexColors.Accent, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.width(28.dp))
                        Text(rule, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Surface(
                onClick = { hide = !hide },
                shape = RoundedCornerShape(20.dp),
                color = ApexColors.Card,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hide, onCheckedChange = { hide = it })
                    Text("Don't show again for this plan", fontSize = 15.sp)
                }
            }
        }
        BigButton("Got it", onClick = { onContinue(hide) }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}

// ---- Warm-up -------------------------------------------------------------------------------

@Composable
private fun WarmUp(ui: WorkoutUi, onStart: () -> Unit) {
    val items = ui.warmUp
    var checked by rememberSaveable { mutableStateOf(setOf<Int>()) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Gap(8.dp)
            Text("Warm-up", fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text("Tick them off, then go.", color = ApexColors.TextDim, fontSize = 15.sp)
            Gap(6.dp)
            items.forEachIndexed { i, label ->
                val on = i in checked
                ApexCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { checked = if (on) checked - i else checked + i },
                    color = if (on) ApexColors.AccentDim else ApexColors.Card,
                    padding = 18.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = if (on) ApexColors.Accent else Color.Transparent,
                            border = if (on) null else BorderStroke(2.dp, ApexColors.Outline),
                            modifier = Modifier.size(28.dp),
                        ) {
                            if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.padding(4.dp))
                        }
                        Gap(14.dp)
                        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        BigButton(
            if (checked.size == items.size) "Start first set" else "Skip warm-up",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            primary = checked.size == items.size,
        )
    }
}

// ---- A set ---------------------------------------------------------------------------------

@Composable
private fun SetView(ui: WorkoutUi, vm: WorkoutViewModel, onEditTarget: (StepUi) -> Unit) {
    val step = ui.step
    if (step == null) {
        // The plan was changed underneath this workout (day or exercises deleted).
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                ApexCard(Modifier.fillMaxWidth(), padding = 24.dp) {
                    Text("Nothing left to do", fontWeight = FontWeight.Black, fontSize = 24.sp)
                    Gap(6.dp)
                    Text(
                        "This workout's exercises are no longer in the plan. Finish to keep what you logged.",
                        color = ApexColors.TextDim,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
            BigButton("Finish workout", onClick = vm::finishNow, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        }
        return
    }
    val ex = step.exercise
    val sets = ui.setsOfExercise
    val unit = if (ex.timed) "s" else "reps"
    // A new timed set runs its own countdowns, so it has no side to pick; everything else per side is counted left, then right.
    val countingSide = ui.side?.takeIf { !(ex.timed && step.log == null) }

    Column(Modifier.fillMaxSize()) {
        // Swipe right = previous set (to fix it), swipe left = forward again.
        var drag by remember { mutableFloatStateOf(0f) }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (drag > 120f) vm.previous() else if (drag < -120f) vm.next()
                        },
                    ) { _, dx -> drag += dx }
                }
                .verticalScroll(rememberScrollState()),
        ) {
            Gap(4.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Exercise ${ui.exerciseNumber} of ${ui.exerciseCount}")
                if (ex.optional) Pill("optional")
                if (ex.estimated) Pill("estimate*", highlighted = true)
            }
            Gap(10.dp)
            Text(ex.name, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black)
            val detail = listOfNotNull(
                ex.weightFor(step.setIndex)?.let { formatWeight(it, ui.useLb) },
                "each side: left, then right".takeIf { ex.perSide },
            ).joinToString(" · ")
            if (detail.isNotBlank()) {
                Gap(4.dp)
                Text(detail, color = ApexColors.TextDim, fontSize = 16.sp, lineHeight = 22.sp)
            }
            TipAndHowTo(ex.name, ex.cue)
            if (step.supersetWith != null) {
                Gap(4.dp)
                Text("Superset with ${step.supersetWith}", color = ApexColors.TextDim, fontSize = 14.sp)
            }
            if (ex.estimated && step.setIndex == 0 && step.log == null) {
                Gap(4.dp)
                Text("Stop set 1 with about 2 reps left.", color = ApexColors.Accent, fontSize = 14.sp)
            }
            if (ex.note.isNotBlank()) {
                Gap(6.dp)
                Text("Note: ${ex.note}", color = ApexColors.TextDim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Gap(18.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::previous, enabled = ui.viewIdx > 0) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous set",
                        tint = if (ui.viewIdx > 0) ApexColors.Text else ApexColors.TextFaint,
                    )
                }
                Text(
                    "Set ${step.setIndex + 1} of ${sets.size}",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = ApexColors.Accent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = vm::next, enabled = ui.editingPast) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next set",
                        tint = if (ui.editingPast) ApexColors.Text else ApexColors.TextFaint,
                    )
                }
            }
            Gap(8.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sets.forEach { (index, s) ->
                    SetChip(
                        step = s,
                        selected = index == ui.viewIdx,
                        enabled = index <= ui.nextIdx,
                        onClick = { vm.show(index) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Counter
        ApexCard(Modifier.fillMaxWidth(), padding = 12.dp) {
            if (countingSide != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    Pill("LEFT", highlighted = countingSide == Side.LEFT)
                    Pill("RIGHT", highlighted = countingSide == Side.RIGHT)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton("−", onClick = { vm.changeReps(-1) })
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${ui.reps}",
                        fontSize = 88.sp,
                        lineHeight = 92.sp,
                        fontWeight = FontWeight.Black,
                        color = if (ui.reps >= step.target) ApexColors.Text else ApexColors.TextDim,
                    )
                    TextButton(onClick = { onEditTarget(step) }) {
                        Text(
                            "target ${step.target} $unit" + if (ex.perSide) " per side" else "",
                            color = ApexColors.Accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (countingSide == Side.RIGHT && ui.leftValue != null) {
                        TextButton(onClick = vm::backToLeft) {
                            Text("Left: ${ui.leftValue} $unit · change", color = ApexColors.TextDim)
                        }
                    }
                }
                RoundButton("+", onClick = { vm.changeReps(1) })
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                ui.editingPast -> {
                    BigButton("Back", onClick = { vm.show(ui.nextIdx) }, modifier = Modifier.weight(0.4f), primary = false)
                    BigButton(
                        if (countingSide == Side.LEFT) "Next: right side" else "Save fix",
                        onClick = vm::done,
                        modifier = Modifier.weight(0.6f),
                    )
                }

                else -> {
                    if (ex.optional && ui.canSkipExercise) {
                        BigButton("Skip", onClick = vm::skipExercise, modifier = Modifier.weight(0.35f), primary = false)
                    }
                    BigButton(
                        when {
                            ex.timed && ex.perSide -> "Start ${ui.reps} s · left, right"
                            ex.timed -> "Start ${ui.reps} s hold"
                            countingSide == Side.LEFT -> "Left done"
                            countingSide == Side.RIGHT -> "Right done"
                            else -> "Done"
                        },
                        onClick = vm::done,
                        modifier = Modifier.weight(0.65f),
                        enabled = !ex.timed || ui.reps > 0,
                        height = 76.dp,
                    )
                }
            }
        }
    }
}

/** The exercise's tip and a "How to" link to form videos. */
@Composable
private fun TipAndHowTo(name: String, tip: String) {
    if (tip.isNotBlank()) {
        Gap(8.dp)
        Row {
            Text("Tip  ", color = ApexColors.Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp)
            Text(tip, color = ApexColors.Text, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
    HowToButton(name, Modifier.offset(x = (-12).dp))
}

@Composable
private fun SetChip(step: StepUi, selected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val log = step.log
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (log != null) ApexColors.AccentDim else ApexColors.Card,
        border = if (selected) BorderStroke(2.dp, ApexColors.Accent) else null,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val sides = log?.let { l -> l.leftActual?.let { left -> l.rightActual?.let { right -> "$left·$right" } } }
            Text(
                sides ?: "${log?.actual ?: step.target}",
                fontWeight = FontWeight.Black,
                fontSize = if (sides != null) 17.sp else 20.sp,
                color = if (log != null || selected) ApexColors.Text else ApexColors.TextDim,
            )
            Text(
                if (log != null) "done" else "target",
                fontSize = 10.sp,
                color = if (log != null) ApexColors.Accent else ApexColors.TextFaint,
            )
        }
    }
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = ApexColors.CardHigh, modifier = Modifier.size(76.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = ApexColors.Text)
        }
    }
}

// ---- Timed hold ----------------------------------------------------------------------------

@Composable
private fun HoldView(ui: WorkoutUi, onStop: () -> Unit) {
    val timer = ui.timer
    val prep = timer?.kind == TimerKind.PREP
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(8.dp)
        Text(
            ui.steps.getOrNull(ui.nextIdx)?.exercise?.name.orEmpty(),
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        val hold = ui.steps.getOrNull(ui.nextIdx)?.exercise
        val sideLabel = if (hold?.perSide == true) ui.side?.label?.lowercase() else null
        Text(
            when {
                prep && sideLabel == "right" -> "Switch to the right side"
                prep -> "Get into position" + (sideLabel?.let { " · $it side" } ?: "")
                else -> "Hold" + (sideLabel?.let { " · $it side" } ?: "")
            },
            color = ApexColors.Accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        if (hold != null && hold.cue.isNotBlank()) {
            Text(
                hold.cue,
                color = ApexColors.TextDim,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, start = 8.dp, end = 8.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            if (timer != null) {
                CountdownRing(timer, dimmed = prep) { remaining ->
                    Text("${(remaining + 999) / 1000}", fontSize = 104.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        BigButton(
            if (prep) "Cancel" else "Stop and log",
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            primary = false,
        )
    }
}

// ---- Rest ----------------------------------------------------------------------------------

@Composable
private fun RestView(ui: WorkoutUi, vm: WorkoutViewModel) {
    val timer = ui.timer
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Gap(4.dp)
            Text("Rest", color = ApexColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                if (timer != null) {
                    CountdownRing(timer) { remaining ->
                        val sec = (remaining + 999) / 1000
                        Text("%d:%02d".format(sec / 60, sec % 60), fontSize = 84.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Text("NEXT", color = ApexColors.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(
                timer?.label.orEmpty(),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
            val last = ui.steps.getOrNull(ui.nextIdx - 1)
            if (last?.log != null) {
                TextButton(onClick = { vm.show(ui.nextIdx - 1) }) {
                    Text(
                        "Logged ${last.log.resultLabel()} ${if (last.exercise.timed) "s" else "reps"} · tap to fix",
                        color = ApexColors.TextDim,
                    )
                }
            }
            ui.lowerSuggestion?.let { s ->
                Gap(4.dp)
                SuggestionCard(s, onApply = { vm.applySuggestion(s, it) }, onDismiss = { vm.dismissSuggestion(s) })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BigButton("−15 s", onClick = { vm.adjustRest(-15) }, modifier = Modifier.weight(1f), primary = false)
            BigButton("Skip", onClick = vm::skipRest, modifier = Modifier.weight(1.2f))
            BigButton("+15 s", onClick = { vm.adjustRest(15) }, modifier = Modifier.weight(1f), primary = false)
        }
    }
}

// ---- Summary -------------------------------------------------------------------------------

@Composable
private fun SummaryView(ui: WorkoutUi, vm: WorkoutViewModel, onDone: () -> Unit) {
    val summary = ui.summary ?: return
    val session = ui.session ?: return
    var note by rememberSaveable(session.id) { mutableStateOf(session.note) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Gap(4.dp)
            Text("${session.dayName} done", fontSize = 36.sp, fontWeight = FontWeight.Black)
            Text("Nice work. Here is what you did.", color = ApexColors.TextDim, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("${summary.sets}", "sets", Modifier.weight(1f))
                StatBlock("${summary.reps}", "reps", Modifier.weight(1f), accent = true)
                StatBlock(Stats.formatDuration(summary.durationMs), "duration", Modifier.weight(1.2f))
            }
            if (summary.holdSec > 0) {
                Text("Plus ${summary.holdSec} s of timed holds.", color = ApexColors.TextDim, fontSize = 13.sp)
            }
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    vm.saveNotes(it, null, "")
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Session note") },
                placeholder = { Text("e.g. neck felt tight") },
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 2,
            )
            summary.suggestions.forEach { s ->
                SuggestionCard(s, onApply = { vm.applySuggestion(s, it) }, onDismiss = { vm.dismissSuggestion(s) })
            }
        }
        BigButton("Done", onClick = onDone, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}

// ---- Dialogs and sheets --------------------------------------------------------------------

@Composable
private fun LeaveDialog(onDismiss: () -> Unit, onPause: () -> Unit, onFinish: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApexColors.Card,
        title = { Text("Leave workout?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Pause, come back later", onClick = onPause, modifier = Modifier.fillMaxWidth(), primary = false, height = 52.dp)
                BigButton("Finish now", onClick = onFinish, modifier = Modifier.fillMaxWidth(), primary = false, height = 52.dp)
                BigButton("Discard workout", onClick = onDiscard, modifier = Modifier.fillMaxWidth(), primary = false, danger = true, height = 52.dp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Keep going") } },
    )
}

@Composable
private fun NotesSheet(ui: WorkoutUi, onDismiss: () -> Unit, onSave: (String, Long?, String) -> Unit) {
    val ex = (ui.step ?: ui.steps.getOrNull(ui.nextIdx))?.exercise
    var sessionNote by rememberSaveable { mutableStateOf(ui.session?.note.orEmpty()) }
    var exerciseNote by rememberSaveable(ex?.id) { mutableStateOf(ex?.note.orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ApexColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Notes", fontSize = 22.sp, fontWeight = FontWeight.Black)
            OutlinedTextField(
                value = sessionNote,
                onValueChange = { sessionNote = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("This session") },
                placeholder = { Text("e.g. neck felt tight") },
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (ex != null) {
                OutlinedTextField(
                    value = exerciseNote,
                    onValueChange = { exerciseNote = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(ex.name) },
                    placeholder = { Text("Stays with the exercise") },
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            BigButton(
                "Save",
                onClick = {
                    onSave(sessionNote, ex?.id, exerciseNote)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                height = 56.dp,
            )
        }
    }
}

@Composable
private fun TargetDialog(step: StepUi, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var value by remember { mutableIntStateOf(step.target) }
    val by = if (step.exercise.timed) 5 else 1
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ApexColors.Card,
        title = { Text("Target for set ${step.setIndex + 1}") },
        text = {
            Column {
                Text(step.exercise.name, color = ApexColors.TextDim)
                Gap(12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundButton("−", onClick = { value = (value - by).coerceAtLeast(1) })
                    Text(
                        "$value",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                    )
                    RoundButton("+", onClick = { value = (value + by).coerceAtMost(999) })
                }
                Gap(8.dp)
                Text("Changes the plan from now on.", color = ApexColors.TextFaint, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- Side effects --------------------------------------------------------------------------

@Composable
private fun KeepScreenOn() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** Asks once for the notification permission, needed for the countdown notification on Android 13+. */
@Composable
private fun AskForNotifications(shouldAsk: Boolean, onAsked: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(shouldAsk) {
        if (shouldAsk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            onAsked()
            if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
