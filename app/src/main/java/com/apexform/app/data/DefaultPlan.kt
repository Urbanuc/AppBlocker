package com.apexform.app.data

/**
 * "Luka's Plan": the plan the first version of the app shipped with. Mon + Thu = Push,
 * Tue + Fri = Pull, everything else is rest. Exercises flagged `estimated` are the ones marked
 * with * in the original plan.
 *
 * It is what an existing install is migrated to, what "Reset to original" restores, and one of the
 * templates a new user can pick. It is never preloaded on a fresh install.
 */
object DefaultPlan {

    const val KEY = "luka"
    const val NAME = "Luka's Plan"

    const val SWAP_STANDARD = 0
    const val SWAP_PULL_UPS = 1
    const val SWAP_CHIN_UPS = 2

    private const val STANDARD_ONLY = 0b001
    private const val PULL_UPS_ONLY = 0b010
    private const val CHIN_UPS_ONLY = 0b100
    private const val NOT_CHIN_UPS = 0b011

    /** "{first}" is replaced by the first exercise of the day when the checklist is shown. */
    val warmUp = listOf(
        "Arm circles",
        "Scapular squeezes × 10",
        "Wrist prep",
        "1 easy set of {first}",
    )

    val restLabels = mapOf(3 to "Rest / easy run")

    val spec: PlanSpec
        get() = PlanSpec(
            name = NAME,
            warmUp = warmUp,
            restLabels = restLabels,
            days = listOf(
                DaySpec(name = "Push", weekdays = listOf(1, 4), exercises = push),
                DaySpec(
                    name = "Pull",
                    weekdays = listOf(2, 5),
                    swapLabels = listOf("Standard", "Pull-ups", "Chin-ups"),
                    exercises = pull,
                ),
            ),
        )

    private val push = listOf(
        ExerciseSpec(
            name = "Deficit Push-ups", cue = "On push-up bars, chest below hands",
            targets = listOf(18, 15, 13, 11), restSec = 120,
        ),
        ExerciseSpec(
            name = "Dips", cue = "Lean forward ~30°",
            targets = listOf(9, 8, 6, 5), restSec = 120,
        ),
        ExerciseSpec(
            name = "Pike Push-ups", cue = "Hands on push-up bars",
            targets = listOf(8, 6, 5), restSec = 90, estimated = true,
        ),
        ExerciseSpec(
            name = "Overhead Triceps Extension", cue = "3 s lowering",
            targets = listOf(12, 10, 9), restSec = 90, estimated = true, weightKg = 5.0,
        ),
        ExerciseSpec(
            name = "Plank-to-push-up", cue = "Finisher",
            targets = listOf(8, 8), restSec = 60,
        ),
        ExerciseSpec(
            name = "Kickbacks", cue = "",
            targets = listOf(12, 10), restSec = 60, estimated = true, optional = true, weightKg = 5.0,
        ),
    )

    private val pull = listOf(
        ExerciseSpec(
            name = "Inverted Rows", cue = "Under dip bars or a table",
            targets = listOf(16, 13, 11, 10), restSec = 120, estimated = true, modes = STANDARD_ONLY,
        ),
        ExerciseSpec(
            name = "Pull-ups", cue = "Sunny-day swap for Inverted Rows",
            targets = listOf(8, 6, 5), restSec = 120, estimated = true, modes = PULL_UPS_ONLY,
        ),
        ExerciseSpec(
            name = "Chin-ups", cue = "Sunny-day swap, curls are skipped",
            targets = listOf(9, 7, 5), restSec = 120, estimated = true, modes = CHIN_UPS_ONLY,
        ),
        ExerciseSpec(
            name = "One-arm Dumbbell Row", cue = "3 s lowering",
            targets = listOf(15, 13, 12), restSec = 90, estimated = true,
            type = ExerciseType.PER_SIDE, weightKg = 5.0,
        ),
        ExerciseSpec(
            name = "Rear-delt Raises", cue = "Or Reverse Snow Angels",
            targets = listOf(18, 15, 13), restSec = 75, estimated = true, weightKg = 2.0,
        ),
        ExerciseSpec(
            name = "Bicep Curls", cue = "",
            targets = listOf(18, 15, 13), restSec = 90, estimated = true, weightKg = 5.0, modes = NOT_CHIN_UPS,
        ),
        ExerciseSpec(
            name = "Isometric Row Hold", cue = "Finisher",
            targets = listOf(20, 20), restSec = 60, type = ExerciseType.TIMED,
        ),
    )
}
