package com.apexform.app.data

/**
 * The plan the app ships with. Mon + Thu = Push, Tue + Fri = Pull, everything else is rest.
 * Exercises flagged [Exercise.estimated] are the ones marked with * in the original plan.
 */
object DefaultPlan {

    const val SWAP_STANDARD = 0
    const val SWAP_PULL_UPS = 1
    const val SWAP_CHIN_UPS = 2

    private const val STANDARD_ONLY = 0b001
    private const val PULL_UPS_ONLY = 0b010
    private const val CHIN_UPS_ONLY = 0b100
    private const val NOT_CHIN_UPS = 0b011

    val warmUp = listOf(
        "Arm circles",
        "Scapular squeezes × 10",
        "Wrist prep",
    )

    /** Label for a weekday (ISO, Mon = 1) that has no workout assigned. */
    fun restLabel(weekday: Int): String = if (weekday == 3) "Rest / easy run" else "Rest"

    suspend fun insertInto(dao: PlanDao) {
        val pushId = dao.insertDay(WorkoutDay(name = "Push", weekdays = "1,4", sortOrder = 0))
        val pullId = dao.insertDay(
            WorkoutDay(
                name = "Pull",
                weekdays = "2,5",
                swapLabels = "Standard|Pull-ups|Chin-ups",
                sortOrder = 1,
            ),
        )
        dao.insertExercises(push(pushId) + pull(pullId))
    }

    private fun push(dayId: Long) = listOf(
        Exercise(
            dayId = dayId, name = "Deficit Push-ups", cue = "On push-up bars, chest below hands",
            targets = "18,15,13,11", restSec = 120,
        ),
        Exercise(
            dayId = dayId, name = "Dips", cue = "Lean forward ~30°",
            targets = "9,8,6,5", restSec = 120,
        ),
        Exercise(
            dayId = dayId, name = "Pike Push-ups", cue = "Hands on push-up bars",
            targets = "8,6,5", restSec = 90, estimated = true,
        ),
        Exercise(
            dayId = dayId, name = "Overhead Triceps Extension", cue = "3 s lowering",
            targets = "12,10,9", restSec = 90, estimated = true, weightKg = 5.0,
        ),
        Exercise(
            dayId = dayId, name = "Plank-to-push-up", cue = "Finisher",
            targets = "8,8", restSec = 60,
        ),
        Exercise(
            dayId = dayId, name = "Kickbacks", cue = "",
            targets = "12,10", restSec = 60, estimated = true, optional = true, weightKg = 5.0,
        ),
    ).mapIndexed { i, e -> e.copy(sortOrder = i) }

    private fun pull(dayId: Long) = listOf(
        Exercise(
            dayId = dayId, name = "Inverted Rows", cue = "Under dip bars or a table",
            targets = "16,13,11,10", restSec = 120, estimated = true, modes = STANDARD_ONLY,
        ),
        Exercise(
            dayId = dayId, name = "Pull-ups", cue = "Sunny-day swap for Inverted Rows",
            targets = "8,6,5", restSec = 120, estimated = true, modes = PULL_UPS_ONLY,
        ),
        Exercise(
            dayId = dayId, name = "Chin-ups", cue = "Sunny-day swap, curls are skipped",
            targets = "9,7,5", restSec = 120, estimated = true, modes = CHIN_UPS_ONLY,
        ),
        Exercise(
            dayId = dayId, name = "One-arm Dumbbell Row", cue = "3 s lowering",
            targets = "15,13,12", restSec = 90, estimated = true, perSide = true, weightKg = 5.0,
        ),
        Exercise(
            dayId = dayId, name = "Rear-delt Raises", cue = "Or Reverse Snow Angels",
            targets = "18,15,13", restSec = 75, estimated = true, weightKg = 2.0,
        ),
        Exercise(
            dayId = dayId, name = "Bicep Curls", cue = "",
            targets = "18,15,13", restSec = 90, estimated = true, weightKg = 5.0, modes = NOT_CHIN_UPS,
        ),
        Exercise(
            dayId = dayId, name = "Isometric Row Hold", cue = "Finisher",
            targets = "20,20", restSec = 60, timed = true,
        ),
    ).mapIndexed { i, e -> e.copy(sortOrder = i) }
}
