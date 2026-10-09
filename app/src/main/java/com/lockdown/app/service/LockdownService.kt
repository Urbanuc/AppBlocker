package com.lockdown.app.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.PhaseKind
import com.lockdown.app.engine.phaseAt

/**
 * Foreground service that keeps Lockdown alive in the background, shows the time left in a
 * notification and takes care of everything that happens on a schedule.
 */
class LockdownService : Service() {

    companion object {
        private const val TAG = "LockdownService"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, LockdownService::class.java))
            } catch (e: Exception) {
                // Android may refuse a start from the background; the next app open or boot retries.
                Log.w(TAG, "Could not start the foreground service", e)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastStatus: StatusInfo? = null

    private val ticker = object : Runnable {
        override fun run() {
            try {
                tick()
            } catch (t: Throwable) {
                Log.w(TAG, "tick failed", t)
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        goForeground()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun goForeground() {
        val info = describe(System.currentTimeMillis())
        lastStatus = info
        val notification = Notifications.status(this, info)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(Notifications.ID_STATUS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifications.ID_STATUS, notification)
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        LockdownStore.rolloverIfNeeded()
        val info = describe(now)
        if (info != lastStatus) {
            lastStatus = info
            runCatching {
                getSystemService(NotificationManager::class.java)
                    .notify(Notifications.ID_STATUS, Notifications.status(this, info))
            }
        }
    }

    private fun describe(now: Long): StatusInfo {
        val state = LockdownStore.current
        val session = state.session
        if (session != null) {
            val phase = session.phaseAt(now)
            when (phase.kind) {
                PhaseKind.STUDY -> return StatusInfo(
                    "Study time · round ${phase.round} of ${session.rounds}",
                    "${session.listName} apps are blocked",
                    phase.endsAt,
                )
                PhaseKind.BREAK -> return StatusInfo(
                    "Break · round ${phase.round} of ${session.rounds}",
                    "Your apps are open until the break ends",
                    phase.endsAt,
                )
                PhaseKind.DONE -> Unit
            }
        }
        if (BlockEngine.unlocked(state, now)) {
            return StatusInfo("Apps unlocked", "Earned with push-ups. Blocking resumes at 0.", state.unlockUntil)
        }
        val usedUp = BlockEngine.exhaustedToday(state).size
        val text = when {
            usedUp > 0 -> "$usedUp ${if (usedUp == 1) "app is" else "apps are"} blocked until midnight"
            state.limits.isNotEmpty() -> "Watching ${state.limits.size} daily ${if (state.limits.size == 1) "limit" else "limits"}"
            else -> "Ready to block"
        }
        return StatusInfo("Lockdown is on", text, null)
    }
}
