package com.apexform.app.data

/** A ready-made plan a user can start from. Every template is a normal, editable plan afterwards. */
data class PlanTemplate(val key: String, val title: String, val summary: String, val spec: PlanSpec)

object PlanTemplates {

    private val generalWarmUp = listOf(
        "Arm circles and shoulder rolls",
        "Hip circles and leg swings",
        "10 easy squats",
        "1 easy set of {first}",
    )

    /**
     * An exercise from the built-in library with the given targets. Numbers in templates are
     * starting points, so they are flagged as estimates and get recalibrated after a session.
     */
    private fun ex(
        name: String,
        vararg targets: Int,
        rest: Int = 90,
        optional: Boolean = false,
        superset: Boolean = false,
    ): ExerciseSpec {
        val entry = ExerciseLibrary.all.first { it.name == name }
        return ExerciseSpec(
            name = entry.name,
            cue = entry.cue,
            targets = targets.toList(),
            restSec = rest,
            type = entry.type,
            optional = optional,
            estimated = true,
            supersetWithNext = superset,
        )
    }

    private val pushDay = listOf(
        ex("Push-ups", 12, 10, 8, rest = 90),
        ex("Dips", 8, 6, 5, rest = 120),
        ex("Pike Push-ups", 8, 6, 5, rest = 90),
        ex("Lateral Raises", 12, 12, 10, rest = 60),
        ex("Overhead Triceps Extension", 12, 10, 10, rest = 60),
    )

    private val pullDay = listOf(
        ex("Pull-ups", 6, 5, 4, rest = 120),
        ex("Inverted Rows", 10, 8, 8, rest = 90),
        ex("One-arm Dumbbell Row", 10, 10, 8, rest = 75),
        ex("Rear-delt Raises", 12, 12, 10, rest = 60),
        ex("Bicep Curls", 12, 10, 10, rest = 60),
        ex("Dead Hang", 20, 20, rest = 60, optional = true),
    )

    private val legDay = listOf(
        ex("Goblet Squat", 12, 12, 10, rest = 90),
        ex("Reverse Lunges", 10, 10, 8, rest = 75),
        ex("Dumbbell Romanian Deadlift", 12, 12, 10, rest = 90),
        ex("Glute Bridge", 15, 15, 12, rest = 60),
        ex("Calf Raises", 20, 15, 15, rest = 45),
        ex("Plank", 30, 30, rest = 45),
    )

    val beginner = PlanTemplate(
        key = "beginner",
        title = "Beginner Full Body",
        summary = "3 days · Mon, Wed, Fri · one simple full-body session, mostly bodyweight",
        spec = PlanSpec(
            name = "Beginner Full Body",
            note = "The same session three times a week. Add reps before you add anything else.",
            warmUp = generalWarmUp,
            days = listOf(
                DaySpec(
                    name = "Full body",
                    weekdays = listOf(1, 3, 5),
                    exercises = listOf(
                        ex("Squats", 12, 12, 12, rest = 75),
                        ex("Incline Push-ups", 10, 8, 8, rest = 75),
                        ex("Inverted Rows", 8, 8, 6, rest = 90),
                        ex("Glute Bridge", 12, 12, 12, rest = 60),
                        ex("Plank", 20, 20, 20, rest = 45),
                        ex("Bird Dog", 8, 8, rest = 45, optional = true),
                    ),
                ),
            ),
        ),
    )

    val ppl3 = PlanTemplate(
        key = "ppl3",
        title = "Push / Pull / Legs · 3 days",
        summary = "3 days · push Mon, pull Wed, legs Fri · bodyweight and dumbbells",
        spec = PlanSpec(
            name = "Push / Pull / Legs",
            warmUp = generalWarmUp,
            days = listOf(
                DaySpec("Push", listOf(1), exercises = pushDay),
                DaySpec("Pull", listOf(3), exercises = pullDay),
                DaySpec("Legs", listOf(5), exercises = legDay),
            ),
        ),
    )

    val ppl6 = PlanTemplate(
        key = "ppl6",
        title = "Push / Pull / Legs · 6 days",
        summary = "6 days · every session twice a week, Sunday off",
        spec = PlanSpec(
            name = "Push / Pull / Legs ×2",
            note = "A lot of volume. Drop to the 3-day version if you stop recovering.",
            warmUp = generalWarmUp,
            days = listOf(
                DaySpec("Push", listOf(1, 4), exercises = pushDay),
                DaySpec("Pull", listOf(2, 5), exercises = pullDay),
                DaySpec("Legs", listOf(3, 6), exercises = legDay),
            ),
        ),
    )

