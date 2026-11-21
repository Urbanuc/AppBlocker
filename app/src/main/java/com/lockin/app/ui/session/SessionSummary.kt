package com.lockin.app.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockin.app.MainViewModel
import com.lockin.app.data.CategoryEntity
import com.lockin.app.lockIn
import com.lockin.app.session.LiveSession
import com.lockin.app.session.LiveState
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.GoldButton
import com.lockin.app.ui.common.SectionLabel
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.common.formatDateTime
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface2
import com.lockin.app.ui.theme.TimerStyle

private const val CAPTION_MAX = 80

@Composable
fun SummaryContent(vm: MainViewModel, live: LiveState, categories: List<CategoryEntity>) {
    val context = LocalContext.current
    var caption by rememberSaveable { mutableStateOf("") }
    // Starts on the subject you used last time; one tap to change it.
    var selected by rememberSaveable { mutableStateOf(context.lockIn.prefs.lastCategory) }
    val subject = selected?.takeIf { s -> categories.any { it.name == s } }
    var confirmDiscard by remember { mutableStateOf(false) }

    val done = {
        LiveSession.reset()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel("Session complete")
        Text(
            text = formatClock(live.elapsedMs),
            style = TimerStyle.copy(fontSize = 96.sp, lineHeight = 100.sp),
            color = Bone,
        )

        Text(formatDateTime(live.startedAt), style = MaterialTheme.typography.bodyMedium, color = Mist)

        if (live.goalMs > 0) {
            val reached = live.elapsedMs >= live.goalMs
            Text(
                text = if (reached) "Goal of ${formatClock(live.goalMs)} reached" else
                    "${(live.elapsedMs * 100 / live.goalMs).coerceIn(0, 99)}% of your ${formatClock(live.goalMs)} goal",
                style = MaterialTheme.typography.bodyMedium,
                color = if (reached) Gold else Mist,
            )
        }
        Text(
            if (live.videoSaved) "${live.frames} frames captured · ${formatClock(live.frames * 1000L / 30)} timelapse"
            else "${live.frames} frames captured",
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
        )
        if (!live.videoSaved) {
            Text(
                "The video couldn't be saved on this phone, but your time is recorded.",
                style = MaterialTheme.typography.bodySmall,
                color = Danger,
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("What did you work on?")
        Spacer(Modifier.height(4.dp))
        CategoryPicker(vm, categories, subject, onSelect = { selected = it })

        Spacer(Modifier.height(20.dp))
        SectionLabel("Caption")
        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it.take(CAPTION_MAX).replace('\n', ' ') },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("so much to do") },
            maxLines = 2,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            colors = fieldColors(),
        )

        Spacer(Modifier.height(20.dp))
        GoldButton(
            text = if (subject == null) "Pick a subject to save" else "Save",
            modifier = Modifier.fillMaxWidth(),
            enabled = subject != null,
        ) {
            vm.saveSession(live.finishedSessionId, subject.orEmpty(), caption)
            done()
        }
        TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Discard session", color = Danger)
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Discard this session?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("It won't count towards your stats.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    vm.discardSession(live.finishedSessionId)
                    done()
                }) { Text("Discard", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep", color = Mist) } },
        )
    }
}
