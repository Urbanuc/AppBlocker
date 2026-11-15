package com.apexform.app.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.apexform.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.max

enum class TimerKind { REST, PREP, HOLD }

data class TimerState(
    val kind: TimerKind,
    /** Wall-clock time the countdown ends. */
    val endAt: Long,
    val totalMs: Long,
    val label: String,
) {
    fun remainingMs(now: Long = System.currentTimeMillis()): Long = (endAt - now).coerceAtLeast(0)
}

/**
 * The single countdown of the app (rest, "get ready" and timed holds).
 *
 * It is defined by its end timestamp, not by a ticking loop: an exact alarm fires at the end even
 * with the screen off or the process gone, the notification counts down on its own, and the UI just
 * renders `endAt - now`. While the process is alive a coroutine ends it at the same moment, so
 * whichever comes first wins and the other is a no-op.
 */
object RestTimer {
    private const val PREFS = "rest_timer"

    private lateinit var app: Context
    private lateinit var settings: SettingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private val _state = MutableStateFlow<TimerState?>(null)
    val state: StateFlow<TimerState?> = _state.asStateFlow()

    private val _finished = MutableSharedFlow<TimerState>(extraBufferCapacity = 8)

    /** Emits a timer that ran to zero (not one that was skipped). */
    val finished: SharedFlow<TimerState> = _finished.asSharedFlow()

    /** Set by the activity; decides whether a "rest over" notification is needed. */
    @Volatile
    var appInForeground: Boolean = false

    fun init(context: Context, settingsStore: SettingsStore) {
        app = context.applicationContext
        settings = settingsStore
        restore()
    }

    @Synchronized
    fun start(kind: TimerKind, seconds: Int, label: String) {
        if (seconds <= 0) {
            clear()
            return
        }
        val total = seconds * 1000L
        arm(TimerState(kind, System.currentTimeMillis() + total, total, label))
    }

    /** Adds (or removes) time. Dropping below zero ends the timer silently, like a skip. */
    @Synchronized
    fun adjust(deltaSec: Int) {
        val cur = _state.value ?: return
        val now = System.currentTimeMillis()
        val newEnd = cur.endAt + deltaSec * 1000L
        if (newEnd <= now) {
            clear()
        } else {
            arm(cur.copy(endAt = newEnd, totalMs = max(cur.totalMs, newEnd - now)))
        }
    }

    @Synchronized
    fun cancel() = clear()

    /** Called by [TimerReceiver] when the exact alarm goes off. */
    @Synchronized
    internal fun onAlarm() {
        val cur = _state.value ?: return
        if (cur.endAt <= System.currentTimeMillis() + 1000) complete(cur)
    }

    private fun arm(st: TimerState) {
        _state.value = st
        persist(st)
        scheduleAlarm(st.endAt)
        Notifications.showTimer(app, st)
        job?.cancel()
        job = scope.launch {
            delay(st.remainingMs())
            complete(st)
        }
    }

    @Synchronized
    private fun complete(st: TimerState) {
        if (_state.value != st) return
        clear()
        val s = settings.state.value
        Alerts.fire(app, sound = s.sound, vibration = s.vibration, short = st.kind == TimerKind.PREP)
        if (st.kind == TimerKind.REST && !appInForeground) Notifications.showRestOver(app, st)
        _finished.tryEmit(st)
    }

    private fun clear() {
        val running = job
        job = null
        _state.value = null
        persist(null)
        cancelAlarm()
        Notifications.cancelTimer(app)
        running?.cancel()
    }

    // ---- Persistence (survives process death) -------------------------------------------------

    private fun persist(st: TimerState?) {
        val edit = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (st == null) {
            edit.clear()
        } else {
            edit.putString("kind", st.kind.name)
                .putLong("endAt", st.endAt)
                .putLong("totalMs", st.totalMs)
                .putString("label", st.label)
        }
        edit.apply()
    }

    private fun restore() {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val endAt = prefs.getLong("endAt", 0L)
        if (endAt == 0L) return
        val kind = runCatching { TimerKind.valueOf(prefs.getString("kind", "REST")!!) }.getOrDefault(TimerKind.REST)
        // A timer that ended long ago while the app was dead is not worth an alert any more.
        if (endAt < System.currentTimeMillis() - 60_000 || kind != TimerKind.REST) {
            persist(null)
            return
        }
        arm(TimerState(kind, endAt, prefs.getLong("totalMs", 0L), prefs.getString("label", "") ?: ""))
    }

    // ---- Alarm ------------------------------------------------------------------------------

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        app,
        0,
        Intent(app, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun scheduleAlarm(at: Long) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelAlarm() {
        app.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent())
    }
}
