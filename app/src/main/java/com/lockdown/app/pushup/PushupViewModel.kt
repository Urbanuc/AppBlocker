package com.lockdown.app.pushup

import android.graphics.PointF
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark
import com.lockdown.app.data.LockdownStore

enum class CountMode { CAMERA, PROXIMITY }

/** Landmarks in upright image coordinates, plus that image's size, for drawing the skeleton. */
data class Skeleton(val points: Map<Int, PointF>, val imageWidth: Int, val imageHeight: Int, val armSide: Int?)

private val LEFT_ARM = intArrayOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST)
private val RIGHT_ARM = intArrayOf(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)

/** Keeps the count across screen rotations. */
class PushupViewModel : ViewModel() {
    private val counter = RepCounter()
    private var proximityReps = 0

    /** 0 = left arm, 1 = right arm; sticks to one arm so the angle doesn't jump between them. */
    private var side: Int? = null
    private var switchVotes = 0
    private var frameTimes = ArrayDeque<Long>()

    var mode by mutableStateOf(CountMode.CAMERA)
    var depth by mutableStateOf(Depth.NORMAL)
        private set
    var reps by mutableIntStateOf(0)
        private set
    var elbowAngle by mutableStateOf<Double?>(null)
        private set
    var isDown by mutableStateOf(false)
        private set
    var skeleton by mutableStateOf<Skeleton?>(null)
        private set
    var fps by mutableIntStateOf(0)
        private set
    var lastRepRange by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var tooShallow by mutableStateOf<Int?>(null)
        private set
    var credited = false

    private val total get() = counter.reps + proximityReps

    init {
        val saved = runCatching { Depth.valueOf(LockdownStore.current.pushupDepth) }.getOrDefault(Depth.NORMAL)
        depth = saved
        counter.depth = saved
    }

    fun changeDepth(value: Depth) {
        depth = value
        counter.depth = value
        counter.resetTracking()
        tooShallow = null
        LockdownStore.update { it.copy(pushupDepth = value.name) }
    }

    fun onPose(pose: Pose, width: Int, height: Int) {
        val now = SystemClock.elapsedRealtime()
        frameTimes.addLast(now)
        while (frameTimes.isNotEmpty() && now - frameTimes.first() > 1000L) frameTimes.removeFirst()
        fps = frameTimes.size

        val points = HashMap<Int, PointF>()
        for (landmark in pose.allPoseLandmarks) {
            if (landmark.inFrameLikelihood >= 0.5f) points[landmark.landmarkType] = landmark.position
        }

        val chosen = chooseArm(pose)
        skeleton = Skeleton(points, width, height, chosen)
        if (chosen == null) {
            elbowAngle = null
            return
        }
        val arm = if (chosen == 0) LEFT_ARM else RIGHT_ARM
        val shoulder = pose.getPoseLandmark(arm[0])?.position ?: return
        val elbow = pose.getPoseLandmark(arm[1])?.position ?: return
        val wrist = pose.getPoseLandmark(arm[2])?.position ?: return
        elbowAngle = counter.onAngle(jointAngle(shoulder, elbow, wrist), now)
        isDown = counter.isDown
        lastRepRange = counter.lastRepRange
        tooShallow = counter.tooShallow
        reps = total
    }

    /**
     * From the side, the far arm is hidden and the model only guesses where it is. Use the arm
     * closer to the camera (smaller z), and only switch after it's clearly closer for a while.
     */
    private fun chooseArm(pose: Pose): Int? {
        val left = armInfo(pose, LEFT_ARM)
        val right = armInfo(pose, RIGHT_ARM)
        val leftOk = left != null && left.first >= 0.5f
        val rightOk = right != null && right.first >= 0.5f
        val preferred = when {
            leftOk && rightOk -> if (left!!.second <= right!!.second) 0 else 1
            leftOk -> 0
            rightOk -> 1
            else -> return null
        }
        val current = side
        if (current == null || !(if (current == 0) leftOk else rightOk)) {
            if (current != preferred) counter.resetTracking()
            side = preferred
            switchVotes = 0
        } else if (preferred != current) {
            switchVotes++
            if (switchVotes > 15) {
                side = preferred
                switchVotes = 0
                counter.resetTracking()
            }
        } else {
            switchVotes = 0
        }
        return side
    }

    /** (lowest in-frame likelihood, average depth) of one arm. */
    private fun armInfo(pose: Pose, arm: IntArray): Pair<Float, Float>? {
        val marks = arm.map { pose.getPoseLandmark(it) ?: return null }
        return marks.minOf { it.inFrameLikelihood } to marks.map { it.position3D.z }.average().toFloat()
    }

    fun onProximityRep() {
        proximityReps++
        reps = total
    }

    fun clearSkeleton() {
        skeleton = null
        elbowAngle = null
        side = null
        counter.resetTracking()
        isDown = false
    }
}
