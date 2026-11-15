package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.swapOptions
import com.apexform.app.data.targetList
import com.apexform.app.data.toTargets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Editable copy of one exercise; nothing is written until [ExerciseEditViewModel.save]. */
data class ExerciseDraft(
    val loaded: Boolean = false,
    val name: String = "",
    val cue: String = "",
    val targets: List<Int> = emptyList(),
    val restSec: Int = 90,
    val weightText: String = "",
    val estimated: Boolean = false,
    val optional: Boolean = false,
    val timed: Boolean = false,
    val perSide: Boolean = false,
    val modes: Int = 0,
    val note: String = "",
    val swapOptions: List<String> = emptyList(),
    val useLb: Boolean = false,
)

class ExerciseEditViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    settings: SettingsStore,
) : ViewModel() {

    private val exerciseId: Long = checkNotNull(savedState["exerciseId"])
    private var original: Exercise? = null
    private val useLb = settings.state.value.useLb

    private val _draft = MutableStateFlow(ExerciseDraft())
    val draft: StateFlow<ExerciseDraft> = _draft.asStateFlow()

    init {
        viewModelScope.launch {
            val ex = repo.getExercise(exerciseId) ?: return@launch
            original = ex
            val weight = ex.weightKg?.let { if (useLb) it * 2.20462 else it }
            _draft.value = ExerciseDraft(
                loaded = true,
                name = ex.name,
                cue = ex.cue,
                targets = ex.targetList(),
                restSec = ex.restSec,
                weightText = weight?.let { w ->
                    val r = Math.round(w * 10) / 10.0
                    if (r % 1.0 == 0.0) r.toInt().toString() else r.toString()
                }.orEmpty(),
                estimated = ex.estimated,
                optional = ex.optional,
                timed = ex.timed,
                perSide = ex.perSide,
                modes = ex.modes,
                note = ex.note,
                swapOptions = repo.getDay(ex.dayId)?.swapOptions().orEmpty(),
                useLb = useLb,
            )
        }
    }

    fun edit(transform: (ExerciseDraft) -> ExerciseDraft) = _draft.update(transform)

    fun changeTarget(index: Int, delta: Int) = edit { d ->
        val step = if (d.timed) delta * 5 else delta
        d.copy(targets = d.targets.mapIndexed { i, t -> if (i == index) (t + step).coerceIn(1, 999) else t })
    }

    fun addSet() = edit { d -> d.copy(targets = d.targets + (d.targets.lastOrNull() ?: if (d.timed) 20 else 10)) }

    fun removeSet(index: Int) = edit { d ->
        if (d.targets.size <= 1) d else d.copy(targets = d.targets.filterIndexed { i, _ -> i != index })
    }

    fun changeRest(delta: Int) = edit { it.copy(restSec = (it.restSec + delta).coerceIn(0, 600)) }

    fun toggleMode(mode: Int) = edit { it.copy(modes = it.modes xor (1 shl mode)) }

    fun save(onDone: () -> Unit) {
        val ex = original ?: return onDone()
        val d = _draft.value
        val weight = d.weightText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
        viewModelScope.launch {
            repo.updateExercise(
                ex.copy(
                    name = d.name.trim().ifBlank { ex.name },
                    cue = d.cue.trim(),
                    targets = d.targets.toTargets(),
                    restSec = d.restSec,
                    weightKg = weight?.let { if (useLb) it / 2.20462 else it },
                    estimated = d.estimated,
                    optional = d.optional,
                    timed = d.timed,
                    perSide = d.perSide,
                    modes = d.modes,
                    note = d.note.trim(),
                ),
            )
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val ex = original ?: return onDone()
        viewModelScope.launch {
            repo.deleteExercise(ex)
            onDone()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ExerciseEditViewModel(createSavedStateHandle(), container.repo, container.settings) }
        }
    }
}
