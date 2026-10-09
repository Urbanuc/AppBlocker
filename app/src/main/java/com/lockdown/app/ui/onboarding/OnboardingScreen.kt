package com.lockdown.app.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.theme.LockdownColors
import com.lockdown.app.util.PermissionStatus
import com.lockdown.app.util.Perms
import com.lockdown.app.util.startFirst

private class Step(
    val icon: ImageVector,
    val title: String,
    val why: String,
    val where: String,
    val granted: Boolean,
    val onGrant: () -> Unit,
    val extraLabel: String? = null,
    val onExtra: (() -> Unit)? = null,
)

@Composable
fun rememberPermissionStatus(): PermissionStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(Perms.status(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = Perms.status(context) }
    return status
}

@Composable
fun OnboardingScreen(firstRun: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(Perms.status(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = Perms.status(context) }
    var askedNotifications by remember { mutableStateOf(false) }
    var askedCamera by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = Perms.status(context)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = Perms.status(context)
    }

    /** Opening a settings page we need is fine even in strict mode, as long as the permission is missing. */
    fun openSettings(intents: List<android.content.Intent>, allowInStrictMode: Boolean) {
        if (allowInStrictMode) LockdownStore.grantSettingsGrace()
        context.startFirst(intents)
    }

    val steps = listOf(
        Step(
            icon = Icons.Rounded.Accessibility,
            title = "Accessibility",
            why = "Sees when a blocked app opens and covers it with the block screen.",
            where = "Settings → Accessibility → Installed apps → Lockdown → turn On.\n" +
                "Greyed out (\"Restricted setting\")? Tap App info below → ⋮ (top right) → " +
                "Allow restricted settings, then try again.",
            granted = status.accessibility,
            onGrant = { openSettings(Perms.accessibilityIntents(), false) },
            extraLabel = "App info",
            onExtra = { openSettings(Perms.appDetailsIntents(context), true) },
        ),
        Step(
            icon = Icons.Rounded.DataUsage,
            title = "Usage access",
            why = "Measures how long you use each app, for time limits and your stats.",
            where = "Settings → Apps → ⋮ → Special access → Usage data access → Lockdown → On.",
            granted = status.usageAccess,
            onGrant = { openSettings(Perms.usageAccessIntents(context), !status.usageAccess) },
        ),
        Step(
            icon = Icons.Rounded.Layers,
            title = "Display over other apps",
            why = "Lets the block screen and the floating unlock timer appear on top of other apps.",
            where = "Settings → Apps → ⋮ → Special access → Appear on top → Lockdown → On.",
            granted = status.overlay,
            onGrant = { openSettings(Perms.overlayIntents(context), !status.overlay) },
        ),
        Step(
            icon = Icons.Rounded.Notifications,
            title = "Notifications",
            why = "Shows the time left and alerts you when study or break time ends.",
            where = "Tap Allow in the pop-up. If it doesn't appear: Settings → Notifications → App notifications → Lockdown.",
            granted = status.notifications,
            onGrant = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) {
                    askedNotifications = true
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openSettings(Perms.notificationSettingsIntents(context), !status.notifications)
                }
            },
        ),
        Step(
            icon = Icons.Rounded.PhotoCamera,
            title = "Camera",
            why = "Counts your push-ups. Everything runs on your phone; no video is saved or sent.",
            where = "Tap Allow in the pop-up. If it doesn't appear: App info → Permissions → Camera.",
            granted = status.camera,
            onGrant = {
                if (!askedCamera) {
                    askedCamera = true
                    cameraLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    openSettings(Perms.appDetailsIntents(context), !status.camera)
                }
            },
        ),
        Step(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Battery: unrestricted",
            why = "Samsung puts apps to sleep in the background, which would stop blocking.",
            where = "Tap Allow in the pop-up. Also: Settings → Battery → Background usage limits → " +
                "Never sleeping apps (or \"Never auto sleeping apps\") → add Lockdown.",
            granted = status.battery,
            onGrant = { openSettings(Perms.batteryIntents(context), !status.battery) },
        ),
        Step(
            icon = Icons.Rounded.AdminPanelSettings,
            title = "Device admin",
            why = "Android won't uninstall Lockdown until this is switched off first, and that page is locked during a block.",
            where = "Tap Activate on the next screen.",
            granted = status.deviceAdmin,
            onGrant = { openSettings(Perms.deviceAdminIntents(context), !status.deviceAdmin) },
        ),
    )

    val done = steps.count { it.granted }
    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (firstRun) "Welcome to Lockdown" else "Permissions", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Lockdown needs these to block apps. Tap each one, switch it on, then come back here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!firstRun) {
                    IconButton(onClick = onDone) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("$done of ${steps.size} done", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { done / steps.size.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
        }
        items(steps, key = { it.title }) { step -> StepCard(step) }
        item {
            Spacer(Modifier.height(8.dp))
            BigButton(
                text = if (status.essentialsGranted) "Continue" else "Continue without everything",
                onClick = onDone,
                container = if (status.essentialsGranted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                content = if (status.essentialsGranted) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepCard(step: Step) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (step.granted) LockdownColors.Unlock.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.primaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (step.granted) Icons.Rounded.CheckCircle else step.icon,
                    contentDescription = null,
                    tint = if (step.granted) LockdownColors.Unlock else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(step.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    step.why,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!step.granted) {
            Spacer(Modifier.height(10.dp))
            Text(
                step.where,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = step.onGrant,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.height(48.dp),
                ) { Text("Grant") }
                val extra = step.onExtra
                if (step.extraLabel != null && extra != null) {
                    TextButton(onClick = extra, modifier = Modifier.height(48.dp)) { Text(step.extraLabel) }
                }
            }
        }
    }
}
