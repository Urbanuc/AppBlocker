package com.apexform.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    // ---- Plans -----------------------------------------------------------------------------

    @Query("SELECT * FROM plans ORDER BY createdAt, id")
    fun observePlans(): Flow<List<Plan>>

    @Query("SELECT * FROM plans ORDER BY createdAt, id")
    suspend fun getPlans(): List<Plan>

    @Query("SELECT * FROM plans WHERE id = :id")
    fun observePlan(id: Long): Flow<Plan?>

    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun getPlan(id: Long): Plan?

    @Query("SELECT * FROM plans WHERE active = 1 LIMIT 1")
    fun observeActivePlan(): Flow<Plan?>

    @Query("SELECT * FROM plans WHERE active = 1 LIMIT 1")
    suspend fun getActivePlan(): Plan?

    @Insert
    suspend fun insertPlan(plan: Plan): Long

    @Update
    suspend fun updatePlan(plan: Plan)

    @Query("DELETE FROM plans WHERE id = :id")
    suspend fun deletePlan(id: Long)

    /** Makes one plan the active one and every other plan inactive. */
    @Query("UPDATE plans SET active = (id = :id)")
    suspend fun setActivePlan(id: Long)

    @Query("DELETE FROM plans")
    suspend fun clearPlans()

    // ---- Days ------------------------------------------------------------------------------

    @Query("SELECT * FROM days ORDER BY sortOrder, id")
    fun observeAllDays(): Flow<List<WorkoutDay>>

    @Query("SELECT * FROM days ORDER BY sortOrder, id")
    suspend fun getAllDays(): List<WorkoutDay>

    @Query(
        "SELECT days.* FROM days INNER JOIN plans ON plans.id = days.planId " +
            "WHERE plans.active = 1 ORDER BY days.sortOrder, days.id",
    )
    fun observeActiveDays(): Flow<List<WorkoutDay>>

    @Query(
        "SELECT days.* FROM days INNER JOIN plans ON plans.id = days.planId " +
            "WHERE plans.active = 1 ORDER BY days.sortOrder, days.id",
    )
    suspend fun getActiveDays(): List<WorkoutDay>

    @Query("SELECT * FROM days WHERE planId = :planId ORDER BY sortOrder, id")
    suspend fun getDaysOfPlan(planId: Long): List<WorkoutDay>

    @Query("SELECT * FROM days WHERE id = :id")
    fun observeDay(id: Long): Flow<WorkoutDay?>

    @Query("SELECT * FROM days WHERE id = :id")
    suspend fun getDay(id: Long): WorkoutDay?

    @Insert
    suspend fun insertDay(day: WorkoutDay): Long

    @Update
    suspend fun updateDay(day: WorkoutDay)

    @Update
    suspend fun updateDays(days: List<WorkoutDay>)

    @Query("DELETE FROM days WHERE id = :id")
    suspend fun deleteDay(id: Long)

    @Query("DELETE FROM days WHERE planId = :planId")
    suspend fun deleteDaysOfPlan(planId: Long)

    @Query("DELETE FROM days")
    suspend fun clearDays()

    // ---- Exercises -------------------------------------------------------------------------

    @Query("SELECT * FROM exercises ORDER BY dayId, sortOrder, id")
    fun observeExercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises ORDER BY dayId, sortOrder, id")
    suspend fun getExercises(): List<Exercise>

    @Query("SELECT * FROM exercises WHERE dayId = :dayId ORDER BY sortOrder, id")
    suspend fun getExercisesOfDay(dayId: Long): List<Exercise>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getExercise(id: Long): Exercise?

    @Insert
    suspend fun insertExercise(exercise: Exercise): Long

    @Insert
    suspend fun insertExercises(exercises: List<Exercise>)

    @Update
    suspend fun updateExercise(exercise: Exercise)

    @Update
    suspend fun updateExercises(exercises: List<Exercise>)

    @Delete
    suspend fun deleteExercise(exercise: Exercise)

    @Query("DELETE FROM exercises WHERE dayId = :dayId")
    suspend fun deleteExercisesOfDay(dayId: Long)

    @Query("DELETE FROM exercises WHERE dayId IN (SELECT id FROM days WHERE planId = :planId)")
    suspend fun deleteExercisesOfPlan(planId: Long)

    @Query("DELETE FROM exercises")
    suspend fun clearExercises()

    // ---- Custom library exercises ----------------------------------------------------------

    @Query("SELECT * FROM custom_exercises ORDER BY name COLLATE NOCASE")
    fun observeCustomExercises(): Flow<List<CustomExercise>>

    @Query("SELECT * FROM custom_exercises ORDER BY name COLLATE NOCASE")
    suspend fun getCustomExercises(): List<CustomExercise>

    @Insert
    suspend fun insertCustomExercise(exercise: CustomExercise): Long

    @Insert
    suspend fun insertCustomExercises(exercises: List<CustomExercise>)

    @Delete
    suspend fun deleteCustomExercise(exercise: CustomExercise)

    @Query("DELETE FROM custom_exercises")
    suspend fun clearCustomExercises()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<Session?>

    @Query("SELECT * FROM sessions WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActive(): Session?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<Session?>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getSession(id: Long): Session?

    @Query("SELECT * FROM sessions WHERE finishedAt IS NOT NULL ORDER BY startedAt DESC")
    fun observeFinished(): Flow<List<Session>>

    @Query("SELECT * FROM sessions WHERE finishedAt IS NOT NULL ORDER BY startedAt DESC")
    suspend fun getFinished(): List<Session>

    @Query("SELECT * FROM sessions ORDER BY startedAt")
    suspend fun getAllSessions(): List<Session>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY loggedAt, id")
    fun observeLogs(sessionId: Long): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs WHERE sessionId = :sessionId ORDER BY loggedAt, id")
    suspend fun getLogs(sessionId: Long): List<SetLog>

    @Query("SELECT * FROM set_logs ORDER BY loggedAt, id")
    fun observeAllLogs(): Flow<List<SetLog>>

    @Query("SELECT * FROM set_logs ORDER BY loggedAt, id")
    suspend fun getAllLogs(): List<SetLog>

    @Insert
    suspend fun insertSession(session: Session): Long

    @Update
    suspend fun updateSession(session: Session)

    @Delete
    suspend fun deleteSession(session: Session)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: SetLog): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<SetLog>)

    @Update
    suspend fun updateLog(log: SetLog)

    @Delete
    suspend fun deleteLog(log: SetLog)

    @Query("DELETE FROM set_logs")
    suspend fun clearLogs()

    @Query("DELETE FROM sessions")
    suspend fun clearSessions()
}
