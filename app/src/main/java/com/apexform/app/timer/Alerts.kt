package com.apexform.app.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.concurrent.thread

/** Sound and vibration played when a countdown ends. */
object Alerts {

    fun fire(context: Context, sound: Boolean, vibration: Boolean, short: Boolean = false) {
        if (vibration) vibrate(context, short)
        if (sound) beep(if (short) 1 else 3)
    }

    private fun beep(times: Int) {
        thread(name = "apex-beep") {
            try {
                // Alarm stream: audible with the screen off and regardless of media volume.
                val tone = ToneGenerator(AudioManager.STREAM_ALARM, 90)
                repeat(times) {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                    Thread.sleep(330)
                }
                Thread.sleep(200)
                tone.release()
            } catch (_: Exception) {
                // No audio output available: the vibration and the notification still tell the user.
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(context: Context, short: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = if (short) longArrayOf(0, 200) else longArrayOf(0, 300, 150, 300, 150, 500)
        val effect = VibrationEffect.createWaveform(pattern, -1)
        try {
            // Alarm usage so it also vibrates while the app is in the background / screen is off.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                vibrator.vibrate(
                    effect,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                )
            }
        } catch (_: Exception) {
        }
    }
}
