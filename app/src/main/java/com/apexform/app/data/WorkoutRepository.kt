package com.apexform.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** Single entry point to the local database for plans, sessions and logged sets. */
class WorkoutRepository(private val db: AppDatabase) {
    private val plan = db.planDao()
    private val sessions = db.sessionDao()

    val plans: Flow<List<Plan>> = plan.observePlans()
    val activePlan: Flow<Plan?> = plan.observeActivePlan()

    /** Workout days of the active plan: what Today, reminders and the streak follow. */
    val activeDays: Flow<List<WorkoutDay>> = plan.observeActiveDays()
    val allDays: Flow<List<WorkoutDay>> = plan.observeAllDays()
    val exercises: Flow<List<Exercise>> = plan.observeExercises()
    val customExercises: Flow<List<CustomExercise>> = plan.observeCustomExercises()

    val activeSession: Flow<Session?> = sessions.observeActive()
    val finishedSessions: Flow<List<Session>> = sessions.observeFinished()
    val allLogs: Flow<List<SetLog>> = sessions.observeAllLogs()

    // ---- Plans -----------------------------------------------------------------------------

    fun observePlan(id: Long) = plan.observePlan(id)
    suspend fun getPlans() = plan.getPlans()
    suspend fun getPlan(id: Long) = plan.getPlan(id)
    suspend fun getActivePlan() = plan.getActivePlan()

    /**
     * Creates a plan from [spec]. The very first plan becomes active by itself; otherwise only
     * when [active] is set. History is never touched.
     */
    suspend fun createPlan(spec: PlanSpec, active: Boolean = false, templateKey: String? = null): Long =
        db.withTransaction {
            val id = plan.insertPlan(
                Plan(
                    name = spec.name.trim().ifBlank { "My plan" },
                    note = spec.note.trim(),
                    templateKey = templateKey,
                    warmUp = spec.warmUp.joinToString("\n"),
                    restLabels = encodeRestLabels(spec.restLabels),
                    createdAt = System.currentTimeMillis(),
                    safetyNote = spec.safety.joinToString("\n"),
                ),
            )
            insertDays(id, spec.days)
            if (active || plan.getActivePlan() == null) plan.setActivePlan(id)
            id
        }

    private suspend fun insertDays(planId: Long, days: List<DaySpec>) {
        days.forEachIndexed { i, d ->
            val dayId = plan.insertDay(
                WorkoutDay(
                    planId = planId,
                    name = d.name,
                    weekdays = d.weekdays.joinToString(","),
                    swapLabels = d.swapLabels.joinToString("|"),
                    sortOrder = i,
                ),
            )
            plan.insertExercises(d.exercises.mapIndexed { j, e -> e.toExercise(dayId, j) })
        }
    }

    /** The plan as plain values, e.g. to duplicate, export or share it. */
    suspend fun planSpec(planId: Long): PlanSpec? {
        val p = plan.getPlan(planId) ?: return null
        return PlanSpec(
            name = p.name,
            note = p.note,
            warmUp = p.warmUp.lines().map { it.trim() }.filter { it.isNotEmpty() },
            restLabels = decodeRestLabels(p.restLabels),
            safety = p.safetyLines(),
            days = plan.getDaysOfPlan(planId).map { d ->
                DaySpec(
                    name = d.name,
                    weekdays = d.weekdayList(),
                    swapLabels = d.swapOptions(),
                    exercises = plan.getExercisesOfDay(d.id).map { it.toSpec() },
                )
            },
        )
    }

    suspend fun duplicatePlan(planId: Long): Long? {
        val spec = planSpec(planId) ?: return null
        return createPlan(spec.copy(name = "${spec.name} copy"))
    }

    suspend fun renamePlan(planId: Long, name: String, note: String? = null) {
        val p = plan.getPlan(planId) ?: return
        plan.updatePlan(p.copy(name = name.trim().ifBlank { p.name }, note = note?.trim() ?: p.note))
    }

