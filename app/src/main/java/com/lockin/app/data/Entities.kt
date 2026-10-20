package com.lockin.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    /** Wall-clock start, epoch millis. */
    val startedAt: Long,
    /** Active focus time (pauses excluded). */
    val durationMs: Long,
    /** 0 = no goal. */
    val goalMs: Long = 0,
    val caption: String = "",
    /** File names inside [LockInRepository.sessionsDir]; null while no video exists. */
    val videoFile: String? = null,
    val thumbFile: String? = null,
    val frames: Int = 0,
    /** Epoch millis of the last upload to Firestore, 0 = never. */
    val syncedAt: Long = 0,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val name: String,
    /** ARGB. */
    val color: Int,
    val sortOrder: Int,
)
