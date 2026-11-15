package com.apexform.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** Single entry point to the local database for plan, sessions and logged sets. */
class WorkoutRepository(private val db: AppDatabase) {
    private val plan = db.planDao()
    private val sessions = db.sessionDao()

    val days: Flow<List<WorkoutDay>> = plan.observeDays()
    val exercises: Flow<List<Exercise>> = plan.observeExercises()
    val activeSession: Flow<Session?> = sessions.observeActive()
    val finishedSessions: Flow<List<Session>> = sessions.observeFinished()
    val allLogs: Flow<List<SetLog>> = sessions.observeAllLogs()

    // ---- Plan ------------------------------------------------------------------------------

    suspend fun ensureSeeded() = db.withTransaction {
        if (plan.getDays().isEmpty()) DefaultPlan.insertInto(plan)
    }

    /** Replaces the whole plan with the default one. Workout history is kept. */
    suspend fun resetPlan() = db.withTransaction {
        plan.clearExercises()
        plan.clearDays()
        DefaultPlan.insertInto(plan)
    }

    suspend fun getDays() = plan.getDays()
    suspend fun getDay(id: Long) = plan.getDay(id)
    suspend fun getExercises() = plan.getExercises()
    suspend fun getExercise(id: Long) = plan.getExercise(id)
    suspend fun updateDay(day: WorkoutDay) = plan.updateDay(day)

    suspend fun setSwapMode(dayId: Long, mode: Int) {
        plan.getDay(dayId)?.let { plan.updateDay(it.copy(swapMode = mode)) }
    }

    suspend fun addExercise(dayId: Long, defaultRestSec: Int): Long {
        val order = (plan.getExercises().filter { it.dayId == dayId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
        return plan.insertExercise(
            Exercise(
                dayId = dayId, name = "New exercise", targets = "10,10,10",
                restSec = defaultRestSec, sortOrder = order,
            ),
        )
    }

    suspend fun updateExercise(exercise: Exercise) = plan.updateExercise(exercise)
    suspend fun deleteExercise(exercise: Exercise) = plan.deleteExercise(exercise)

    /** Persists a new order: the list index becomes the sort order. */
    suspend fun reorder(ordered: List<Exercise>) =
        plan.updateExercises(ordered.mapIndexed { i, e -> e.copy(sortOrder = i) })

    suspend fun setTarget(exerciseId: Long, setIndex: Int, value: Int) {
        val ex = plan.getExercise(exerciseId) ?: return
        val list = ex.targetList().toMutableList()
        if (setIndex !in list.indices) return
        list[setIndex] = value.coerceAtLeast(1)
        plan.updateExercise(ex.copy(targets = list.toTargets()))
    }

    suspend fun applyTargets(exerciseId: Long, targets: List<Int>, clearEstimated: Boolean) {
        val ex = plan.getExercise(exerciseId) ?: return
        plan.updateExercise(
            ex.copy(targets = targets.toTargets(), estimated = if (clearEstimated) false else ex.estimated),
        )
    }

    suspend fun setExerciseNote(exerciseId: Long, note: String) {
        plan.getExercise(exerciseId)?.let { plan.updateExercise(it.copy(note = note)) }
    }

    // ---- Sessions --------------------------------------------------------------------------

    fun observeSession(id: Long) = sessions.observeSession(id)
    fun observeLogs(sessionId: Long) = sessions.observeLogs(sessionId)
    suspend fun getSession(id: Long) = sessions.getSession(id)
    suspend fun getLogs(sessionId: Long) = sessions.getLogs(sessionId)
    suspend fun getFinishedSessions() = sessions.getFinished()
    suspend fun getAllSessions() = sessions.getAllSessions()
    suspend fun getAllLogs() = sessions.getAllLogs()

    /** Starts a session for [day], or returns the one already in progress. */
    suspend fun startSession(day: WorkoutDay): Long = db.withTransaction {
        sessions.getActive()?.id ?: sessions.insertSession(
            Session(
                dayId = day.id,
                dayName = day.name,
                startedAt = System.currentTimeMillis(),
                swapMode = day.swapMode,
            ),
        )
    }

    suspend fun updateSession(session: Session) = sessions.updateSession(session)

    suspend fun logSet(sessionId: Long, exercise: Exercise, setIndex: Int, target: Int, actual: Int) {
        sessions.insertLog(
            SetLog(
                sessionId = sessionId,
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                setIndex = setIndex,
                target = target,
                actual = actual.coerceAtLeast(0),
                timed = exercise.timed,
                perSide = exercise.perSide,
                loggedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateLog(log: SetLog) = sessions.updateLog(log)

    suspend fun finishSession(sessionId: Long) = db.withTransaction {
        val s = sessions.getSession(sessionId) ?: return@withTransaction
        if (s.finishedAt == null) sessions.updateSession(s.copy(finishedAt = System.currentTimeMillis()))
        // The sunny-day swap is a per-day decision: go back to the standard variant afterwards.
        plan.getDay(s.dayId)?.let { if (it.swapMode != 0) plan.updateDay(it.copy(swapMode = 0)) }
    }

    suspend fun deleteSession(sessionId: Long) {
        sessions.getSession(sessionId)?.let { sessions.deleteSession(it) }
    }

    // ---- Backup ----------------------------------------------------------------------------

    suspend fun replaceAll(
        days: List<WorkoutDay>,
        exercises: List<Exercise>,
        sessionList: List<Session>,
        logs: List<SetLog>,
    ) = db.withTransaction {
        sessions.clearLogs()
        sessions.clearSessions()
        plan.clearExercises()
        plan.clearDays()
        days.forEach { plan.insertDay(it) }
        plan.insertExercises(exercises)
        sessionList.forEach { sessions.insertSession(it) }
        sessions.insertLogs(logs)
    }
}
