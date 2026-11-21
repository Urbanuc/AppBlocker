package com.lockin.app.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lockin.app.MainViewModel
import com.lockin.app.data.CategoryEntity
import com.lockin.app.ui.common.GoldChip
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface2

/** Subject chips with "+ New" and long-press-to-delete, used on the summary after a session. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(
    vm: MainViewModel,
    categories: List<CategoryEntity>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAdd by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.forEach { c ->
            GoldChip(
                label = c.name,
                selected = c.name == selected,
                dotColor = Color(c.color),
                onLongClick = { deleteTarget = c.name },
                onClick = { onSelect(c.name) },
            )
        }
        GoldChip(label = "+ New", selected = false, onClick = { showAdd = true })
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = Surface2,
            titleContentColor = Bone,
            title = { Text("New subject", style = MaterialTheme.typography.headlineSmall) },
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
                        onSelect(name.trim().take(20))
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
