package com.lockdown.app.engine

import com.lockdown.app.data.AppLimit
import com.lockdown.app.data.LockdownState

enum class BlockKind { STUDY, LIMIT, PROTECTED }

data class BlockDecision(
    val kind: BlockKind,
    val packageName: String,
    val until: Long,
    val detail: String,
)

/** Pure rules: given the saved state, should this app be blocked right now? */
object BlockEngine {

    fun sessionActive(state: LockdownState, now: Long): Boolean =
        state.session?.let { it.phaseAt(now).kind != PhaseKind.DONE } ?: false

    /** Apps whose limit ran out today. Empty on Friday afternoon, when limits are off. */
    fun exhaustedToday(state: LockdownState, today: String = Day.today()): List<String> =
        if (state.exhaustedDay == today && !Schedule.limitsPaused()) state.exhaustedPackages else emptyList()

    fun limitFor(state: LockdownState, packageName: String): AppLimit? =
        state.limits.firstOrNull { it.packageName == packageName && it.minutesPerDay > 0 }

    /** Every app is open because earned push-up time is running. */
    fun unlocked(state: LockdownState, now: Long): Boolean = pushupUnlocked(state, now)

    fun pushupUnlocked(state: LockdownState, now: Long): Boolean = now < state.unlockUntil

    /** Extra time is saved up; it is spent only while a blocked app is open. */
    fun hasExtraTime(state: LockdownState): Boolean = state.extensionBalanceMs > 0L

    const val EXTENSIONS_PER_DAY = 1
    const val EXTENSION_MINUTES = 30

    fun extensionsLeft(state: LockdownState, today: String = Day.today()): Int =
        EXTENSIONS_PER_DAY - (if (state.extensionDay == today) state.extensionsUsed else 0)

    /** Strict mode: while a block is active, Lockdown's own settings pages are off limits. */
    fun strictActive(state: LockdownState, now: Long): Boolean =
        sessionActive(state, now) || exhaustedToday(state).isNotEmpty()

    fun strictUntil(state: LockdownState, now: Long): Long {
        var until = 0L
        val session = state.session
        if (session != null && sessionActive(state, now)) until = session.endsAt()
        if (exhaustedToday(state).isNotEmpty()) until = maxOf(until, Day.nextMidnight())
        return until
    }

    /**
     * Whether Lockdown has anything to do in the background. With no limits, no study session and
     * no unlock time running, the services go idle to save battery.
     */
    fun needsBackground(state: LockdownState, now: Long): Boolean =
        state.limits.isNotEmpty() ||
            state.session != null ||
            unlocked(state, now) ||
            exhaustedToday(state).isNotEmpty()

    /** The block for this app right now, or null. Saved-up extra time lets the app through. */
    fun decide(state: LockdownState, packageName: String, now: Long): BlockDecision? =
        decideIgnoringExtraTime(state, packageName, now)?.takeUnless { hasExtraTime(state) }

    /** The block this app would get without extra time; while it's non-null, extra time is being spent. */
    fun decideIgnoringExtraTime(state: LockdownState, packageName: String, now: Long): BlockDecision? {
        if (unlocked(state, now)) return null

        val session = state.session
        // A study break opens everything, even apps whose daily limit is used up.
        if (session != null && session.phaseAt(now).kind == PhaseKind.BREAK) return null
        if (session != null && packageName in session.packages) {
            val phase = session.phaseAt(now)
            if (phase.kind == PhaseKind.STUDY) {
                return BlockDecision(
                    kind = BlockKind.STUDY,
                    packageName = packageName,
                    until = phase.endsAt,
                    detail = "${session.listName} · round ${phase.round} of ${session.rounds}",
                )
            }
        }

        if (packageName in exhaustedToday(state)) {
            val minutes = limitFor(state, packageName)?.let { Schedule.minutesFor(it) }
            return BlockDecision(
                kind = BlockKind.LIMIT,
                packageName = packageName,
                until = Day.nextMidnight(),
                detail = if (minutes != null) "You used your $minutes min for today" else "You used your time for today",
            )
        }
        return null
    }
}
