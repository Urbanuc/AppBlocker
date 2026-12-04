package com.lockdown.app.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lockdown.app.data.AppInfoCache
import com.lockdown.app.data.BlockList
import com.lockdown.app.ui.components.AppIcon
import com.lockdown.app.ui.components.AppPickerDialog
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.theme.LockdownColors

@Composable
fun BlockListEditor(
    initial: BlockList,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (BlockList) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var packages by remember { mutableStateOf(initial.packages) }
    var picking by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isNew) "New block list" else "Edit block list",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                Spacer(Modifier.padding(4.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Name (e.g. School, Total)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.padding(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${packages.size} app${if (packages.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { picking = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Choose apps")
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(packages, key = { it }) { pkg ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(pkg, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(AppInfoCache.label(context, pkg), modifier = Modifier.weight(1f))
                            IconButton(onClick = { packages = packages - pkg }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove")
                            }
                        }
                    }
                }
                BigButton(
                    text = "Save list",
                    onClick = { onSave(initial.copy(name = name.trim(), packages = packages)) },
                    enabled = name.isNotBlank() && packages.isNotEmpty(),
                )
                if (!isNew) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = LockdownColors.Danger),
                    ) { Text("Delete list") }
                }
            }
        }
    }

    if (picking) {
        AppPickerDialog(
            title = "Apps to block",
            multiSelect = true,
            initiallySelected = packages.toSet(),
            onDismiss = { picking = false },
            onConfirm = { chosen ->
                picking = false
                // Keep the existing order and append new picks.
                packages = packages.filter { it in chosen } + chosen.filter { it !in packages }
                    .sortedBy { AppInfoCache.label(context, it).lowercase() }
            },
        )
    }
}
