package com.apexform.app.domain

import com.apexform.app.data.Exercise
import com.apexform.app.data.SetLog
import com.apexform.app.data.targetList

/** One set of one exercise, in workout order. */
data class WorkoutStep(
    val exercise: Exercise,
    val setIndex: Int,
    val target: Int,
    val log: SetLog?,
    /** Rest after this set. 0 inside a superset, where the partner exercise follows immediately. */
    val restAfterSec: Int = exercise.restSec,
    /** Name of the exercise this one is supersetted with, if any. */
    val supersetWith: String? = null,
)

/** Turns the exercises of a workout day into the ordered list of sets to do. */
object WorkoutSteps {

    /**
     * Exercises are done one after the other, all sets of one before the next. Exercises linked by
     * "superset with next" form a group whose sets alternate (A1, B1, A2, B2 …) with no rest inside
     * a round; the rest comes after the last exercise of the round.
     *
     * @param exercises the day's exercises for the chosen variant
     * @param skipped exercise ids skipped in this session: their unlogged sets are left out
     */
    fun build(exercises: List<Exercise>, logs: List<SetLog>, skipped: Set<Long>): List<WorkoutStep> {
        val byKey = logs.associateBy { it.exerciseId to it.setIndex }
        fun present(ex: Exercise, set: Int) = !(ex.id in skipped && byKey[ex.id to set] == null)

        val steps = mutableListOf<WorkoutStep>()
        for (group in groups(exercises.sortedBy { it.sortOrder })) {
            val rounds = group.maxOf { it.targetList().size }
            for (round in 0 until rounds) {
                val inRound = group.filter { round < it.targetList().size && present(it, round) }
                inRound.forEachIndexed { i, ex ->
                    val last = i == inRound.lastIndex
                    steps += WorkoutStep(
                        exercise = ex,
                        setIndex = round,
                        target = ex.targetList()[round],
                        log = byKey[ex.id to round],
                        // Inside a round the partner follows at once; the last one rests as planned.
                        restAfterSec = if (last) ex.restSec else 0,
                        supersetWith = if (group.size > 1) group.filter { it.id != ex.id }.joinToString(" + ") { it.name } else null,
                    )
                }
            }
        }
        return steps
    }

    /** Splits the ordered exercises into superset groups; a plain exercise is a group of one. */
    private fun groups(ordered: List<Exercise>): List<List<Exercise>> {
        val groups = mutableListOf<MutableList<Exercise>>()
        var linkToPrevious = false
        for (ex in ordered) {
            if (linkToPrevious && groups.isNotEmpty()) groups.last() += ex else groups += mutableListOf(ex)
            linkToPrevious = ex.supersetWithNext
        }
        return groups
    }
}
