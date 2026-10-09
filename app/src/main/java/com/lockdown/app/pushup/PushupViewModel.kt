package com.lockdown.app.pushup

import android.graphics.PointF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark

enum class CountMode { CAMERA, PROXIMITY }

/** Landmarks in upright image coordinates, plus that image's size, for drawing the skeleton. */
data class Skeleton(val points: Map<Int, PointF>, val imageWidth: Int, val imageHeight: Int, val armSide: Int?)

/** Keeps the count across screen rotations. */
class PushupViewModel : ViewModel() {
    private val counter = RepCounter()
    private var proximityReps = 0

    var mode by mutableStateOf(CountMode.CAMERA)
    var reps by mutableIntStateOf(0)
        private set
    var elbowAngle by mutableStateOf<Double?>(null)
        private set
    var isDown by mutableStateOf(false)
        private set
    var skeleton by mutableStateOf<Skeleton?>(null)
        private set
    var credited = false

    private val total get() = counter.reps + proximityReps

    fun onPose(pose: Pose, width: Int, height: Int) {
        val all = pose.allPoseLandmarks
        val points = HashMap<Int, PointF>()
        for (landmark in all) {
            if (landmark.inFrameLikelihood >= 0.5f) points[landmark.landmarkType] = landmark.position
        }

        // Use whichever arm the camera sees best (you're filmed from the side).
        val left = armScore(pose, PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST)
        val right = armScore(pose, PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)
        val side = when {
            left >= right && left >= 0.5f -> 0
            right > left && right >= 0.5f -> 1
            else -> null
        }
        skeleton = Skeleton(points, width, height, side)

        if (side == null) {
            elbowAngle = null
            return
        }
        val (s, e, w) = if (side == 0) {
            Triple(PoseLandmark.LEFT_SHOULDER, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST)
        } else {
            Triple(PoseLandmark.RIGHT_SHOULDER, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST)
        }
        val shoulder = pose.getPoseLandmark(s)?.position ?: return
        val elbow = pose.getPoseLandmark(e)?.position ?: return
        val wrist = pose.getPoseLandmark(w)?.position ?: return
        elbowAngle = counter.onAngle(jointAngle(shoulder, elbow, wrist))
        isDown = counter.isDown
        reps = total
    }

    fun onProximityRep() {
        proximityReps++
        reps = total
    }

    fun clearSkeleton() {
        skeleton = null
        elbowAngle = null
        counter.reset()
        isDown = false
    }

    private fun armScore(pose: Pose, vararg types: Int): Float =
        types.minOf { pose.getPoseLandmark(it)?.inFrameLikelihood ?: 0f }
}
