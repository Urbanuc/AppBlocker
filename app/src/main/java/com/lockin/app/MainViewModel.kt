package com.lockin.app

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lockin.app.data.CategoryEntity
import com.lockin.app.data.Profile
import com.lockin.app.data.SessionEntity
import com.lockin.app.data.saveAvatar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = app as LockInApplication
    private val repo = container.repository

    val categories: StateFlow<List<CategoryEntity>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessions: StateFlow<List<SessionEntity>> = repo.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val profile: StateFlow<Profile> = container.prefs.profile

    fun saveProfile(name: String, bio: String, newAvatar: Uri?) {
        container.appScope.launch {
            val current = container.prefs.profile.value
            var avatar = current.avatarFile
            if (newAvatar != null) {
                val saved = saveAvatar(container, newAvatar)
                if (saved != null) {
                    current.avatarFile?.let { File(container.filesDir, it).delete() }
                    avatar = saved
                }
            }
            container.prefs.saveProfile(
                Profile(
                    name = name.trim().take(30).ifEmpty { Profile.DEFAULT_NAME },
                    bio = bio.trim().take(120),
                    avatarFile = avatar,
                ),
            )
            publishProfileQuietly()
        }
    }

    fun addCategory(name: String) {
        viewModelScope.launch { repo.addCategory(name) }
    }

    fun deleteCategory(name: String) {
        viewModelScope.launch { repo.deleteCategory(name) }
    }

    /** Runs on the app scope so the write completes even if the screen goes away. */
    fun saveSession(sessionId: Long?, category: String, caption: String) {
        container.prefs.lastCategory = category
        if (sessionId == null) return
        container.appScope.launch {
            repo.setDetails(sessionId, category, caption.trim())
            syncQuietly()
        }
    }

    fun discardSession(sessionId: Long?) {
        if (sessionId == null) return
        container.appScope.launch {
            val session = repo.getSession(sessionId)
            repo.deleteSession(sessionId)
            val social = container.social
            if (session != null && social != null && social.uid != null) {
                try {
                    social.deleteRemoteSession(session, repo, repo.categories.first())
                } catch (e: Exception) {
                    Log.w("MainViewModel", "Could not remove the shared copy", e)
                }
            }
        }
    }

    /** Uploads new sessions to friends if Firebase is set up and you're signed in. Never throws. */
    private suspend fun syncQuietly() {
        val social = container.social ?: return
        if (social.uid == null) return
        try {
            social.syncPending(repo, repo.categories.first())
        } catch (e: Exception) {
            Log.w("MainViewModel", "Sync postponed", e)
        }
    }

    private suspend fun publishProfileQuietly() {
        val social = container.social ?: return
        if (social.uid == null) return
        try {
            val profile = container.prefs.profile.value
            social.publishProfile(profile, profile.avatarFile?.let { File(container.filesDir, it) })
        } catch (e: Exception) {
            Log.w("MainViewModel", "Profile publish postponed", e)
        }
    }
}
