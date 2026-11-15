package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
import com.apexform.app.data.ExerciseType
import com.apexform.app.data.decodeSetWeights
import com.apexform.app.data.encodeSetWeights
import com.apexform.app.data.formatNumber
import com.apexform.app.data.hasSetWeights
import com.apexform.app.data.type
import com.apexform.app.domain.SuggestionEngine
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
    /** Weight of each set as typed; only used while [perSetWeights] is on. */
    val setWeightTexts: List<String> = emptyList(),
    val perSetWeights: Boolean = false,
    val supersetWithNext: Boolean = false,
    val estimated: Boolean = false,
    val optional: Boolean = false,
    val type: ExerciseType = ExerciseType.REPS,
    val modes: Int = 0,
    val note: String = "",
    val swapOptions: List<String> = emptyList(),
    val useLb: Boolean = false,
    /** "Test your max" helper: open or not, and the max the user typed. */
    val maxOpen: Boolean = false,
    val maxText: String = "",
) {
    val timed: Boolean get() = type == ExerciseType.TIMED

    /** Starting targets the helper proposes for the typed max, or empty while there is none. */
    val maxSuggestion: List<Int>
        get() = SuggestionEngine.fromMax(maxText.toIntOrNull() ?: 0, targets.size, timed)
}

class ExerciseEditViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    settings: SettingsStore,
) : ViewModel() {

    private val exerciseId: Long = checkNotNull(savedState["exerciseId"])

    /** True right after the exercise was added: the "Test your max" helper is offered open. */
    private val isNew: Boolean = savedState["new"] ?: false
    private var original: Exercise? = null
    private val useLb = settings.state.value.useLb

    private val _draft = MutableStateFlow(ExerciseDraft())
    val draft: StateFlow<ExerciseDraft> = _draft.asStateFlow()

    init {
        viewModelScope.launch {
            val ex = repo.getExercise(exerciseId) ?: return@launch
            original = ex
            val targets = ex.targetList()
            val perSet = decodeSetWeights(ex.setWeights)
            _draft.value = ExerciseDraft(
                loaded = true,
                name = ex.name,
                cue = ex.cue,
                targets = targets,
                restSec = ex.restSec,
                weightText = shown(ex.weightKg),
                setWeightTexts = targets.indices.map { shown(perSet.getOrNull(it)) },
                perSetWeights = ex.hasSetWeights(),
                supersetWithNext = ex.supersetWithNext,
                estimated = ex.estimated,
                optional = ex.optional,
                type = ex.type,
                modes = ex.modes,
                note = ex.note,
                swapOptions = repo.getDay(ex.dayId)?.swapOptions().orEmpty(),
                useLb = useLb,
                maxOpen = isNew,
            )
        }
    }

    /** A stored kg value in the unit the user types in. */
    private fun shown(kg: Double?): String = kg?.let { formatNumber(Math.round((if (useLb) it * KG_TO_LB else it) * 10) / 10.0) }.orEmpty()

    /** A typed weight back to kg; blank or invalid = none. */
    private fun typed(text: String): Double? =
        text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 1000 }?.let { if (useLb) it / KG_TO_LB else it }

    fun edit(transform: (ExerciseDraft) -> ExerciseDraft) = _draft.update(transform)

    fun setType(type: ExerciseType) = edit { it.copy(type = type) }

    fun setMaxOpen(open: Boolean) = edit { it.copy(maxOpen = open) }

    fun setMaxText(text: String) = edit { it.copy(maxText = text.filter(Char::isDigit).take(3)) }

    /** Takes the helper's proposal as targets. They come from a real test, so they are no estimate. */
    fun applyMax() = edit { d ->
        val suggestion = d.maxSuggestion
        if (suggestion.isEmpty()) d else d.copy(targets = suggestion, estimated = false, maxOpen = false)
    }

    fun setWeightOfSet(index: Int, text: String) = edit { d ->
        d.copy(setWeightTexts = d.setWeightTexts.mapIndexed { i, t -> if (i == index) cleanNumber(text) else t })
    }

    /** Switching to per-set weights starts every set at the exercise weight. */
    fun setPerSetWeights(on: Boolean) = edit { d ->
        d.copy(
            perSetWeights = on,
            setWeightTexts = if (on) d.targets.indices.map { d.setWeightTexts.getOrNull(it)?.ifBlank { d.weightText } ?: d.weightText } else d.setWeightTexts,
        )
    }

    fun cleanNumber(text: String): String = text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)

    fun changeTarget(index: Int, delta: Int) = edit { d ->
        val step = if (d.timed) delta * 5 else delta
        d.copy(targets = d.targets.mapIndexed { i, t -> if (i == index) (t + step).coerceIn(1, 999) else t })
    }

    fun addSet() = edit { d ->
        if (d.targets.size >= MAX_SETS) {
            d
        } else {
            d.copy(
                targets = d.targets + (d.targets.lastOrNull() ?: if (d.timed) 20 else 10),
                setWeightTexts = d.setWeightTexts + (d.setWeightTexts.lastOrNull() ?: d.weightText),
            )
        }
    }

    fun removeSet(index: Int) = edit { d ->
        if (d.targets.size <= 1) {
            d
        } else {
            d.copy(
                targets = d.targets.filterIndexed { i, _ -> i != index },
                setWeightTexts = d.setWeightTexts.filterIndexed { i, _ -> i != index },
            )
        }
    }

    fun changeRest(delta: Int) = edit { it.copy(restSec = (it.restSec + delta).coerceIn(0, 600)) }

    fun toggleMode(mode: Int) = edit { it.copy(modes = it.modes xor (1 shl mode)) }

    fun save(onDone: () -> Unit) {
        val ex = original ?: return onDone()
        val d = _draft.value
        viewModelScope.launch {
            repo.updateExercise(
                ex.copy(
                    name = d.name.trim().ifBlank { ex.name },
                    cue = d.cue.trim(),
                    targets = d.targets.toTargets(),
                    restSec = d.restSec,
                    weightKg = typed(d.weightText),
                    setWeights = if (d.perSetWeights) encodeSetWeights(d.targets.indices.map { typed(d.setWeightTexts.getOrElse(it) { "" }) }) else "",
                    supersetWithNext = d.supersetWithNext,
                    estimated = d.estimated,
                    optional = d.optional,
                    timed = d.type == ExerciseType.TIMED,
                    perSide = d.type == ExerciseType.PER_SIDE,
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
        const val MAX_SETS = 20
        private const val KG_TO_LB = 2.20462

        val Factory = viewModelFactory {
            initializer { ExerciseEditViewModel(createSavedStateHandle(), container.repo, container.settings) }
        }
    }
}
