package com.apexform.app.data

/** One entry of the exercise library: a name with a sensible default type, cue and starting number. */
data class LibraryExercise(
    val name: String,
    val cue: String,
    val category: String,
    val equipment: String = BODYWEIGHT,
    val type: ExerciseType = ExerciseType.REPS,
    /** Starting reps (or seconds for holds) per set; an estimate the app offers to recalibrate. */
    val start: Int = 10,
    /** Set for entries the user created; lets them be removed from the library again. */
    val custom: CustomExercise? = null,
) {
    /** A new plan exercise from this entry: three equal sets, flagged as an estimate. */
    fun toSpec(restSec: Int) = ExerciseSpec(
        name = name,
        cue = cue,
        targets = List(3) { start },
        restSec = restSec,
        type = type,
        estimated = true,
    )

    companion object {
        const val BODYWEIGHT = "Bodyweight"
        const val DUMBBELL = "Dumbbell"
        const val BAR = "Bar"
    }
}

fun CustomExercise.toLibrary() = LibraryExercise(
    name = name,
    cue = cue,
    category = ExerciseLibrary.CUSTOM,
    equipment = "",
    type = ExerciseType.of(timed, perSide),
    start = if (timed) 20 else 10,
    custom = this,
)

/** Built-in library of common bodyweight and dumbbell exercises. */
object ExerciseLibrary {
    const val PUSH = "Push"
    const val PULL = "Pull"
    const val LEGS = "Legs"
    const val CORE = "Core"
    const val FULL = "Full body"
    const val CUSTOM = "Mine"

    val categories = listOf(PUSH, PULL, LEGS, CORE, FULL)

    private val B = LibraryExercise.BODYWEIGHT
    private val D = LibraryExercise.DUMBBELL
    private val BAR = LibraryExercise.BAR
    private val SIDE = ExerciseType.PER_SIDE
    private val HOLD = ExerciseType.TIMED
    private val HOLD_SIDE = ExerciseType.TIMED_PER_SIDE

