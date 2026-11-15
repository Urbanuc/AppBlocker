package com.apexform.app.ui.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
import com.apexform.app.data.Plan
import com.apexform.app.data.warmUpItems
import com.apexform.app.data.Session
import com.apexform.app.data.SetLog
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.inMode
import com.apexform.app.data.skippedSet
import com.apexform.app.data.targetList
import com.apexform.app.domain.Stats
import com.apexform.app.domain.Suggestion
import com.apexform.app.domain.SuggestionEngine
import com.apexform.app.domain.SuggestionOption
import com.apexform.app.domain.SuggestionType
import com.apexform.app.timer.RestTimer
import com.apexform.app.timer.TimerKind
import com.apexform.app.timer.TimerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One set of one exercise, in workout order. */
data class StepUi(val exercise: Exercise, val setIndex: Int, val target: Int, val log: SetLog?)

enum class Phase { LOADING, WARMUP, SET, HOLD, REST, SUMMARY, GONE }

data class SummaryUi(
    val sets: Int,
    val reps: Int,
    val holdSec: Int,
    val durationMs: Long,
    val suggestions: List<Suggestion>,
)

data class WorkoutUi(
    val phase: Phase = Phase.LOADING,
    val session: Session? = null,
    val steps: List<StepUi> = emptyList(),
    /** Step on screen. Smaller than [nextIdx] while fixing an already logged set. */
    val viewIdx: Int = 0,
    /** First step that is not logged yet. */
    val nextIdx: Int = 0,
    /** Value of the rep counter. */
    val reps: Int = 0,
    val timer: TimerState? = null,
    val lowerSuggestion: Suggestion? = null,
    val summary: SummaryUi? = null,
    val useLb: Boolean = false,
    val askNotifications: Boolean = false,
    /** Warm-up checklist of the plan this workout belongs to. */
    val warmUp: List<String> = emptyList(),
) {
    val step: StepUi? get() = steps.getOrNull(viewIdx)
    val editingPast: Boolean get() = viewIdx < nextIdx
    private val exerciseIds: List<Long> get() = steps.map { it.exercise.id }.distinct()
    val exerciseCount: Int get() = exerciseIds.size
    val exerciseNumber: Int get() = step?.let { exerciseIds.indexOf(it.exercise.id) + 1 } ?: 0
    val setsOfExercise: List<IndexedValue<StepUi>>
        get() = step?.let { cur -> steps.withIndex().filter { it.value.exercise.id == cur.exercise.id } }.orEmpty()

    /** True while nothing of the current exercise is logged, so it can still be skipped as a whole. */
    val canSkipExercise: Boolean get() = !editingPast && setsOfExercise.none { it.value.log != null }
}

class WorkoutViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    private val settings: SettingsStore,
    private val onSessionFinished: () -> Unit,
) : ViewModel() {

    private val sessionId: Long = checkNotNull(savedState["sessionId"])

    private data class Local(
        val viewOverride: Int? = null,
        val repsOverride: Int? = null,
        val lowerSuggestion: Suggestion? = null,
        val summarySuggestions: List<Suggestion>? = null,
        val gone: Boolean = false,
    )

    private data class Data(val session: Session?, val exercises: List<Exercise>, val logs: List<SetLog>, val plans: List<Plan>)

    private val local = MutableStateFlow(Local())

    private val data = combine(repo.observeSession(sessionId), repo.exercises, repo.observeLogs(sessionId), repo.plans, ::Data)

    val ui: StateFlow<WorkoutUi> = combine(data, RestTimer.state, local, settings.state) { d, timer, l, s ->
        val session = d.session
        if (session == null || l.gone) return@combine WorkoutUi(phase = Phase.GONE)

        val steps = buildSteps(session, d.exercises, d.logs)
        val nextIdx = steps.indexOfFirst { it.log == null }.let { if (it < 0) steps.size else it }
        val viewIdx = (l.viewOverride ?: nextIdx).coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        val step = steps.getOrNull(viewIdx)
        val phase = when {
            session.finishedAt != null -> Phase.SUMMARY
            !session.warmupDone -> Phase.WARMUP
            l.viewOverride != null && viewIdx < nextIdx -> Phase.SET
            timer?.kind == TimerKind.REST -> Phase.REST
            timer != null -> Phase.HOLD
            else -> Phase.SET
        }
        WorkoutUi(
            phase = phase,
            session = session,
            steps = steps,
            viewIdx = viewIdx,
            nextIdx = nextIdx,
            reps = l.repsOverride ?: step?.log?.actual ?: step?.target ?: 0,
            timer = timer,
            lowerSuggestion = l.lowerSuggestion,
            summary = session.finishedAt?.let { end ->
                SummaryUi(
                    sets = d.logs.size,
                    reps = Stats.reps(d.logs),
                    holdSec = d.logs.filter { it.timed }.sumOf { it.actual },
                    durationMs = end - session.startedAt,
                    suggestions = l.summarySuggestions.orEmpty(),
                )
            },
            useLb = s.useLb,
            askNotifications = !s.askedNotifications,
            warmUp = d.plans.firstOrNull { it.id == session.planId }
                ?.warmUpItems(steps.firstOrNull()?.exercise?.name).orEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WorkoutUi())

    init {
        // A timed hold (and its "get ready" countdown) ends through the shared timer.
        viewModelScope.launch {
            RestTimer.finished.collect { st ->
                when (st.kind) {
                    TimerKind.PREP -> currentStep()?.let {
                        RestTimer.start(TimerKind.HOLD, local.value.repsOverride ?: it.target, it.exercise.name)
                    }
                    TimerKind.HOLD -> currentStep()?.let { logAndAdvance(it, (st.totalMs / 1000).toInt()) }
                    TimerKind.REST -> Unit
                }
            }
        }
        // Reopening an already finished session (e.g. after rotation) still shows its suggestions.
        viewModelScope.launch {
            if (repo.getSession(sessionId)?.finishedAt != null) loadSummarySuggestions()
        }
    }

    private fun buildSteps(session: Session, exercises: List<Exercise>, logs: List<SetLog>): List<StepUi> {
        val skipped = session.skippedSet()
        val byKey = logs.associateBy { it.exerciseId to it.setIndex }
        return exercises
            .filter { it.dayId == session.dayId && it.inMode(session.swapMode) }
            .sortedBy { it.sortOrder }
            .flatMap { ex ->
                ex.targetList().mapIndexedNotNull { i, target ->
                    val log = byKey[ex.id to i]
                    if (ex.id in skipped && log == null) null else StepUi(ex, i, target, log)
                }
            }
    }

    /** The step waiting to be done (never a past one that is being fixed). */
    private fun currentStep(): StepUi? = ui.value.let { it.steps.getOrNull(it.nextIdx) }

    // ---- Counter and navigation between sets -------------------------------------------------

    fun changeReps(delta: Int) {
        val step = ui.value.step ?: return
        val by = if (step.exercise.timed) delta * 5 else delta
        local.update { it.copy(repsOverride = (ui.value.reps + by).coerceIn(0, 999)) }
    }

    /** Shows another set; logged ones can be fixed, the next unlogged one is the furthest reachable. */
    fun show(index: Int) {
        val s = ui.value
        if (index !in 0..s.nextIdx || index >= s.steps.size) return
        local.update { it.copy(viewOverride = index.takeIf { i -> i < s.nextIdx }, repsOverride = null) }
    }

    fun previous() = show(ui.value.viewIdx - 1)
    fun next() = show(ui.value.viewIdx + 1)

    // ---- Logging -----------------------------------------------------------------------------

    fun completeWarmup() {
        val session = ui.value.session ?: return
        viewModelScope.launch { repo.updateSession(session.copy(warmupDone = true)) }
    }

    /** The big button: log the set (or save the fix of a past set). */
    fun done() {
        val s = ui.value
        val step = s.step ?: return
        viewModelScope.launch {
            val log = step.log
            if (log != null) {
                repo.updateLog(log.copy(actual = s.reps))
                local.update { it.copy(viewOverride = null, repsOverride = null) }
            } else if (step.exercise.timed) {
                RestTimer.start(TimerKind.PREP, PREP_SECONDS, "Get into position")
            } else {
                logAndAdvance(step, s.reps)
            }
        }
    }

    /** Ends a running hold early and logs the seconds actually held. */
    fun stopHold() {
        val timer = ui.value.timer ?: return
        val step = currentStep()
        RestTimer.cancel()
        if (timer.kind == TimerKind.HOLD && step != null) {
            val held = ((timer.totalMs - timer.remainingMs()) / 1000).toInt()
            if (held > 0) viewModelScope.launch { logAndAdvance(step, held) }
        }
    }

    private suspend fun logAndAdvance(step: StepUi, actual: Int) {
        val s = ui.value
        val session = s.session ?: return
        repo.logSet(session.id, step.exercise, step.setIndex, step.target, actual)
        val lower = if (step.setIndex == 0) {
            SuggestionEngine.lowerAfterFirstSet(step.exercise, step.target, actual)
        } else {
            null
        }
        local.update { it.copy(viewOverride = null, repsOverride = null, lowerSuggestion = lower) }

        val remaining = s.steps.filter {
            it.log == null && !(it.exercise.id == step.exercise.id && it.setIndex == step.setIndex)
        }
        if (remaining.isEmpty()) {
            finish()
        } else {
            val upcoming = remaining.first()
            val unit = if (upcoming.exercise.timed) "s" else "reps"
            RestTimer.start(
                TimerKind.REST,
                step.exercise.restSec,
                "${upcoming.exercise.name} · set ${upcoming.setIndex + 1} · ${upcoming.target} $unit",
            )
        }
    }

    // ---- Skipping and ending -----------------------------------------------------------------

    /** Skips every set of the current exercise that is not logged yet. */
    fun skipExercise() {
        val s = ui.value
        val session = s.session ?: return
        val step = currentStep() ?: return
        viewModelScope.launch {
            RestTimer.cancel()
            val skipped = session.skippedSet() + step.exercise.id
            repo.updateSession(session.copy(skippedIds = skipped.joinToString(",")))
            local.update { it.copy(viewOverride = null, repsOverride = null) }
            val left = s.steps.any { it.log == null && it.exercise.id != step.exercise.id }
            if (!left) {
                if (s.steps.any { it.log != null }) finish() else discard()
            }
        }
    }

    /** Ends the workout now, keeping what is logged. With nothing logged it is simply discarded. */
    fun finishNow() {
        viewModelScope.launch {
            if (ui.value.steps.any { it.log != null }) finish() else discard()
        }
    }

    fun discard() {
        viewModelScope.launch {
            RestTimer.cancel()
            local.update { it.copy(gone = true) }
            repo.deleteSession(sessionId)
        }
    }

    private suspend fun finish() {
        RestTimer.cancel()
        repo.finishSession(sessionId)
        loadSummarySuggestions()
        onSessionFinished()
    }

    private suspend fun loadSummarySuggestions() {
        val session = repo.getSession(sessionId) ?: return
        val logs = repo.getLogs(sessionId)
        val exercises = repo.getExercises().filter { it.dayId == session.dayId }
        // For each exercise: its sets in the most recent earlier session that contains it.
        val earlier = repo.getFinishedSessions().filter { it.id != sessionId && it.startedAt < session.startedAt }
        val previous = mutableMapOf<Long, List<SetLog>>()
        for (old in earlier) {
            if (exercises.all { it.id in previous }) break
            repo.getLogs(old.id).groupBy { it.exerciseId }.forEach { (id, list) -> previous.putIfAbsent(id, list) }
        }
        val suggestions = SuggestionEngine.forFinishedSession(exercises, logs, previous)
        local.update { it.copy(summarySuggestions = suggestions, lowerSuggestion = null) }
    }

    // ---- Timer -------------------------------------------------------------------------------

    fun adjustRest(deltaSec: Int) = RestTimer.adjust(deltaSec)
    fun skipRest() = RestTimer.cancel()

    // ---- Edits made mid-workout --------------------------------------------------------------

    fun setTarget(step: StepUi, value: Int) {
        viewModelScope.launch {
            repo.setTarget(step.exercise.id, step.setIndex, value)
            local.update { it.copy(repsOverride = null) }
        }
    }

    fun saveNotes(sessionNote: String, exerciseId: Long?, exerciseNote: String) {
        viewModelScope.launch {
            repo.getSession(sessionId)?.let { repo.updateSession(it.copy(note = sessionNote.trim())) }
            if (exerciseId != null) repo.setExerciseNote(exerciseId, exerciseNote.trim())
        }
    }

    fun applySuggestion(suggestion: Suggestion, option: SuggestionOption) {
        viewModelScope.launch {
            repo.applyTargets(
                suggestion.exerciseId,
                option.targets,
                clearEstimated = suggestion.type == SuggestionType.RECALIBRATE,
            )
            dismissSuggestion(suggestion)
        }
    }

    fun dismissSuggestion(suggestion: Suggestion) = local.update { l ->
        l.copy(
            lowerSuggestion = l.lowerSuggestion?.takeIf { it.key != suggestion.key },
            summarySuggestions = l.summarySuggestions?.filter { it.key != suggestion.key },
        )
    }

    fun notificationsAsked() = settings.update { it.copy(askedNotifications = true) }

    companion object {
        private const val PREP_SECONDS = 5

        val Factory = viewModelFactory {
            initializer {
                val c = container
                WorkoutViewModel(createSavedStateHandle(), c.repo, c.settings, onSessionFinished = c::syncFriends)
            }
        }
    }
}
