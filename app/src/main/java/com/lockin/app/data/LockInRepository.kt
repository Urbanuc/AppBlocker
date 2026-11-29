package com.lockin.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import java.io.File

/** The short preview clip that is shared with friends lives next to the full video. */
fun previewNameOf(videoFile: String): String = videoFile.removeSuffix(".mp4") + "_preview.mp4"

class LockInRepository(private val context: Context, private val db: AppDatabase) {

    val sessions: Flow<List<SessionEntity>> = db.sessions().observeAll()
    val categories: Flow<List<CategoryEntity>> = db.categories().observeAll()

    /** Videos and thumbnails live in app-private storage. */
    val sessionsDir: File
        get() = File(context.filesDir, "sessions").also { it.mkdirs() }

    fun fileOf(name: String?): File? = name?.let { File(sessionsDir, it) }

    suspend fun addCategory(rawName: String): Boolean {
        val name = rawName.trim().take(20)
        if (name.isEmpty()) return false
        val existing = db.categories().names()
        if (existing.any { it.equals(name, ignoreCase = true) }) return false
        val color = CategoryPalette[existing.size % CategoryPalette.size].toInt()
        return db.categories().insert(CategoryEntity(name, color, existing.size)) != -1L
    }

    suspend fun deleteCategory(name: String) = db.categories().delete(name)

    suspend fun insertSession(session: SessionEntity): Long = db.sessions().insert(session)

    suspend fun updateSession(session: SessionEntity) = db.sessions().update(session)

    suspend fun getSession(id: Long): SessionEntity? = db.sessions().get(id)

    suspend fun setCaption(id: Long, caption: String) = db.sessions().setCaption(id, caption)

    suspend fun setDetails(id: Long, category: String, caption: String) =
        db.sessions().setDetails(id, category, caption)

    suspend fun deleteSession(id: Long) {
        val session = db.sessions().get(id) ?: return
        fileOf(session.videoFile)?.delete()
        fileOf(session.thumbFile)?.delete()
        session.videoFile?.let { fileOf(previewNameOf(it))?.delete() }
        db.sessions().delete(id)
    }
}