    val upperLower = PlanTemplate(
        key = "upperlower",
        title = "Upper / Lower",
        summary = "4 days · upper Mon + Thu, lower Tue + Fri",
        spec = PlanSpec(
            name = "Upper / Lower",
            warmUp = generalWarmUp,
            days = listOf(
                DaySpec(
                    name = "Upper",
                    weekdays = listOf(1, 4),
                    exercises = listOf(
                        ex("Push-ups", 12, 10, 8, rest = 90),
                        ex("Inverted Rows", 10, 8, 8, rest = 90),
                        ex("Pike Push-ups", 8, 6, 5, rest = 90),
                        ex("One-arm Dumbbell Row", 10, 10, 8, rest = 75),
                        // Arms as a superset: curls, then triceps, then rest.
                        ex("Bicep Curls", 12, 10, rest = 60, superset = true),
                        ex("Overhead Triceps Extension", 12, 10, rest = 60),
                    ),
                ),
                DaySpec(
                    name = "Lower",
                    weekdays = listOf(2, 5),
                    exercises = listOf(
                        ex("Goblet Squat", 12, 12, 10, rest = 90),
                        ex("Dumbbell Romanian Deadlift", 12, 12, 10, rest = 90),
                        ex("Reverse Lunges", 10, 10, 8, rest = 75),
                        ex("Glute Bridge", 15, 15, 12, rest = 60),
                        ex("Calf Raises", 20, 15, 15, rest = 45),
                        ex("Hollow Hold", 20, 20, 20, rest = 45),
                    ),
                ),
            ),
        ),
    )

    val calisthenics = PlanTemplate(
        key = "calisthenics",
        title = "Calisthenics Basics",
        summary = "3 days · A Mon + Fri, B Wed · a bar and dip bars, no weights",
        spec = PlanSpec(
            name = "Calisthenics Basics",
            note = "Pull-ups, dips, push-ups, squats and core holds. Quality reps first.",
            warmUp = listOf("Arm circles", "Scapular pulls × 8", "Wrist prep", "1 easy set of {first}"),
            days = listOf(
                DaySpec(
                    name = "Day A",
                    weekdays = listOf(1, 5),
                    exercises = listOf(
                        ex("Pull-ups", 5, 4, 3, rest = 120),
                        ex("Dips", 6, 5, 4, rest = 120),
                        ex("Squats", 15, 15, 12, rest = 75),
                        ex("Hanging Knee Raises", 8, 8, 6, rest = 60),
                        ex("Hollow Hold", 20, 20, rest = 45),
                    ),
                ),
                DaySpec(
                    name = "Day B",
                    weekdays = listOf(3),
                    exercises = listOf(
                        ex("Chin-ups", 5, 4, 3, rest = 120),
                        ex("Push-ups", 12, 10, 8, rest = 90),
                        ex("Pike Push-ups", 6, 5, 4, rest = 90),
                        ex("Lunges", 10, 10, 8, rest = 75),
                        ex("L-sit", 10, 10, 10, rest = 60),
                        ex("Dead Hang", 20, 20, rest = 60, optional = true),
                    ),
                ),
            ),
        ),
    )

    val luka = PlanTemplate(
        key = DefaultPlan.KEY,
        title = "Luka's Push/Pull",
        summary = "4 days · push Mon + Thu, pull Tue + Fri · bars and light dumbbells",
        spec = DefaultPlan.spec,
    )

    val skiLegs = PlanTemplate(
        key = SkiLegsPlan.KEY,
        title = "Ski Legs",
        summary = "2 days · strength Wed, explosiveness + stability Sat · legs only, ski-season prep",
        spec = SkiLegsPlan.spec,
    )

    val empty = PlanTemplate(
        key = "empty",
        title = "Empty plan",
        summary = "Nothing in it yet. Add your own days and exercises.",
        spec = PlanSpec(name = "My plan"),
    )

    /** In the order they are offered. */
    val all: List<PlanTemplate> = listOf(beginner, ppl3, ppl6, upperLower, calisthenics, skiLegs, luka, empty)

    /** Templates a plan can be reset to. The empty plan has no original worth restoring. */
    fun byKey(key: String?): PlanTemplate? = all.firstOrNull { it.key == key && it.key != empty.key }
}