    suspend fun setWarmUp(planId: Long, warmUp: String) {
        val p = plan.getPlan(planId) ?: return
        plan.updatePlan(p.copy(warmUp = warmUp.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")))
    }

    suspend fun setActivePlan(planId: Long) = plan.setActivePlan(planId)

    /** Deletes a plan with its days and exercises. Workout history stays. */
    suspend fun deletePlan(planId: Long) = db.withTransaction {
        plan.deleteExercisesOfPlan(planId)
        plan.deleteDaysOfPlan(planId)
        plan.deletePlan(planId)
        if (plan.getActivePlan() == null) plan.getPlans().firstOrNull()?.let { plan.setActivePlan(it.id) }
    }

    /**
     * Puts a template-based plan back to exactly what the template defines (days, exercises,
     * targets, rests, cues, schedule, warm-up). The plan keeps its name, and history is kept.
     */
    suspend fun resetPlanToTemplate(planId: Long): Boolean = db.withTransaction {
        val p = plan.getPlan(planId) ?: return@withTransaction false
        val template = PlanTemplates.byKey(p.templateKey) ?: return@withTransaction false
        plan.deleteExercisesOfPlan(planId)
        plan.deleteDaysOfPlan(planId)
        insertDays(planId, template.spec.days)
        plan.updatePlan(
            p.copy(
                note = template.spec.note,
                warmUp = template.spec.warmUp.joinToString("\n"),
                restLabels = encodeRestLabels(template.spec.restLabels),
                safetyNote = template.spec.safety.joinToString("\n"),
            ),
        )
        true
    }

    /** New safety card text (one rule per line). Changing it shows the card again. */
    suspend fun setSafetyNote(planId: Long, text: String) {
        val p = plan.getPlan(planId) ?: return
        val clean = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        plan.updatePlan(p.copy(safetyNote = clean, safetyDismissed = false))
    }

    /** "Don't show again" on a plan's safety card. */
    suspend fun dismissSafety(planId: Long) {
        plan.getPlan(planId)?.let { plan.updatePlan(it.copy(safetyDismissed = true)) }
    }

    // ---- Days ------------------------------------------------------------------------------

    fun observeDay(id: Long) = plan.observeDay(id)
    suspend fun getActiveDays() = plan.getActiveDays()
    suspend fun getAllDays() = plan.getAllDays()
    suspend fun getDaysOfPlan(planId: Long) = plan.getDaysOfPlan(planId)
    suspend fun getDay(id: Long) = plan.getDay(id)
    suspend fun updateDay(day: WorkoutDay) = plan.updateDay(day)

    suspend fun addDay(planId: Long, name: String): Long {
        val order = (plan.getDaysOfPlan(planId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        return plan.insertDay(WorkoutDay(planId = planId, name = name.trim().ifBlank { "Workout" }, weekdays = "", sortOrder = order))
    }

    suspend fun deleteDay(dayId: Long) = db.withTransaction {
        plan.deleteExercisesOfDay(dayId)
        plan.deleteDay(dayId)
    }

    /**
     * Weekly schedule: puts [weekday] (ISO, Mon = 1) on [dayId], or makes it a rest day when
     * [dayId] is null. A weekday belongs to at most one workout day of a plan.
     */
    suspend fun assignWeekday(planId: Long, weekday: Int, dayId: Long?) = db.withTransaction {
        plan.getDaysOfPlan(planId).forEach { d ->
            val current = d.weekdayList()
            val updated = if (d.id == dayId) (current + weekday).distinct().sorted() else current - weekday
            if (updated != current) plan.updateDay(d.copy(weekdays = updated.joinToString(",")))
        }
    }

    suspend fun setRestLabel(planId: Long, weekday: Int, label: String) {
        val p = plan.getPlan(planId) ?: return
        val labels = decodeRestLabels(p.restLabels) + (weekday to label.trim())
        plan.updatePlan(p.copy(restLabels = encodeRestLabels(labels)))
    }

    suspend fun setSwapMode(dayId: Long, mode: Int) {
        plan.getDay(dayId)?.let { plan.updateDay(it.copy(swapMode = mode)) }
    }

    // ---- Exercises -------------------------------------------------------------------------

    suspend fun getExercises() = plan.getExercises()
    suspend fun getExercisesOfDay(dayId: Long) = plan.getExercisesOfDay(dayId)
    suspend fun getExercise(id: Long) = plan.getExercise(id)

    /** Appends an exercise to a day and returns its id. */
    suspend fun addExercise(dayId: Long, spec: ExerciseSpec): Long {
        val order = (plan.getExercisesOfDay(dayId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        return plan.insertExercise(spec.toExercise(dayId, order))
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

    // ---- Custom library --------------------------------------------------------------------

    suspend fun getCustomExercises() = plan.getCustomExercises()

    suspend fun addCustomExercise(exercise: CustomExercise): Long = plan.insertCustomExercise(exercise)

    suspend fun deleteCustomExercise(exercise: CustomExercise) = plan.deleteCustomExercise(exercise)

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
        sessions.getActive()?.id ?: run {
            val p = plan.getPlan(day.planId)
            sessions.insertSession(
                Session(
                    dayId = day.id,
                    dayName = day.name,
                    startedAt = System.currentTimeMillis(),
                    swapMode = day.swapMode,
                    // A plan without a warm-up list goes straight to the first set.
                    warmupDone = p == null || p.warmUp.isBlank(),
                    planId = p?.id,
                    planName = p?.name.orEmpty(),
                ),
            )
        }
    }

    suspend fun updateSession(session: Session) = sessions.updateSession(session)

    /**
     * Logs one set. For a per-side set pass both sides; [actual] is then the weaker side, the
     * number the target and the charts are about.
     */
    suspend fun logSet(
        sessionId: Long,
        exercise: Exercise,
        setIndex: Int,
        target: Int,
        actual: Int,
        left: Int? = null,
        right: Int? = null,
    ) {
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
                weightKg = exercise.weightFor(setIndex),
                leftActual = left?.coerceAtLeast(0),
                rightActual = right?.coerceAtLeast(0),
            ),
        )
    }

    suspend fun updateLog(log: SetLog) = sessions.updateLog(log)

    suspend fun finishSession(sessionId: Long) = db.withTransaction {
        val s = sessions.getSession(sessionId) ?: return@withTransaction
        if (s.finishedAt == null) sessions.updateSession(s.copy(finishedAt = System.currentTimeMillis()))
        // A swap variant is a per-day decision: go back to the standard one afterwards.
        plan.getDay(s.dayId)?.let { if (it.swapMode != 0) plan.updateDay(it.copy(swapMode = 0)) }
    }

    suspend fun deleteSession(sessionId: Long) {
        sessions.getSession(sessionId)?.let { sessions.deleteSession(it) }
    }

    // ---- Backup ----------------------------------------------------------------------------

    suspend fun replaceAll(
        planList: List<Plan>,
        days: List<WorkoutDay>,
        exercises: List<Exercise>,
        custom: List<CustomExercise>,
        sessionList: List<Session>,
        logs: List<SetLog>,
    ) = db.withTransaction {
        sessions.clearLogs()
        sessions.clearSessions()
        plan.clearExercises()
        plan.clearDays()
        plan.clearPlans()
        plan.clearCustomExercises()
        planList.forEach { plan.insertPlan(it) }
        days.forEach { plan.insertDay(it) }
        plan.insertExercises(exercises)
        plan.insertCustomExercises(custom)
        sessionList.forEach { sessions.insertSession(it) }
        sessions.insertLogs(logs)
        if (plan.getActivePlan() == null) plan.getPlans().firstOrNull()?.let { plan.setActivePlan(it.id) }
    }
}
