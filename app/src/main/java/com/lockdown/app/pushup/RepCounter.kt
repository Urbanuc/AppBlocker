package com.lockdown.app.pushup

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Counts push-ups from the elbow angle: a rep is going below [downAngle] and back above [upAngle].
 * A short moving average smooths out jitter from the pose model.
 */
class RepCounter(
    private val downAngle: Double = 90.0,
    private val upAngle: Double = 160.0,
) {
    private val window = ArrayDeque<Double>()

    var reps = 0
        private set
    var isDown = false
        private set

    /** Feeds one elbow angle; returns the smoothed angle. */
    fun onAngle(angle: Double): Double {
        window.addLast(angle)
        while (window.size > 3) window.removeFirst()
        val smooth = window.average()
        if (!isDown && smooth < downAngle) {
            isDown = true
        } else if (isDown && smooth > upAngle) {
            isDown = false
            reps++
        }
        return smooth
    }

    fun reset() {
        window.clear()
        isDown = false
    }
}

/** Angle at [b] between the lines b→a and b→c, in degrees (0..180). */
fun jointAngle(a: PointF, b: PointF, c: PointF): Double {
    val ab = atan2((a.y - b.y).toDouble(), (a.x - b.x).toDouble())
    val cb = atan2((c.y - b.y).toDouble(), (c.x - b.x).toDouble())
    var deg = abs(Math.toDegrees(ab - cb))
    if (deg > 180.0) deg = 360.0 - deg
    return deg
}
