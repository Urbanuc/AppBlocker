package com.lockdown.app.data

import kotlinx.serialization.Serializable

/** A daily time limit for one app. */
@Serializable
data class AppLimit(
    val packageName: String,
    val minutesPerDay: Int,
    /** A looser limit the user asked for (0 = remove). Strict mode only applies it from [pendingFromDay]. */
    val pendingMinutes: Int? = null,
    val pendingFromDay: String? = null,
    /** New limits can be fixed freely for a few minutes (typos happen); after that strict rules apply. */
    val createdAt: Long = 0L,
)

/** A saved group of apps, e.g. "School" or "Total". */
@Serializable
data class BlockList(
    val id: String,
    val name: String,
    val packages: List<String>,
)

/** A running Pomodoro study session. Phases are derived from [startedAt], so it survives reboots. */
@Serializable
data class StudySession(
    val listName: String,
    val packages: List<String>,
    val studyMinutes: Int,
    val breakMinutes: Int,
    val rounds: Int,
    val startedAt: Long,
    /** Index of the last phase we already alerted about. */
    val announcedPhase: Int = 0,
)

@Serializable
data class StudyDefaults(
    val studyMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val rounds: Int = 4,
    val listId: String? = null,
)

@Serializable
data class Rewards(
    val pushupsByDay: Map<String, Int> = emptyMap(),
    val pushupsAllTime: Int = 0,
    val bestPushupDay: Int = 0,
    /** Days (yyyy-MM-dd) with at least one finished study session. */
    val studyDays: List<String> = emptyList(),
    val sessionsCompleted: Int = 0,
    /** Day -> true if every limited app stayed under its limit that day. */
    val limitDays: Map<String, Boolean> = emptyMap(),
    val lastLimitEvalDay: String? = null,
)

@Serializable
data class LockdownState(
    val onboardingDone: Boolean = false,
    val limits: List<AppLimit> = emptyList(),
    val blockLists: List<BlockList> = emptyList(),
    val session: StudySession? = null,
    val studyDefaults: StudyDefaults = StudyDefaults(),
    /** Epoch millis until which every app is unlocked (earned with push-ups). */
    val unlockUntil: Long = 0L,
    /**
     * Extra time left (millis) from the 30-minute button. It only counts down while you are in an
     * app that would otherwise be blocked, and is cleared at midnight.
     */
    val extensionBalanceMs: Long = 0L,
    /** How many extra-time passes were used on [extensionDay]. */
    val extensionDay: String = "",
    val extensionsUsed: Int = 0,
    /** Push-ups that did not add up to a full minute yet. */
    val pushupCarry: Int = 0,
    /** How deep a push-up must go to count (Depth enum name). */
    val pushupDepth: String = "NORMAL",
    /** Apps whose daily limit ran out on [exhaustedDay]. */
    val exhaustedDay: String = "",
    val exhaustedPackages: List<String> = emptyList(),
    val rewards: Rewards = Rewards(),
    /** Short window in which Lockdown itself sent you to a settings page to grant a missing permission. */
    val settingsGraceUntil: Long = 0L,
    val lastDay: String = "",
)
