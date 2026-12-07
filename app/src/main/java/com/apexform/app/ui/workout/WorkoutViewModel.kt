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
import com.apexform.app.data.safetyLines
import com.apexform.app.data.warmUpItems
import com.apexform.app.data.Session
import com.apexform.app.data.SetLog
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.inMode
import com.apexform.app.data.skippedSet
import com.apexform.app.domain.Stats
import com.apexform.app.domain.Suggestion
import com.apexform.app.domain.WorkoutStep
import com.apexform.app.domain.WorkoutSteps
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
typealias StepUi = WorkoutStep

enum class Phase { LOADING, SAFETY, WARMUP, SET, HOLD, REST, SUMMARY, GONE }

/** Which side a per-side set is at. */
enum class Side(val label: String) { LEFT("Left"), RIGHT("Right") }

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
    /** Safety card of the plan; shown before anything is logged unless hidden for good. */
    val safety: List<String> = emptyList(),
    /** Per-side set on screen: the side being counted (or held), null for other sets. */
    val side: Side? = null,
    /** Per-side set: the left result once it is in, while the right side is being counted. */
    val leftValue: Int? = null,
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
        /** Left result of the per-side set on screen (reps or seconds held), once it is in. */
        val leftValue: Int? = null,
        /** Safety card answered in this workout. */
        val safetyDone: Boolean = false,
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
        val plan = d.plans.firstOrNull { it.id == session.planId }
        val safety = plan?.takeIf { !it.safetyDismissed }?.safetyLines().orEmpty()
        val side = when {
            step == null || !step.exercise.perSide -> null
            l.leftValue == null -> Side.LEFT
            else -> Side.RIGHT
        }
        val phase = when {
            session.finishedAt != null -> Phase.SUMMARY
            // At the start of the workout only: nothing logged yet and not answered in this workout.
            safety.isNotEmpty() && !l.safetyDone && d.logs.isEmpty() && timer == null -> Phase.SAFETY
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
            reps = l.repsOverride ?: when (side) {
                Side.LEFT -> step?.log?.let { it.leftActual ?: it.actual }
                Side.RIGHT -> step?.log?.let { it.rightActual ?: it.actual }
                null -> step?.log?.actual
            } ?: step?.target ?: 0,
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
            warmUp = plan?.warmUpItems(steps.firstOrNull()?.exercise?.name).orEmpty(),
            safety = safety,
            side = side,
            leftValue = l.leftValue,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WorkoutUi())

    init {
        // A timed hold (and its "get ready" countdown) ends through the shared timer.
        viewModelScope.launch {
            RestTimer.finished.collect { st ->
                when (st.kind) {
                    TimerKind.PREP -> currentStep()?.let { step ->
                        val side = if (!step.exercise.perSide) "" else if (local.value.leftValue == null) " · left" else " · right"
                        RestTimer.start(TimerKind.HOLD, local.value.repsOverride ?: step.target, step.exercise.name + side)
                    }
                    TimerKind.HOLD -> currentStep()?.let { holdEnded(it, (st.totalMs / 1000).toInt()) }
                    TimerKind.REST -> Unit
                }
            }
        }
        // Reopening an already finished session (e.g. after rotation) still shows its suggestions.
        viewModelScope.launch {
            if (repo.getSession(sessionId)?.finishedAt != null) loadSummarySuggestions()
        }
    }

    private fun buildSteps(session: Session, exercises: List<Exercise>, logs: List<SetLog>): List<StepUi> =
        WorkoutSteps.build(
            exercises = exercises.filter { it.dayId == session.dayId && it.inMode(session.swapMode) },
            logs = logs,
            skipped = session.skippedSet(),
        )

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
        local.update { it.copy(viewOverride = index.takeIf { i -> i < s.nextIdx }, repsOverride = null, leftValue = null) }
    }

    /** On the right side of a per-side set: go back and change the left result. */
    fun backToLeft() = local.update { it.copy(repsOverride = it.leftValue, leftValue = null) }

    fun previous() = show(ui.value.viewIdx - 1)
    fun next() = show(ui.value.viewIdx + 1)

    // ---- Logging -----------------------------------------------------------------------------

    /** Closes the safety card; with [hideForGood] it is not shown again for this plan. */
    fun acknowledgeSafety(hideForGood: Boolean) {
        local.update { it.copy(safetyDone = true) }
        val planId = ui.value.session?.planId ?: return
        if (hideForGood) viewModelScope.launch { repo.dismissSafety(planId) }
    }

    fun completeWarmup() {
        val session = ui.value.session ?: return
        viewModelScope.launch { repo.updateSession(session.copy(warmupDone = true)) }
    }

    /**
     * The big button: log the set (or save the fix of a past set). A per-side set takes two
     * presses: the first one records the left side, the second the right side and logs the set.
     */
    fun done() {
        val s = ui.value
        val step = s.step ?: return
        val left = s.leftValue
        viewModelScope.launch {
            val log = step.log
            when {
                // A new timed set runs its countdown(s); per side, the timer does left and right.
                log == null && step.exercise.timed -> {
                    local.update { it.copy(leftValue = null) }
                    RestTimer.start(TimerKind.PREP, PREP_SECONDS, "Get into position")
                }

                // First side of a per-side set (new reps, or fixing any logged per-side set): keep it, go to the right.
                s.side == Side.LEFT -> local.update { it.copy(leftValue = s.reps, repsOverride = null) }

                log != null -> {
                    val fixed = if (s.side == Side.RIGHT && left != null) {
                        log.copy(actual = minOf(left, s.reps), leftActual = left, rightActual = s.reps)
                    } else {
                        log.copy(actual = s.reps)
                    }
                    repo.updateLog(fixed)
                    local.update { it.copy(viewOverride = null, repsOverride = null, leftValue = null) }
                }

                s.side == Side.RIGHT && left != null -> logAndAdvance(step, minOf(left, s.reps), left, s.reps)
                else -> logAndAdvance(step, s.reps)
            }
        }
    }

    /** A hold ran out (or was stopped). Per side: after the left side, switch and hold the right. */
    private suspend fun holdEnded(step: StepUi, held: Int) {
        if (!step.exercise.perSide) {
            logAndAdvance(step, held)
            return
        }
        val left = local.value.leftValue
        if (left == null) {
            local.update { it.copy(leftValue = held) }
            RestTimer.start(TimerKind.PREP, SWITCH_SECONDS, "Switch to the right side")
        } else {
            logAndAdvance(step, minOf(left, held), left, held)
        }
    }

    /** Ends a running hold early and logs the seconds actually held. Cancelling the countdown before a hold aborts the set. */
    fun stopHold() {
        val timer = ui.value.timer ?: return
        val step = currentStep()
        RestTimer.cancel()
        if (timer.kind == TimerKind.HOLD && step != null) {
            val held = ((timer.totalMs - timer.remainingMs()) / 1000).toInt()
            if (held > 0) viewModelScope.launch { holdEnded(step, held) }
        } else {
            local.update { it.copy(leftValue = null) }
        }
    }

    private suspend fun logAndAdvance(step: StepUi, actual: Int, left: Int? = null, right: Int? = null) {
        val s = ui.value
        val session = s.session ?: return
        repo.logSet(session.id, step.exercise, step.setIndex, step.target, actual, left, right)
        val lower = if (step.setIndex == 0) {
            SuggestionEngine.lowerAfterFirstSet(step.exercise, step.target, actual)
        } else {
            null
        }
        local.update { it.copy(viewOverride = null, repsOverride = null, leftValue = null, lowerSuggestion = lower) }

        val remaining = s.steps.filter {
            it.log == null && !(it.exercise.id == step.exercise.id && it.setIndex == step.setIndex)
        }
        if (remaining.isEmpty()) {
            finish()
        } else {
            val upcoming = remaining.first()
            val unit = (if (upcoming.exercise.timed) "s" else "reps") + if (upcoming.exercise.perSide) " per side" else ""
            RestTimer.start(
                TimerKind.REST,
                step.restAfterSec,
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
            local.update { it.copy(viewOverride = null, repsOverride = null, leftValue = null) }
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
            // Delete first: leaving the screen clears this ViewModel and would cancel a delete still to come.
            repo.deleteSession(sessionId)
            local.update { it.copy(gone = true) }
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
        // For each exercise (by name, so across plans): its sets in the most recent earlier session with it.
        val wanted = exercises.map { SuggestionEngine.historyKey(it.name) }.toSet()
        val earlier = repo.getFinishedSessions().filter { it.id != sessionId && it.startedAt < session.startedAt }
        val previous = mutableMapOf<String, List<SetLog>>()
        for (old in earlier) {
            if (previous.keys.containsAll(wanted)) break
            repo.getLogs(old.id).groupBy { SuggestionEngine.historyKey(it.exerciseName) }
                .forEach { (name, list) -> previous.putIfAbsent(name, list) }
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
        private const val SWITCH_SECONDS = 5

        val Factory = viewModelFactory {
            initializer {
                val c = container
                WorkoutViewModel(createSavedStateHandle(), c.repo, c.settings, onSessionFinished = c::syncFriends)
            }
        }
    }
}
