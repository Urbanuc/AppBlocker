package com.lockdown.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.formatClock

/** "+30 min extra time" with a confirm step, so a pass isn't used by an accidental tap. */
@Composable
fun ExtraTimeButton(state: LockdownState, now: Long) {
    var confirming by remember { mutableStateOf(false) }
    val left = BlockEngine.extensionsLeft(state)
    val running = BlockEngine.extended(state, now)
    BigButton(
        text = when {
            running -> "Extra time: ${formatClock(state.extensionUntil - now)} left"
            left > 0 -> "+${BlockEngine.EXTENSION_MINUTES} min extra time ($left left today)"
            else -> "No extra time left today"
        },
        onClick = { confirming = true },
        icon = Icons.Rounded.Timer,
        enabled = left > 0 && !running,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = MaterialTheme.colorScheme.onSurface,
    )
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Use extra time?") },
            text = {
                Text(
                    "All apps open for ${BlockEngine.EXTENSION_MINUTES} minutes. " +
                        "You have $left of ${BlockEngine.EXTENSIONS_PER_DAY} left today.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    LockdownStore.useExtension()
                }) { Text("Use it") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}
