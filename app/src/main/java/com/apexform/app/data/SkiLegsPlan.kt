package com.apexform.app.data

/**
 * "Ski Legs": a legs-only plan for the ski season. Two days, A (strength) and B (explosiveness and
 * stability), with a rest day in between. Built in: added to existing installs by MIGRATION_2_3,
 * to new installs when the database is created, and offered as a template.
 */
object SkiLegsPlan {

    const val KEY = "skilegs"
    const val NAME = "Ski Legs"

    private val SIDE = ExerciseType.PER_SIDE
    private val TIMED = ExerciseType.TIMED
    private val TIMED_SIDE = ExerciseType.TIMED_PER_SIDE

    private fun ex(name: String, sets: Int, target: Int, rest: Int, tip: String, type: ExerciseType = ExerciseType.REPS) =
        ExerciseSpec(name = name, cue = tip, targets = List(sets) { target }, restSec = rest, type = type)

    val spec: PlanSpec
        get() = PlanSpec(
            name = NAME,
            note = "Do Day A and Day B on separate days, with at least one rest day in between.",
            warmUp = listOf(
                "Jumping in place – 1 min",
                "Leg swings – 10 front/back + 10 side/side per leg",
                "Bodyweight squats – 10",
                "Lunges – 5 per leg",
            ),
            safety = listOf(
                "Stop right away if you feel SHARP pain in your knee or ankle. Burning muscles are fine.",
                "Land softly on every jump, knees out over toes, never caving in.",
                "Get the movement right first, then add reps or jump higher.",
            ),
            days = listOf(
                DaySpec(
                    name = "Day A – Strength",
                    weekdays = listOf(3),
                    exercises = listOf(
                        ex("Bulgarian split squat", 3, 8, 90, "Back foot on a chair. Front knee over toes, don't let it cave in.", SIDE),
                        ex("Single-leg Romanian deadlift", 3, 8, 90, "Flat back, standing knee slightly bent. Add the 5 kg dumbbell when easy.", SIDE),
                        ex("Lateral lunge", 3, 8, 60, "Sit back into the bent leg, other leg straight, both feet flat.", SIDE),
                        ex("Wall sit", 3, 40, 60, "Thighs parallel to the floor, knees above ankles.", TIMED),
                        ex(
                            "Nordic hamstring curl", 3, 5, 120,
                            "Feet hooked under a couch or held by someone. Lower as slowly as you can (3–5 s), " +
                                "catch with your hands, push back up.",
                        ),
                        ex("Single-leg calf raise", 3, 12, 45, "2 s up, 3 s down. Hold a wall for balance.", SIDE),
                        ex("Tibialis raise", 3, 15, 45, "Back against a wall, feet ~30 cm out, lift toes toward shins."),
                    ),
                ),
                DaySpec(
                    name = "Day B – Explosiveness + Stability",
                    weekdays = listOf(6),
                    exercises = listOf(
                        ex("Skater jumps", 3, 8, 60, "Land softly on a bent knee and hold the landing 1 s.", SIDE),
                        ex("Squat jumps", 3, 6, 90, "Jump high, land soft, knees out over toes."),
                        ex("Line hops (side to side)", 3, 20, 45, "Quick, light hops over a line, feet together.", TIMED),
                        ex("Single-leg balance on a folded towel", 3, 30, 30, "Sets 1–2 eyes open, set 3 eyes closed.", TIMED_SIDE),
                        ex(
                            "Single-leg balance reaches (Y-balance)", 3, 6, 30,
                            "Reach the free foot forward, to the side and behind, light toe tap each time.", SIDE,
                        ),
                        ex("Copenhagen plank", 3, 20, 60, "Start with your knee on a chair/bench (short version). Keep hips up.", TIMED_SIDE),
                        ex("Side plank", 3, 30, 45, "Straight line from head to feet, hips don't sag.", TIMED_SIDE),
                    ),
                ),
            ),
        )
}
