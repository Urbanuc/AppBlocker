package com.apexform.app.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/** Receives the end-of-timer alarm and the −15 s / +15 s / Skip notification actions. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ALARM -> {
                // Keep the process awake long enough for the beeps and the vibration to play.
                val pending = goAsync()
                RestTimer.onAlarm()
                Handler(Looper.getMainLooper()).postDelayed({ pending.finish() }, 2500)
            }

            ACTION_ADD -> RestTimer.adjust(15)
            ACTION_SUB -> RestTimer.adjust(-15)
            ACTION_SKIP -> RestTimer.cancel()
        }
    }

    companion object {
        const val ACTION_ALARM = "com.apexform.app.timer.ALARM"
        const val ACTION_ADD = "com.apexform.app.timer.ADD"
        const val ACTION_SUB = "com.apexform.app.timer.SUB"
        const val ACTION_SKIP = "com.apexform.app.timer.SKIP"
    }
}
