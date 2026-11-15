package com.apexform.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.AppSettings
import com.apexform.app.data.Backup
import com.apexform.app.data.SettingsStore
import com.apexform.app.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val store: SettingsStore,
    private val backup: Backup,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = store.state

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) = store.update(transform)

    fun changeDefaultRest(delta: Int) =
        store.update { it.copy(defaultRestSec = (it.defaultRestSec + delta).coerceIn(15, 600)) }

    fun setReminder(context: Context, enabled: Boolean, minutes: Int? = null) {
        store.update { it.copy(reminderEnabled = enabled, reminderMinutes = minutes ?: it.reminderMinutes) }
        ReminderScheduler.schedule(context.applicationContext)
    }

    fun export(context: Context, uri: Uri) {
        viewModelScope.launch {
            _message.value = try {
                val json = backup.export()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                        ?: error("Cannot write to that file")
                }
                "Backup saved"
            } catch (e: Exception) {
                "Export failed: ${e.message}"
            }
        }
    }

    fun import(context: Context, uri: Uri) {
        viewModelScope.launch {
            _message.value = try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: error("Cannot read that file")
                }
                backup.import(json)
                ReminderScheduler.schedule(context.applicationContext)
                "Backup restored"
            } catch (e: Exception) {
                "Import failed: ${e.message ?: "not a valid backup"}"
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { SettingsViewModel(container.settings, container.backup) }
        }
    }
}
