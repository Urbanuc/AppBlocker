package com.apexform.app.ui.settings

import android.Manifest
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import java.time.LocalDate

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var importUri by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(context, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        importUri = uri
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.messageShown()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Settings", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel("Rest timer")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                ToggleRow("Sound", "Beep when a countdown ends", s.sound) { v -> vm.update { it.copy(sound = v) } }
                ToggleRow("Vibration", "Vibrate when a countdown ends", s.vibration) { v -> vm.update { it.copy(vibration = v) } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Default rest", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Used for new exercises", color = ApexColors.TextDim, fontSize = 13.sp)
                    }
                    SmallStep("−") { vm.changeDefaultRest(-15) }
                    Text(
                        "${s.defaultRestSec} s",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    SmallStep("+") { vm.changeDefaultRest(15) }
                }
            }

            SectionLabel("Units")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                ToggleRow("Show weights in lb", "Off = kilograms (kg)", s.useLb) { v -> vm.update { it.copy(useLb = v) } }
            }

            SectionLabel("Reminder")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                ToggleRow("Workout reminder", "A notification on training days only", s.reminderEnabled) { v ->
                    vm.setReminder(context, v)
                    if (v && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (s.reminderEnabled) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Time", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickTime = true }) {
                            Text(
                                "%02d:%02d".format(s.reminderMinutes / 60, s.reminderMinutes % 60),
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                            )
                        }
                    }
                }
            }

            SectionLabel("Friends")
            ApexCard(Modifier.fillMaxWidth(), padding = 8.dp) {
                ToggleRow(
                    "Friends (online)",
                    "Off by default. Shares only username, sessions, total reps and streak with accepted friends.",
                    s.friendsEnabled,
                ) { v -> vm.update { it.copy(friendsEnabled = v) } }
            }

            SectionLabel("Backup")
            ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
                Text(
                    "Plan, history, notes and settings as one JSON file.",
                    color = ApexColors.TextDim,
                    fontSize = 14.sp,
                )
                Gap(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(
                        "Export",
                        onClick = { exportLauncher.launch("apex-form-backup-${LocalDate.now()}.json") },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        height = 52.dp,
                    )
                    BigButton(
                        "Import",
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        height = 52.dp,
                    )
                }
            }
            Gap(12.dp)
        }
    }

    importUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { importUri = null },
            containerColor = ApexColors.Card,
            title = { Text("Restore this backup?") },
            text = { Text("Your current plan and workout history on this phone are replaced by the backup.") },
            confirmButton = {
                TextButton(onClick = { importUri = null; vm.import(context, uri) }) {
                    Text("Replace", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { importUri = null }) { Text("Cancel") } },
        )
    }

    if (pickTime) {
        val state = rememberTimePickerState(
            initialHour = s.reminderMinutes / 60,
            initialMinute = s.reminderMinutes % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { pickTime = false },
            containerColor = ApexColors.Card,
            title = { Text("Remind me at") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    pickTime = false
                    vm.setReminder(context, true, state.hour * 60 + state.minute)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = ApexColors.TextDim, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SmallStep(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = ApexColors.CardHigh, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}
