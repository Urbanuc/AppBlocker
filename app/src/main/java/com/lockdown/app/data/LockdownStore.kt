package com.lockdown.app.data

import android.content.Context
import java.time.LocalDate
import android.content.SharedPreferences
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.Day
import com.lockdown.app.engine.endsAt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

enum class LimitChange { APPLIED, TOMORROW }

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
                extensionBalanceMs = if (s.lastDay == today) s.extensionBalanceMs else 0L,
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

    /** New limits can be corrected freely for this long after you create them. */
    const val FREE_EDIT_MILLIS = 5 * 60_000L

    /**
     * Sets an app's daily limit (0 = remove). Strict mode: stricter limits apply right away,
     * looser ones (or removing the limit) only start tomorrow.
     */
    fun setLimit(packageName: String, minutes: Int): LimitChange {
        val now = System.currentTimeMillis()
        val tomorrow = java.time.LocalDate.now().plusDays(1).toString()
        var result = LimitChange.APPLIED
        update { s ->
            val existing = s.limits.firstOrNull { it.packageName == packageName }
            when {
                existing == null ->
                    if (minutes <= 0) s
                    else s.copy(limits = s.limits + AppLimit(packageName, minutes, createdAt = now))

                (now - existing.createdAt < FREE_EDIT_MILLIS && packageName !in BlockEngine.exhaustedToday(s)) ||
                    minutes in 1..existing.minutesPerDay ->
                    if (minutes <= 0) {
                        s.copy(limits = s.limits.filterNot { it.packageName == packageName })
                    } else {
                        s.copy(limits = s.limits.map {
                            if (it.packageName == packageName) {
                                it.copy(minutesPerDay = minutes, pendingMinutes = null, pendingFromDay = null)
                            } else it
                        })
                    }

                else -> {
                    result = LimitChange.TOMORROW
                    s.copy(limits = s.limits.map {
                        if (it.packageName == packageName) {
                            it.copy(pendingMinutes = minutes.coerceAtLeast(0), pendingFromDay = tomorrow)
                        } else it
                    })
                }
            }
        }
        return result
    }

    fun saveBlockList(list: BlockList) = update { s ->
        val exists = s.blockLists.any { it.id == list.id }
        s.copy(blockLists = if (exists) s.blockLists.map { if (it.id == list.id) list else it } else s.blockLists + list)
    }

    fun deleteBlockList(id: String) = update { s ->
        s.copy(
            blockLists = s.blockLists.filterNot { it.id == id },
            studyDefaults = if (s.studyDefaults.listId == id) s.studyDefaults.copy(listId = null) else s.studyDefaults,
        )
    }

    /** Starts a study session. Returns false if one is already running (strict mode: no replacing it). */
    fun startSession(list: BlockList, studyMinutes: Int, breakMinutes: Int, rounds: Int): Boolean {
        val now = System.currentTimeMillis()
        current.session?.let { old -> if (!BlockEngine.sessionActive(current, now)) finishSession(old) }
        var started = false
        update { s ->
            if (BlockEngine.sessionActive(s, now)) {
                s
            } else {
                started = true
                s.copy(
                    session = StudySession(
                        listName = list.name,
                        packages = list.packages,
                        studyMinutes = studyMinutes,
                        breakMinutes = breakMinutes,
                        rounds = rounds,
                        startedAt = now,
                    ),
                    studyDefaults = StudyDefaults(studyMinutes, breakMinutes, rounds, list.id),
                )
            }
        }
        return started
    }

    fun markAnnounced(session: StudySession, phaseIndex: Int) = update { s ->
        val running = s.session
        if (running == null || running.startedAt != session.startedAt || running.announcedPhase >= phaseIndex) s
        else s.copy(session = running.copy(announcedPhase = phaseIndex))
    }

    /** Records a finished session for your streak and clears it. */
    fun finishSession(session: StudySession) {
        val day = Day.of(session.endsAt())
        update { s ->
            if (s.session?.startedAt != session.startedAt) {
                s
            } else {
                s.copy(
                    session = null,
                    rewards = s.rewards.copy(
                        studyDays = (s.rewards.studyDays + day).distinct().sorted(),
                        sessionsCompleted = s.rewards.sessionsCompleted + 1,
                    ),
                )
            }
        }
    }

    const val PUSHUPS_PER_MINUTE = 5

    /**
     * Adds finished push-ups: every 5 (plus any leftover from last time) unlock all apps for one
     * minute, starting right now. Returns the minutes earned.
     */
    fun addPushups(reps: Int): Int {
        if (reps <= 0) return 0
        val now = System.currentTimeMillis()
        val today = Day.today()
        var minutes = 0
        update { s ->
            val total = s.pushupCarry + reps
            minutes = total / PUSHUPS_PER_MINUTE
            val todayCount = (s.rewards.pushupsByDay[today] ?: 0) + reps
            s.copy(
                unlockUntil = if (minutes > 0) maxOf(now, s.unlockUntil) + minutes * 60_000L else s.unlockUntil,
                pushupCarry = total % PUSHUPS_PER_MINUTE,
                rewards = s.rewards.copy(
                    pushupsByDay = s.rewards.pushupsByDay + (today to todayCount),
                    pushupsAllTime = s.rewards.pushupsAllTime + reps,
                    bestPushupDay = maxOf(s.rewards.bestPushupDay, todayCount),
                ),
            )
        }
        return minutes
    }

    /**
     * Judges finished days for the "under your limits" streak: a day counts if no limited app
     * reached its limit. Usage history only goes back about a week, so older gaps are skipped.
     */
    fun evaluateLimitDays(context: Context) {
        val s = current
        val yesterday = LocalDate.now().minusDays(1)
        val last = s.rewards.lastLimitEvalDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (last == null) {
            // First run: start judging from today on.
            update { it.copy(rewards = it.rewards.copy(lastLimitEvalDay = yesterday.toString())) }
            return
        }
        if (!last.isBefore(yesterday)) return
        var day = maxOf(last.plusDays(1), yesterday.minusDays(6))
        val results = HashMap<String, Boolean>()
        while (!day.isAfter(yesterday)) {
            val start = Day.startOf(day)
            val end = Day.startOf(day.plusDays(1))
            val limits = s.limits.filter { it.createdAt < end }
            if (limits.isNotEmpty()) {
                val times = UsageRepository.foregroundTimes(context, start, end)
                // Friday: only the time before 14:00 counts, limits are off after that.
                val judged = if (day.dayOfWeek == java.time.DayOfWeek.FRIDAY) {
                    UsageRepository.foregroundTimes(context, start, start + com.lockdown.app.engine.Schedule.FRIDAY_FREE_FROM_HOUR * 3_600_000L)
                } else times
                results[day.toString()] = limits.all {
                    (judged[it.packageName] ?: 0L) < com.lockdown.app.engine.Schedule.minutesFor(it, day) * 60_000L
                }
            }
            day = day.plusDays(1)
        }
        update {
            it.copy(
                rewards = it.rewards.copy(
                    limitDays = (it.rewards.limitDays + results).filterKeys { key -> key >= yesterday.minusDays(400).toString() },
                    lastLimitEvalDay = yesterday.toString(),
                ),
            )
        }
    }

    /** Uses one of today's extra-time passes: 30 minutes of every app. Returns false if none are left. */
    fun useExtension(): Boolean {
        val now = System.currentTimeMillis()
        val today = Day.today()
        var used = false
        update { s ->
            if (BlockEngine.extensionsLeft(s, today) <= 0) {
                s
            } else {
                used = true
                s.copy(
                    extensionBalanceMs = s.extensionBalanceMs + BlockEngine.EXTENSION_MINUTES * 60_000L,
                    extensionDay = today,
                    extensionsUsed = (if (s.extensionDay == today) s.extensionsUsed else 0) + 1,
                )
            }
        }
        return used
    }

    /** Spends extra time while a blocked app is open. */
    fun spendExtraTime(millis: Long) = update { s ->
        if (s.extensionBalanceMs <= 0L) s else s.copy(extensionBalanceMs = (s.extensionBalanceMs - millis).coerceAtLeast(0L))
    }

    fun grantSettingsGrace(millis: Long = 60_000L) {
        update { it.copy(settingsGraceUntil = System.currentTimeMillis() + millis) }
    }
}
