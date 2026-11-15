package com.apexform.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val defaultRestSec: Int = 90,
    val useLb: Boolean = false,
    val reminderEnabled: Boolean = false,
    /** Minutes after midnight. */
    val reminderMinutes: Int = 17 * 60,
    val friendsEnabled: Boolean = false,
    val askedNotifications: Boolean = false,
    /** False only on a fresh install that has not finished (or skipped) onboarding yet. */
    val onboarded: Boolean = false,
)

/** Small synchronous settings store (SharedPreferences) so receivers can read it without suspending. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun load() = AppSettings(
        sound = prefs.getBoolean("sound", true),
        vibration = prefs.getBoolean("vibration", true),
        defaultRestSec = prefs.getInt("defaultRestSec", 90),
        useLb = prefs.getBoolean("useLb", false),
        reminderEnabled = prefs.getBoolean("reminderEnabled", false),
        reminderMinutes = prefs.getInt("reminderMinutes", 17 * 60),
        friendsEnabled = prefs.getBoolean("friendsEnabled", false),
        askedNotifications = prefs.getBoolean("askedNotifications", false),
        onboarded = prefs.getBoolean("onboarded", false),
    )

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_state.value)
        prefs.edit()
            .putBoolean("sound", s.sound)
            .putBoolean("vibration", s.vibration)
            .putInt("defaultRestSec", s.defaultRestSec)
            .putBoolean("useLb", s.useLb)
            .putBoolean("reminderEnabled", s.reminderEnabled)
            .putInt("reminderMinutes", s.reminderMinutes)
            .putBoolean("friendsEnabled", s.friendsEnabled)
            .putBoolean("askedNotifications", s.askedNotifications)
            .putBoolean("onboarded", s.onboarded)
            .apply()
        _state.value = s
    }
}

/** Formats a weight stored in kg in the unit the user picked. */
fun formatWeight(kg: Double, useLb: Boolean): String {
    val value = if (useLb) kg * 2.20462 else kg
    val rounded = Math.round(value * 10) / 10.0
    val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    return "$text ${if (useLb) "lb" else "kg"}"
}
