package com.lockdown.app.pushup

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.atan2

/** How deep a push-up has to go to count. Elbow angles as measured by the pose model. */
enum class Depth(val label: String, val downAngle: Double, val upAngle: Double) {
    DEEP("Deep", 90.0, 160.0),
    NORMAL("Normal", 105.0, 150.0),
    EASY("Easy", 120.0, 145.0),
}

/**
 * Counts push-ups from the elbow angle: a rep is going below the depth's down angle and back
 * above its up angle. A median of the last 3 frames removes single-frame glitches.
 */
class RepCounter(var depth: Depth = Depth.NORMAL) {
    private val window = ArrayDeque<Double>()
    private var lastRepAt = 0L
    private var lowestThisRep = 999.0
    private var highestThisRep = 0.0
    private var lowestSinceTop = 999.0

    var reps = 0
        private set
    var isDown = false
        private set

    /** Lowest and highest angle of the last counted rep, to show how deep you went. */
    var lastRepRange: Pair<Int, Int>? = null
        private set

    /** Set when you came back up without going deep enough. */
    var tooShallow: Int? = null
        private set

    /** Feeds one elbow angle; returns the smoothed angle. */
    fun onAngle(angle: Double, timeMillis: Long): Double {
        window.addLast(angle)
        while (window.size > 3) window.removeFirst()
        val smooth = window.sorted()[window.size / 2]
        lowestThisRep = minOf(lowestThisRep, smooth)
        highestThisRep = maxOf(highestThisRep, smooth)

        if (!isDown) {
            lowestSinceTop = minOf(lowestSinceTop, smooth)
            if (smooth < depth.downAngle) {
                isDown = true
                tooShallow = null
            } else if (smooth > depth.upAngle) {
                // Back at the top without a real rep: tell the user if they dipped but not enough.
                if (lowestSinceTop < depth.upAngle - 20) tooShallow = lowestSinceTop.toInt()
                lowestSinceTop = smooth
            }
        } else if (smooth > depth.upAngle) {
            isDown = false
            // Ignore impossibly fast "reps" (pose glitches).
            if (timeMillis - lastRepAt > 400L) {
                reps++
                lastRepAt = timeMillis
                lastRepRange = lowestThisRep.toInt() to highestThisRep.toInt()
            }
            lowestThisRep = smooth
            highestThisRep = smooth
            lowestSinceTop = smooth
        }
        return smooth
    }

    /** Forget the smoothing window, e.g. after switching arms. Keeps the count. */
    fun resetTracking() {
        window.clear()
        isDown = false
        lowestThisRep = 999.0
        highestThisRep = 0.0
        lowestSinceTop = 999.0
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
