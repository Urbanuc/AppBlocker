package com.lockin.app.ui.session

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.KeyboardOptions
import com.lockin.app.BuildConfig
import com.lockin.app.MainViewModel
import com.lockin.app.lockIn
import com.lockin.app.session.LiveSession
import com.lockin.app.session.Phase
import com.lockin.app.session.SessionService
import com.lockin.app.ui.common.GoldButton
import com.lockin.app.ui.common.GoldChip
import com.lockin.app.ui.common.SectionLabel
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.findActivity
import com.lockin.app.ui.common.openAppSettings
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface1
import com.lockin.app.ui.theme.Surface2
import com.lockin.app.ui.theme.Surface3

/** The whole Session tab: setup -> countdown/recording -> saving -> summary, driven by [LiveSession]. */
@Composable
fun SessionScreen(vm: MainViewModel) {
    val live by LiveSession.state.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    when (live.phase) {
        Phase.IDLE -> SetupContent(vm, live.error)
        Phase.COUNTDOWN, Phase.RECORDING, Phase.PAUSED -> ActiveSession(live, categories)
        Phase.SAVING -> SavingContent()
        Phase.FINISHED -> SummaryContent(vm, live, categories)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupContent(vm: MainViewModel, error: String?) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val prefs = context.lockIn.prefs
    val categories by vm.categories.collectAsStateWithLifecycle()

    var selected by rememberSaveable { mutableStateOf(prefs.lastCategory) }
    var goalMin by rememberSaveable { mutableIntStateOf(prefs.lastGoalMin) }
    var front by rememberSaveable { mutableStateOf(prefs.lastFront) }
    var showAdd by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    // Re-check permissions every time we come back from a system dialog / settings screen.
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val cameraOk = remember(tick) { hasCameraPermission(context) }
    val notificationsOk = remember(tick) { hasNotificationPermission(context) }
    val batteryOk = remember(tick) { isIgnoringBatteryOptimizations(context) }

    val category = selected?.takeIf { s -> categories.any { it.name == s } } ?: categories.firstOrNull()?.name

    val begin: () -> Unit = {
        if (category != null) {
            prefs.lastCategory = category
            prefs.lastGoalMin = goalMin
            prefs.lastFront = front
            SessionService.start(context, category, goalMin * 60_000L, front)
        }
    }

    val startPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
        if (hasCameraPermission(context)) begin()
        else if (activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)) {
            context.openAppSettings() // "don't ask again" - only Settings can fix it now
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (!granted && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)) {
            context.openAppSettings()
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (!granted && Build.VERSION.SDK_INT >= 33 && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            context.openAppSettings()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("LockIn", style = MaterialTheme.typography.displaySmall, color = Bone)
            Text(
                "Film yourself working. Feel watched. Stay on task.",
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel("Category")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach { c ->
                    GoldChip(
                        label = c.name,
                        selected = c.name == category,
                        dotColor = Color(c.color),
                        onLongClick = { deleteTarget = c.name },
                        onClick = { selected = c.name },
                    )
                }
                GoldChip(label = "+ New", selected = false, onClick = { showAdd = true })
            }
            Text("Long-press a category to delete it.", style = MaterialTheme.typography.bodySmall, color = Mist)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionLabel("Goal (optional)")
            Text(
                text = if (goalMin == 0) "No goal" else formatGoal(goalMin),
                style = MaterialTheme.typography.headlineMedium,
                color = if (goalMin == 0) Mist else GoldBright,
            )
            Slider(
                value = goalMin.toFloat(),
                onValueChange = { goalMin = (it / 5f).toInt() * 5 },
                valueRange = 0f..240f,
                steps = 47,
                colors = SliderDefaults.colors(
                    thumbColor = Gold,
                    activeTrackColor = Gold,
                    inactiveTrackColor = Surface3,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel("Camera")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldChip(label = "Back", selected = !front, onClick = { front = false })
                GoldChip(label = "Front", selected = front, onClick = { front = true })
            }
        }

        if (!cameraOk || !notificationsOk || !batteryOk) {
            PermissionCard(
                cameraOk = cameraOk,
                notificationsOk = notificationsOk,
                batteryOk = batteryOk,
                onCamera = { cameraPermission.launch(Manifest.permission.CAMERA) },
                onNotifications = {
                    if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                onBattery = { requestIgnoreBatteryOptimizations(context) },
            )
        }

        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodyMedium, color = Danger)
        }

        GoldButton(
            text = "Start session",
            modifier = Modifier.fillMaxWidth(),
            enabled = category != null,
        ) {
            if (cameraOk) {
                begin()
            } else {
                val wanted = buildList {
                    add(Manifest.permission.CAMERA)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                startPermissions.launch(wanted.toTypedArray())
            }
        }
        Text(
            "LockIn · build ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = Mist,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = Surface2,
            titleContentColor = Bone,
            title = { Text("New category", style = MaterialTheme.typography.headlineSmall) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    placeholder = { Text("e.g. Physics") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = fieldColors(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        vm.addCategory(name)
                        selected = name.trim()
                        showAdd = false
                    },
                ) { Text("Add", color = if (name.isNotBlank()) Gold else Mist) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel", color = Mist) } },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Delete \"$target\"?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Sessions already recorded under it are kept.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteCategory(target); deleteTarget = null }) {
                    Text("Delete", color = Danger)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = Mist) } },
        )
    }
}

private fun formatGoal(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Bone,
    unfocusedTextColor = Bone,
    focusedBorderColor = Gold,
    unfocusedBorderColor = Hairline,
    cursorColor = Gold,
    focusedPlaceholderColor = Mist,
    unfocusedPlaceholderColor = Mist,
)

@Composable
private fun PermissionCard(
    cameraOk: Boolean,
    notificationsOk: Boolean,
    batteryOk: Boolean,
    onCamera: () -> Unit,
    onNotifications: () -> Unit,
    onBattery: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionLabel("Before you start")
        PermissionRow("Camera", "Needed to film the timelapse.", cameraOk, onCamera)
        PermissionRow(
            "Notifications",
            "Shows the recording and lets you pause or finish from the shade.",
            notificationsOk,
            onNotifications,
        )
        PermissionRow(
            "Run in background",
            "Allow unrestricted battery use so Samsung doesn't stop long recordings.",
            batteryOk,
            onBattery,
        )
    }
}

@Composable
private fun PermissionRow(title: String, description: String, granted: Boolean, onAllow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Bone)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Mist)
        }
        Spacer(Modifier.size(12.dp))
        if (granted) {
            Icon(Icons.Rounded.Check, contentDescription = "Allowed", tint = Gold)
        } else {
            TextButton(onClick = onAllow) { Text("Allow", color = Gold) }
        }
    }
}

@Composable
private fun SavingContent() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            CircularProgressIndicator(color = Gold, strokeWidth = 2.dp)
            Text("Saving your session…", style = MaterialTheme.typography.titleLarge, color = Bone)
        }
    }
}
