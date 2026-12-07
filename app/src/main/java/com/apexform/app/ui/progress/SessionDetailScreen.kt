package com.apexform.app.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Session
import com.apexform.app.data.SetLog
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.resultLabel
import com.apexform.app.domain.Stats
import com.apexform.app.ui.components.ApexCard
import com.apexform.app.ui.components.Gap
import com.apexform.app.ui.components.Pill
import com.apexform.app.ui.components.StatBlock
import com.apexform.app.ui.theme.ApexColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SessionDetailUi(
    val session: Session? = null,
    /** Sets grouped per exercise, in the order they were done. */
    val exercises: List<Pair<String, List<SetLog>>> = emptyList(),
    val sets: Int = 0,
    val reps: Int = 0,
)

class SessionDetailViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
) : ViewModel() {
    private val sessionId: Long = checkNotNull(savedState["sessionId"])

    val ui: StateFlow<SessionDetailUi> = combine(repo.observeSession(sessionId), repo.observeLogs(sessionId)) { session, logs ->
        SessionDetailUi(
            session = session,
            exercises = logs.groupBy { it.exerciseName }.map { (name, list) -> name to list.sortedBy { it.setIndex } },
            sets = logs.size,
            reps = Stats.reps(logs),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionDetailUi())

    fun saveNote(note: String) {
        viewModelScope.launch { repo.getSession(sessionId)?.let { repo.updateSession(it.copy(note = note)) } }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.deleteSession(sessionId)
            onDone()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { SessionDetailViewModel(createSavedStateHandle(), container.repo) }
        }
    }
}

@Composable
fun SessionDetailScreen(
    onBack: () -> Unit,
    vm: SessionDetailViewModel = viewModel(factory = SessionDetailViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val session = ui.session

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ApexColors.TextDim)
            }
            Text("Workout", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete workout", tint = ApexColors.Danger)
            }
        }
        if (session == null) return@Column

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(session.dayName, fontSize = 32.sp, fontWeight = FontWeight.Black)
            Text(
                Stats.dateOf(session.startedAt).format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())) +
                    (session.planName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                color = ApexColors.TextDim,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("${ui.sets}", "sets", Modifier.weight(1f))
                StatBlock("${ui.reps}", "reps", Modifier.weight(1f), accent = true)
                StatBlock(
                    Stats.formatDuration((session.finishedAt ?: session.startedAt) - session.startedAt),
                    "duration",
                    Modifier.weight(1.2f),
                )
            }

            var note by rememberSaveable(session.id) { mutableStateOf(session.note) }
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    vm.saveNote(it)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Session note") },
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            ui.exercises.forEach { (name, logs) ->
                ApexCard(Modifier.fillMaxWidth(), padding = 16.dp) {
                    val unit = if (logs.first().timed) "s" else "reps"
                    Text(name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Gap(8.dp)
                    logs.forEach { log ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Set ${log.setIndex + 1}", color = ApexColors.TextDim, modifier = Modifier.weight(1f))
                            Pill("target ${log.target}")
                            Gap(10.dp)
                            Text(
                                "${log.resultLabel()} $unit",
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = if (log.actual >= log.target) ApexColors.Text else ApexColors.TextDim,
                            )
                        }
                    }
                }
            }
            Gap(8.dp)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = ApexColors.Card,
            title = { Text("Delete this workout?") },
            text = { Text("All its sets are removed from your history and charts.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) {
                    Text("Delete", color = ApexColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