    val all: List<LibraryExercise> = listOf(
        // ---- Push ----
        LibraryExercise("Push-ups", "Body in one line, chest to the floor", PUSH, start = 10),
        LibraryExercise("Knee Push-ups", "Knees down, hips forward", PUSH, start = 10),
        LibraryExercise("Incline Push-ups", "Hands on a bench or table", PUSH, start = 12),
        LibraryExercise("Decline Push-ups", "Feet on a chair", PUSH, start = 8),
        LibraryExercise("Diamond Push-ups", "Hands together under the chest", PUSH, start = 6),
        LibraryExercise("Wide Push-ups", "Hands wider than shoulders", PUSH, start = 10),
        LibraryExercise("Deficit Push-ups", "On push-up bars, chest below hands", PUSH, start = 8),
        LibraryExercise("Pike Push-ups", "Hips high, head between the hands", PUSH, start = 6),
        LibraryExercise("Archer Push-ups", "Shift over one arm, other arm straight", PUSH, type = SIDE, start = 4),
        LibraryExercise("Dips", "Lean forward a little, shoulders down", PUSH, BAR, start = 6),
        LibraryExercise("Bench Dips", "Hands on a bench behind you", PUSH, start = 10),
        LibraryExercise("Plank-to-push-up", "Forearms to hands and back, hips still", PUSH, start = 8),
        LibraryExercise("Dumbbell Floor Press", "Elbows at 45°, press straight up", PUSH, D, start = 10),
        LibraryExercise("Dumbbell Shoulder Press", "Ribs down, press overhead", PUSH, D, start = 10),
        LibraryExercise("Lateral Raises", "Lead with the elbows, to shoulder height", PUSH, D, start = 12),
        LibraryExercise("Front Raises", "Straight arms to eye level", PUSH, D, start = 12),
        LibraryExercise("Dumbbell Chest Fly", "Slight bend in the elbows, open wide", PUSH, D, start = 10),
        LibraryExercise("Overhead Triceps Extension", "Elbows point up, lower slowly", PUSH, D, start = 10),
        LibraryExercise("Kickbacks", "Upper arm still, straighten the elbow", PUSH, D, start = 12),

        // ---- Pull ----
        LibraryExercise("Pull-ups", "Overhand grip, chest to the bar", PULL, BAR, start = 5),
        LibraryExercise("Chin-ups", "Underhand grip, chin over the bar", PULL, BAR, start = 5),
        LibraryExercise("Negative Pull-ups", "Jump up, lower for 5 seconds", PULL, BAR, start = 4),
        LibraryExercise("Inverted Rows", "Under a bar or table, body straight", PULL, BAR, start = 10),
        LibraryExercise("Scapular Pulls", "Hang, pull shoulders down, arms straight", PULL, BAR, start = 8),
        LibraryExercise("Dead Hang", "Relaxed hang, active shoulders", PULL, BAR, HOLD, start = 20),
        LibraryExercise("Isometric Row Hold", "Hold the top of a row", PULL, BAR, HOLD, start = 20),
        LibraryExercise("Reverse Snow Angels", "Face down, sweep straight arms", PULL, start = 12),
        LibraryExercise("Superman", "Lift chest and legs, pause at the top", PULL, start = 12),
        LibraryExercise("One-arm Dumbbell Row", "Flat back, pull to the hip", PULL, D, SIDE, start = 10),
        LibraryExercise("Bent-over Dumbbell Row", "Hinge at the hips, both arms", PULL, D, start = 10),
        LibraryExercise("Rear-delt Raises", "Hinged forward, raise to the sides", PULL, D, start = 12),
        LibraryExercise("Bicep Curls", "Elbows at your sides, no swing", PULL, D, start = 12),
        LibraryExercise("Hammer Curls", "Palms face each other", PULL, D, start = 12),
        LibraryExercise("Concentration Curls", "Elbow on the inner thigh", PULL, D, SIDE, start = 10),
        LibraryExercise("Dumbbell Shrugs", "Shoulders straight up, pause", PULL, D, start = 15),

        // ---- Legs ----
        LibraryExercise("Squats", "Hips back and down, knees over toes", LEGS, start = 15),
        LibraryExercise("Jump Squats", "Land softly, straight into the next", LEGS, start = 10),
        LibraryExercise("Lunges", "Long step, back knee to the floor", LEGS, type = SIDE, start = 10),
        LibraryExercise("Reverse Lunges", "Step back, front heel stays down", LEGS, type = SIDE, start = 10),
        LibraryExercise("Bulgarian Split Squats", "Back foot on a chair", LEGS, type = SIDE, start = 8),
        LibraryExercise("Step-ups", "Push through the top leg only", LEGS, type = SIDE, start = 10),
        LibraryExercise("Cossack Squats", "Sink to one side, other leg straight", LEGS, type = SIDE, start = 6),
        LibraryExercise("Pistol Squats", "One leg, hold on to something if needed", LEGS, type = SIDE, start = 3),
        LibraryExercise("Glute Bridge", "Squeeze at the top, ribs down", LEGS, start = 15),
        LibraryExercise("Single-leg Glute Bridge", "Hips level, one foot up", LEGS, type = SIDE, start = 10),
        LibraryExercise("Calf Raises", "Full range, pause at the top", LEGS, start = 20),
        LibraryExercise("Wall Sit", "Thighs parallel, back flat on the wall", LEGS, type = HOLD, start = 30),
        LibraryExercise("Goblet Squat", "Dumbbell at the chest, elbows inside knees", LEGS, D, start = 12),
        LibraryExercise("Dumbbell Romanian Deadlift", "Soft knees, push the hips back", LEGS, D, start = 12),
        LibraryExercise("Dumbbell Lunges", "Dumbbells at your sides", LEGS, D, SIDE, start = 8),
        LibraryExercise("Dumbbell Calf Raises", "Slow down, quick up", LEGS, D, start = 15),
        LibraryExercise("Single-leg Romanian Deadlift", "Flat back, standing knee slightly bent", LEGS, type = SIDE, start = 8),
        LibraryExercise("Lateral Lunge", "Sit back into the bent leg, other leg straight, feet flat", LEGS, type = SIDE, start = 8),
        LibraryExercise("Nordic Hamstring Curl", "Feet hooked, lower as slowly as you can, catch with your hands", LEGS, start = 5),
        LibraryExercise("Single-leg Calf Raise", "2 s up, 3 s down, hold a wall for balance", LEGS, type = SIDE, start = 12),
        LibraryExercise("Tibialis Raise", "Back against a wall, lift toes toward shins", LEGS, start = 15),
        LibraryExercise("Skater Jumps", "Land softly on a bent knee and hold 1 s", LEGS, type = SIDE, start = 8),
        LibraryExercise("Line Hops", "Quick, light hops side to side, feet together", LEGS, type = HOLD, start = 20),
        LibraryExercise("Single-leg Balance", "On a folded towel; eyes closed to make it harder", LEGS, type = HOLD_SIDE, start = 30),
        LibraryExercise("Y-balance Reach", "Reach forward, to the side and behind, light toe tap", LEGS, type = SIDE, start = 6),

        // ---- Core ----
        LibraryExercise("Plank", "Forearms, squeeze glutes, no sagging", CORE, type = HOLD, start = 30),
        LibraryExercise("Side Plank", "Hips high, one line head to feet", CORE, type = HOLD_SIDE, start = 20),
        LibraryExercise("Copenhagen Plank", "Top leg on a bench, start with the knee on it, hips up", CORE, type = HOLD_SIDE, start = 20),
        LibraryExercise("Hollow Hold", "Lower back pressed into the floor", CORE, type = HOLD, start = 20),
        LibraryExercise("L-sit", "On bars or the floor, legs straight", CORE, type = HOLD, start = 10),
        LibraryExercise("Crunches", "Ribs to hips, neck relaxed", CORE, start = 15),
        LibraryExercise("Sit-ups", "Roll up, no pulling on the neck", CORE, start = 12),
        LibraryExercise("Leg Raises", "Lying, lower slowly, back stays flat", CORE, start = 10),
        LibraryExercise("Hanging Knee Raises", "No swing, knees to the chest", CORE, BAR, start = 8),
        LibraryExercise("Russian Twists", "Lean back, rotate the shoulders", CORE, start = 20),
        LibraryExercise("Bicycle Crunches", "Elbow to the opposite knee, slow", CORE, start = 20),
        LibraryExercise("Mountain Climbers", "Hips low, quick knees", CORE, start = 20),
        LibraryExercise("Flutter Kicks", "Small kicks, lower back down", CORE, start = 20),
        LibraryExercise("Dead Bug", "Opposite arm and leg, back flat", CORE, type = SIDE, start = 8),
        LibraryExercise("Bird Dog", "Opposite arm and leg, hips square", CORE, type = SIDE, start = 8),

        // ---- Full body ----
        LibraryExercise("Burpees", "Chest to the floor, jump at the top", FULL, start = 8),
        LibraryExercise("Jumping Jacks", "Light on the feet", FULL, start = 30),
        LibraryExercise("Bear Crawl", "Knees just off the floor", FULL, type = HOLD, start = 20),
    )

    /** Case-insensitive search over name, cue, category and equipment. */
    fun search(entries: List<LibraryExercise>, query: String, category: String?): List<LibraryExercise> {
        val words = query.trim().lowercase().split(' ').filter { it.isNotBlank() }
        return entries.filter { e ->
            (category == null || e.category == category) && words.all { w ->
                e.name.lowercase().contains(w) || e.cue.lowercase().contains(w) ||
                    e.category.lowercase().contains(w) || e.equipment.lowercase().contains(w)
            }
        }
    }
}
