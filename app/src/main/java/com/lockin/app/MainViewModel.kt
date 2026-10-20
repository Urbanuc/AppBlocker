package com.lockin.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lockin.app.data.CategoryEntity
import com.lockin.app.data.Profile
import com.lockin.app.data.SessionEntity
import com.lockin.app.data.saveAvatar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
        }
    }

    fun addCategory(name: String) {
        viewModelScope.launch { repo.addCategory(name) }
    }

    fun deleteCategory(name: String) {
        viewModelScope.launch { repo.deleteCategory(name) }
    }

    /** Runs on the app scope so the write completes even if the screen goes away. */
    fun saveCaption(sessionId: Long?, caption: String) {
        if (sessionId == null) return
        container.appScope.launch { repo.setCaption(sessionId, caption.trim()) }
    }

    fun discardSession(sessionId: Long?) {
        if (sessionId == null) return
        container.appScope.launch { repo.deleteSession(sessionId) }
    }
}
