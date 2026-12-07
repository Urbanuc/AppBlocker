package com.apexform.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Bitmask meaning "shown in every swap mode of the day". */
const val ALL_MODES = 0b111

/** A training plan: a set of workout days with a weekly schedule. Exactly one plan is active. */
@Entity(tableName = "plans")
data class Plan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val active: Boolean = false,
    /** Key of the template this plan was created from; enables "Reset to original". */
    val templateKey: String? = null,
    /** Warm-up checklist, one item per line. "{first}" stands for the day's first exercise. Empty = none. */
    val warmUp: String = "",
    /** Labels of rest days: 7 entries (Mon … Sun) separated by '|'. A blank entry means plain "Rest". */
    val restLabels: String = "",
    val createdAt: Long = 0,
    /** Safety card shown before every workout of this plan, one rule per line. Empty = none. */
    val safetyNote: String = "",
    /** The user ticked "don't show again" on the safety card. */
    val safetyDismissed: Boolean = false,
)

/** A workout day of a plan (e.g. Push), assigned to zero or more weekdays. */
@Entity(tableName = "days", indices = [Index("planId")])
data class WorkoutDay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long = 0,
    val name: String,
    /** ISO weekday numbers (Mon = 1 … Sun = 7), comma separated. */
    val weekdays: String,
    /** Optional swap variants, '|' separated. Index 0 is the standard one. Empty = no swap toggle. */
    val swapLabels: String = "",
    /** Currently selected swap variant. */
    val swapMode: Int = 0,
    val sortOrder: Int = 0,
)

@Entity(tableName = "exercises", indices = [Index("dayId")])
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val name: String,
    val cue: String = "",
    /** Target reps (or seconds when [timed]) per set, comma separated. */
    val targets: String,
    val restSec: Int,
    /** Numbers are an estimate (shown with *) until recalibrated. */
    val estimated: Boolean = false,
    val optional: Boolean = false,
    /** Timed hold: targets are seconds and the set runs its own countdown. */
    val timed: Boolean = false,
    val perSide: Boolean = false,
    val weightKg: Double? = null,
    /** Bitmask of the day's swap modes this exercise appears in. */
    val modes: Int = ALL_MODES,
    val sortOrder: Int = 0,
    val note: String = "",
    /** Optional weight per set in kg, comma separated; a blank entry falls back to [weightKg]. */
    val setWeights: String = "",
    /** Alternate sets with the next exercise and only rest after that one. */
    val supersetWithNext: Boolean = false,
)

/** An exercise the user added to the library themselves. Built-in ones live in code. */
@Entity(tableName = "custom_exercises")
data class CustomExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cue: String = "",
    val timed: Boolean = false,
    val perSide: Boolean = false,
    val category: String = "Custom",
)

@Entity(tableName = "sessions")
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val dayName: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val note: String = "",
    val swapMode: Int = 0,
    val warmupDone: Boolean = false,
    /** Exercise ids skipped in this session, comma separated. */
    val skippedIds: String = "",
    /** Plan the workout was done in. The name is kept so history survives deleting the plan. */
    val planId: Long? = null,
    val planName: String = "",
)

@Entity(
    tableName = "set_logs",
    foreignKeys = [
        ForeignKey(
            entity = Session::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId", "exerciseId", "setIndex"], unique = true),
        Index("exerciseId"),
    ],
)
data class SetLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val setIndex: Int,
    val target: Int,
    val actual: Int,
    val timed: Boolean = false,
    val perSide: Boolean = false,
    val loggedAt: Long,
    /** Weight used for this set, if the plan had one. */
    val weightKg: Double? = null,
    /**
     * Per-side sets record both sides; [actual] is then the weaker side, which is what the
     * target and the progress charts compare against. Null for other sets and older logs.
     */
    val leftActual: Int? = null,
    val rightActual: Int? = null,
)

// ---- Small helpers on the models -------------------------------------------------------------

fun WorkoutDay.weekdayList(): List<Int> = weekdays.split(',').mapNotNull { it.trim().toIntOrNull() }

fun WorkoutDay.swapOptions(): List<String> =
    if (swapLabels.isBlank()) emptyList() else swapLabels.split('|')

fun Exercise.targetList(): List<Int> = targets.split(',').mapNotNull { it.trim().toIntOrNull() }

fun Exercise.inMode(mode: Int): Boolean = modes and (1 shl mode) != 0

fun List<Int>.toTargets(): String = joinToString(",")

/** "18/15/13/11", "8/6/5*", "15/13/12* per arm" or "2 × 20 s". */
fun Exercise.targetsLabel(): String {
    val list = targetList()
    val base = if (timed && list.isNotEmpty() && list.distinct().size == 1) {
        "${list.size} × ${list.first()} s"
    } else {
        list.joinToString("/") + if (timed) " s" else ""
    }
    return base + (if (estimated) "*" else "") + (if (perSide) " per side" else "")
}

enum class ExerciseType(val label: String, val timed: Boolean, val perSide: Boolean) {
    REPS("Reps", timed = false, perSide = false),
    PER_SIDE("Reps per side", timed = false, perSide = true),
    TIMED("Timed hold", timed = true, perSide = false),
    TIMED_PER_SIDE("Timed per side", timed = true, perSide = true),
    ;

    companion object {
        fun of(timed: Boolean, perSide: Boolean): ExerciseType = entries.first { it.timed == timed && it.perSide == perSide }
    }
}

val Exercise.type: ExerciseType
    get() = ExerciseType.of(timed, perSide)

/** "L 8 · R 7" for a per-side log, otherwise just the number. */
fun SetLog.resultLabel(): String =
    if (leftActual != null && rightActual != null) "L $leftActual · R $rightActual" else "$actual"

/** Weight of one set: its own entry in [Exercise.setWeights], else the exercise weight, else none. */
fun Exercise.weightFor(setIndex: Int): Double? =
    setWeights.split(',').getOrNull(setIndex)?.trim()?.toDoubleOrNull() ?: weightKg

/** True when at least one set has its own weight. */
fun Exercise.hasSetWeights(): Boolean = setWeights.split(',').any { it.trim().toDoubleOrNull() != null }

/** Warm-up checklist of a plan with "{first}" filled in. Empty when the plan has none. */
fun Plan.warmUpItems(firstExercise: String?): List<String> =
    warmUp.lines().map { it.trim() }.filter { it.isNotEmpty() }
        .map { it.replace("{first}", firstExercise ?: "the first exercise") }

/** Safety rules of a plan, one per line; empty when it has none. */
fun Plan.safetyLines(): List<String> = safetyNote.lines().map { it.trim() }.filter { it.isNotEmpty() }

/** Label for a weekday (ISO, Mon = 1) without a workout. */
fun Plan.restLabel(weekday: Int): String =
    restLabels.split('|').getOrNull(weekday - 1)?.trim().orEmpty().ifEmpty { "Rest" }

fun Session.skippedSet(): Set<Long> = skippedIds.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
