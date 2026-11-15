package com.apexform.app.domain

import com.apexform.app.data.Exercise
import com.apexform.app.data.SetLog
import com.apexform.app.data.targetList
import kotlin.math.max
import kotlin.math.roundToInt

enum class SuggestionType { RECALIBRATE, PROGRESS, LOWER }

/** One tappable choice inside a suggestion, e.g. "+1 rep" with the resulting targets. */
data class SuggestionOption(val label: String, val targets: List<Int>)

data class Suggestion(
    val type: SuggestionType,
    val exerciseId: Long,
    val exerciseName: String,
    val message: String,
    val options: List<SuggestionOption>,
) {
    val key: String get() = "$type-$exerciseId"
}

/** Pure rules that turn logged sets into plan suggestions. */
object SuggestionEngine {

    private val calibration = listOf(1.0, 0.80, 0.70, 0.65)

    /**
     * History follows the exercise, not the plan: the same exercise in another plan, in a
     * duplicated plan or after "Reset to original" is still the same exercise.
     */
    fun historyKey(exerciseName: String): String = exerciseName.trim().lowercase()

    /**
     * Starting targets from a tested maximum: about 60 % of the max for the first set of a rep
     * exercise, easing to about 45 % for the last; 75 % down to 60 % for a timed hold.
     */
    fun fromMax(max: Int, setCount: Int, timed: Boolean): List<Int> {
        if (max <= 0 || setCount <= 0) return emptyList()
        val (first, last) = if (timed) 0.75 to 0.60 else 0.60 to 0.45
        return List(setCount) { i ->
            val share = if (setCount == 1) first else first - (first - last) * i / (setCount - 1)
            max(1, (max * share).roundToInt())
        }
    }

    /** Set 1 = what was done (with ~2 reps left), set 2 ≈ 80 %, set 3 ≈ 70 %, set 4+ ≈ 65 %. */
    fun recalibrated(setCount: Int, firstSetReps: Int): List<Int> =
        List(setCount) { i -> max(1, (firstSetReps * calibration.getOrElse(i) { 0.65 }).roundToInt()) }

    fun lowered(targets: List<Int>): List<Int> = targets.map { max(1, (it * 0.85).roundToInt()) }

    /** Offered right after a first set that missed its target by 3 or more reps. */
    fun lowerAfterFirstSet(exercise: Exercise, target: Int, actual: Int): Suggestion? {
        if (exercise.timed || target - actual < 3) return null
        val current = exercise.targetList()
        // Already lowered since this set was planned.
        if (current.isEmpty() || current.first() < target) return null
        val lower = lowered(current)
        return Suggestion(
            type = SuggestionType.LOWER,
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            message = "Set 1 was ${target - actual} reps short. Lower all numbers by ~15 %?",
            options = listOf(SuggestionOption("Lower to ${lower.joinToString("/")}", lower)),
        )
    }

    /**
     * Suggestions shown in the summary of a finished session.
     *
     * @param sessionLogs sets logged in the session that just ended
     * @param previousLogs for each exercise ([historyKey] of its name), the sets of the most recent
     *   earlier session containing it, in whatever plan that was
     */
    fun forFinishedSession(
        exercises: List<Exercise>,
        sessionLogs: List<SetLog>,
        previousLogs: Map<String, List<SetLog>>,
    ): List<Suggestion> {
        val byExercise = sessionLogs.groupBy { it.exerciseId }
        return exercises.mapNotNull { ex ->
            val logs = byExercise[ex.id]?.sortedBy { it.setIndex } ?: return@mapNotNull null
            val first = logs.firstOrNull { it.setIndex == 0 }
            val current = ex.targetList()
            when {
                ex.estimated && !ex.timed && first != null && first.actual > 0 -> {
                    val next = recalibrated(current.size, first.actual)
                    Suggestion(
                        type = SuggestionType.RECALIBRATE,
                        exerciseId = ex.id,
                        exerciseName = ex.name,
                        message = "These numbers were an estimate. If set 1 (${first.actual} reps) " +
                            "left about 2 reps in the tank, recalibrate from it.",
                        options = listOf(
                            SuggestionOption("Use ${next.joinToString("/")}", next),
                            SuggestionOption("Keep ${current.joinToString("/")}", current),
                        ),
                    )
                }

                first != null -> lowerAfterFirstSet(ex, first.target, first.actual)
                    ?: progression(ex, current, logs, previousLogs[historyKey(ex.name)].orEmpty())

                else -> null
            }
        }
    }

    private fun progression(
        ex: Exercise,
        current: List<Int>,
        logs: List<SetLog>,
        previous: List<SetLog>,
    ): Suggestion? {
        if (ex.estimated || !hitAll(current, logs) || !hitAll(current, previous)) return null
        val unit = if (ex.timed) "s" else "rep"
        val steps = if (ex.timed) listOf(5, 10) else listOf(1, 2)
        return Suggestion(
            type = SuggestionType.PROGRESS,
            exerciseId = ex.id,
            exerciseName = ex.name,
            message = "Every target hit two sessions in a row. Add a little, or switch to a harder " +
                "variation in the Plan tab.",
            options = steps.map { step ->
                val next = current.map { it + step }
                SuggestionOption("+$step $unit${if (step > 1 && !ex.timed) "s" else ""} → ${next.joinToString("/")}", next)
            },
        )
    }

    /** True when every currently planned set was logged at (or above) the current target. */
    private fun hitAll(current: List<Int>, logs: List<SetLog>): Boolean {
        if (current.isEmpty()) return false
        val bySet = logs.associateBy { it.setIndex }
        return current.indices.all { i ->
            val log = bySet[i] ?: return false
            log.target >= current[i] && log.actual >= log.target
        }
    }
}
