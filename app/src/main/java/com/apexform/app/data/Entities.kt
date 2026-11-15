package com.apexform.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Bitmask meaning "shown in every swap mode of the day". */
const val ALL_MODES = 0b111

/** A training day template (e.g. Push), assigned to one or more weekdays. */
@Entity(tableName = "days")
data class WorkoutDay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    return base + (if (estimated) "*" else "") + (if (perSide) " per arm" else "")
}

fun Session.skippedSet(): Set<Long> = skippedIds.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
