package com.lockin.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lockin.app.data.CategoryEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = app as LockInApplication
    private val repo = container.repository

    val categories: StateFlow<List<CategoryEntity>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
