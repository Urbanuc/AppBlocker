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
    @Query("SELECT * FROM days ORDER BY sortOrder, id")
    fun observeDays(): Flow<List<WorkoutDay>>

    @Query("SELECT * FROM days ORDER BY sortOrder, id")
    suspend fun getDays(): List<WorkoutDay>

    @Query("SELECT * FROM days WHERE id = :id")
    suspend fun getDay(id: Long): WorkoutDay?

    @Query("SELECT * FROM exercises ORDER BY dayId, sortOrder, id")
    fun observeExercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises ORDER BY dayId, sortOrder, id")
    suspend fun getExercises(): List<Exercise>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getExercise(id: Long): Exercise?

    @Insert
    suspend fun insertDay(day: WorkoutDay): Long

    @Insert
    suspend fun insertExercise(exercise: Exercise): Long

    @Insert
    suspend fun insertExercises(exercises: List<Exercise>)

    @Update
    suspend fun updateDay(day: WorkoutDay)

    @Update
    suspend fun updateExercise(exercise: Exercise)

    @Update
    suspend fun updateExercises(exercises: List<Exercise>)

    @Delete
    suspend fun deleteExercise(exercise: Exercise)

    @Query("DELETE FROM exercises")
    suspend fun clearExercises()

    @Query("DELETE FROM days")
    suspend fun clearDays()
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
