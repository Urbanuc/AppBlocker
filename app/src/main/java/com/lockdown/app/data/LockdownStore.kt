package com.lockdown.app.data

import android.content.Context
import android.content.SharedPreferences
import com.lockdown.app.engine.Day
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * Single source of truth for everything Lockdown remembers. The whole state is one small JSON
 * document in SharedPreferences, so timers survive app restarts and reboots.
 */
object LockdownStore {
    private const val PREFS = "lockdown"
    private const val KEY_STATE = "state"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(LockdownState())

    val state: StateFlow<LockdownState> = _state.asStateFlow()
    val current: LockdownState get() = _state.value

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE, null)
        _state.value = raw
            ?.let { runCatching { json.decodeFromString(LockdownState.serializer(), it) }.getOrNull() }
            ?: LockdownState()
        rolloverIfNeeded()
    }

    @Synchronized
    fun update(transform: (LockdownState) -> LockdownState) {
        val old = _state.value
        val new = transform(old)
        if (new == old) return
        _state.value = new
        prefs.edit().putString(KEY_STATE, json.encodeToString(LockdownState.serializer(), new)).apply()
    }

    /** Applies everything that changes at midnight: pending looser limits and the used-up list. */
    fun rolloverIfNeeded() {
        val today = Day.today()
        if (current.lastDay == today) return
        update { s ->
            s.copy(
                lastDay = today,
                limits = s.limits.mapNotNull { limit ->
                    val pending = limit.pendingMinutes
                    val from = limit.pendingFromDay
                    if (pending != null && from != null && from <= today) {
                        if (pending <= 0) null
                        else limit.copy(minutesPerDay = pending, pendingMinutes = null, pendingFromDay = null)
                    } else {
                        limit
                    }
                },
                exhaustedDay = today,
                exhaustedPackages = if (s.exhaustedDay == today) s.exhaustedPackages else emptyList(),
            )
        }
    }

    fun markExhausted(packageName: String) {
        val today = Day.today()
        update { s ->
            val list = if (s.exhaustedDay == today) s.exhaustedPackages else emptyList()
            if (packageName in list) s
            else s.copy(exhaustedDay = today, exhaustedPackages = list + packageName)
        }
    }

    fun grantSettingsGrace(millis: Long = 60_000L) {
        update { it.copy(settingsGraceUntil = System.currentTimeMillis() + millis) }
    }
}
