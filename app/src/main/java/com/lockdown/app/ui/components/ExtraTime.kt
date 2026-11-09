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
fun ExtraTimeButton(state: LockdownState, @Suppress("UNUSED_PARAMETER") now: Long) {
    var confirming by remember { mutableStateOf(false) }
    val left = BlockEngine.extensionsLeft(state)
    val balance = state.extensionBalanceMs
    BigButton(
        text = when {
            left > 0 -> "+${BlockEngine.EXTENSION_MINUTES} min extra time ($left left today)"
            balance > 0 -> "Extra time: ${formatClock(balance)} left"
            else -> "No extra time left today"
        },
        onClick = { confirming = true },
        icon = Icons.Rounded.Timer,
        enabled = left > 0,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = MaterialTheme.colorScheme.onSurface,
    )
    if (balance > 0 && left > 0) {
        Text(
            "You still have ${formatClock(balance)} of extra time saved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Use extra time?") },
            text = {
                Text(
                    "Adds ${BlockEngine.EXTENSION_MINUTES} minutes for your blocked apps. They only count down " +
                        "while you actually use a blocked app, and expire at midnight. " +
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
