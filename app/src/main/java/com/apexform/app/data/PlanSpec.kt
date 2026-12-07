package com.apexform.app.data

/**
 * A plan as plain values, without database ids. Templates, "duplicate", "reset to original",
 * import / export and sharing all go through this one shape.
 */
data class PlanSpec(
    val name: String,
    val note: String = "",
    val warmUp: List<String> = emptyList(),
    /** Weekday (ISO, Mon = 1) → label of that rest day, e.g. 3 → "Rest / easy run". */
    val restLabels: Map<Int, String> = emptyMap(),
    val days: List<DaySpec> = emptyList(),
    /** Safety card shown at the start of every workout of the plan; empty = none. */
    val safety: List<String> = emptyList(),
)

data class DaySpec(
    val name: String,
    val weekdays: List<Int> = emptyList(),
    val swapLabels: List<String> = emptyList(),
    val exercises: List<ExerciseSpec> = emptyList(),
)

data class ExerciseSpec(
    val name: String,
    val cue: String = "",
    val targets: List<Int>,
    val restSec: Int,
    val type: ExerciseType = ExerciseType.REPS,
    val optional: Boolean = false,
    val estimated: Boolean = false,
    val weightKg: Double? = null,
    /** Per-set weights; null entries fall back to [weightKg]. */
    val setWeights: List<Double?> = emptyList(),
    val supersetWithNext: Boolean = false,
    val modes: Int = ALL_MODES,
    /** Personal note. Kept when duplicating, never exported or shared. */
    val note: String = "",
)

fun ExerciseSpec.toExercise(dayId: Long, sortOrder: Int) = Exercise(
    dayId = dayId,
    name = name,
    cue = cue,
    targets = targets.toTargets(),
    restSec = restSec,
    estimated = estimated,
    optional = optional,
    timed = type.timed,
    perSide = type.perSide,
    weightKg = weightKg,
    modes = modes,
    sortOrder = sortOrder,
    note = note,
    setWeights = encodeSetWeights(setWeights),
    supersetWithNext = supersetWithNext,
)

fun Exercise.toSpec() = ExerciseSpec(
    name = name,
    cue = cue,
    targets = targetList(),
    restSec = restSec,
    type = type,
    optional = optional,
    estimated = estimated,
    weightKg = weightKg,
    setWeights = decodeSetWeights(setWeights),
    supersetWithNext = supersetWithNext,
    modes = modes,
    note = note,
)

/** "5,,7.5" ↔ [5.0, null, 7.5]. An all-empty list is stored as "". */
fun encodeSetWeights(weights: List<Double?>): String =
    if (weights.all { it == null }) "" else weights.joinToString(",") { it?.let(::formatNumber).orEmpty() }

fun decodeSetWeights(text: String): List<Double?> =
    if (text.isBlank()) emptyList() else text.split(',').map { it.trim().toDoubleOrNull() }

fun encodeRestLabels(labels: Map<Int, String>): String =
    if (labels.values.all { it.isBlank() }) "" else (1..7).joinToString("|") { labels[it]?.trim().orEmpty() }

fun decodeRestLabels(text: String): Map<Int, String> =
    text.split('|').mapIndexedNotNull { i, label -> label.trim().takeIf { it.isNotEmpty() }?.let { (i + 1) to it } }.toMap()

/** 5.0 → "5", 7.5 → "7.5". */
fun formatNumber(value: Double): String {
    val rounded = Math.round(value * 100) / 100.0
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
}
