package com.lockin.app.session

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.lockin.app.MainActivity
import com.lockin.app.R
import com.lockin.app.data.SessionEntity
import com.lockin.app.lockIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/**
 * Owns a session from the get-ready countdown to the saved row: the camera, the active-time clock,
 * the notification and a wake lock. Because it is a foreground service of type "camera" it keeps
 * recording when the screen is dimmed, the app is in the background or the phone is locked.
 */
class SessionService : LifecycleService() {

    private val processor = FrameProcessor()
    private lateinit var engine: CaptureEngine
    private var wakeLock: PowerManager.WakeLock? = null
    private var ticker: Job? = null

    // Active-time clock: excludes the countdown and any pauses.
    private val clockLock = Any()
    private var accumulatedMs = 0L
    private var runningSince = 0L // elapsedRealtime when recording (re)started; 0 = not running

    @Volatile
    private var nextFrameAtMs = 0L
    private var frameCount = 0
    private var countdownEndsAt = 0L

    override fun onCreate() {
        super.onCreate()
        engine = CaptureEngine(this, this, processor, ::shouldCaptureFrame, ::onFrame)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_STOP -> stop()
            ACTION_SKIP_COUNTDOWN -> countdownEndsAt = 0L
            ACTION_SWITCH_CAMERA -> switchCamera()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        engine.stop()
        releaseWakeLock()
        val phase = LiveSession.state.value.phase
        if (phase == Phase.COUNTDOWN || phase == Phase.RECORDING || phase == Phase.PAUSED) {
            LiveSession.state.value = LiveState(error = "The recording was interrupted by the system.")
        }
        super.onDestroy()
    }

    // ---- commands -------------------------------------------------------------------------

    private fun handleStart(intent: Intent) {
        if (LiveSession.state.value.phase != Phase.IDLE) {
            ensureForeground() // a start request must always be answered with startForeground()
            return
        }
        val front = intent.getBooleanExtra(EXTRA_FRONT, false)
        LiveSession.state.value = LiveState(
            phase = Phase.COUNTDOWN,
            category = intent.getStringExtra(EXTRA_CATEGORY).orEmpty().ifBlank { "Focus" },
            goalMs = intent.getLongExtra(EXTRA_GOAL_MS, 0L),
            countdown = COUNTDOWN_SECONDS,
            frontCamera = front,
        )
        if (!ensureForeground()) return
        acquireWakeLock()
        countdownEndsAt = SystemClock.elapsedRealtime() + COUNTDOWN_SECONDS * 1000L
        engine.start(front) { error ->
            Log.e(TAG, "Camera failed", error)
            fail("Couldn't open the camera: ${error.message ?: "unknown error"}")
        }
        startTicker()
    }

    private fun switchCamera() {
        val s = LiveSession.state.value
        if (s.phase != Phase.COUNTDOWN && s.phase != Phase.RECORDING && s.phase != Phase.PAUSED) return
        val front = !s.frontCamera
        LiveSession.state.update { it.copy(frontCamera = front) }
        engine.switchCamera(front)
    }

    private fun beginRecording() {
        synchronized(clockLock) {
            accumulatedMs = 0L
            runningSince = SystemClock.elapsedRealtime()
        }
        nextFrameAtMs = 0L
        frameCount = 0
        LiveSession.state.update {
            it.copy(
                phase = Phase.RECORDING,
                elapsedMs = 0L,
                countdown = 0,
                frames = 0,
                startedAt = System.currentTimeMillis(),
            )
        }
        refreshNotification()
    }

    private fun pause() {
        if (LiveSession.state.value.phase != Phase.RECORDING) return
        val elapsed = freezeClock()
        LiveSession.state.update { it.copy(phase = Phase.PAUSED, elapsedMs = elapsed) }
        refreshNotification()
    }

    private fun resume() {
        if (LiveSession.state.value.phase != Phase.PAUSED) return
        synchronized(clockLock) { runningSince = SystemClock.elapsedRealtime() }
        LiveSession.state.update { it.copy(phase = Phase.RECORDING) }
        refreshNotification()
    }

    private fun stop() {
        when (LiveSession.state.value.phase) {
            Phase.COUNTDOWN -> cancelSession()
            Phase.RECORDING, Phase.PAUSED -> finishSession()
            else -> Unit
        }
    }

    /** Stop during the get-ready countdown: nothing was recorded, so nothing is saved. */
    private fun cancelSession() {
        ticker?.cancel()
        engine.stop()
        LiveSession.reset()
        shutdown()
    }

    private fun finishSession() {
        val finalMs = freezeClock()
        val snapshot = LiveSession.state.value
        ticker?.cancel()
        LiveSession.state.update { it.copy(phase = Phase.SAVING, elapsedMs = finalMs) }
        refreshNotification()
        engine.stop()

        lifecycleScope.launch {
            val id = withContext(Dispatchers.IO) {
                engine.awaitIdle()
                persist(snapshot, finalMs)
            }
            LiveSession.state.update { it.copy(phase = Phase.FINISHED, finishedSessionId = id) }
            shutdown()
        }
    }

    private suspend fun persist(snapshot: LiveState, durationMs: Long): Long? = try {
        lockIn.repository.insertSession(
            SessionEntity(
                category = snapshot.category,
                startedAt = snapshot.startedAt,
                durationMs = durationMs,
                goalMs = snapshot.goalMs,
                frames = frameCount,
            ),
        )
    } catch (t: Throwable) {
        Log.e(TAG, "Could not save session", t)
        null
    }

    private fun fail(message: String) {
        ticker?.cancel()
        engine.stop()
        LiveSession.state.value = LiveState(error = message)
        shutdown()
    }

    private fun shutdown() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---- clock + frame gating -------------------------------------------------------------

    private fun elapsedMs(): Long = synchronized(clockLock) {
        accumulatedMs + if (runningSince != 0L) SystemClock.elapsedRealtime() - runningSince else 0L
    }

    private fun freezeClock(): Long = synchronized(clockLock) {
        if (runningSince != 0L) {
            accumulatedMs += SystemClock.elapsedRealtime() - runningSince
            runningSince = 0L
        }
        accumulatedMs
    }

    /** Called on the analysis thread for every camera frame; true for one frame per interval of active time. */
    private fun shouldCaptureFrame(): Boolean {
        if (LiveSession.state.value.phase != Phase.RECORDING) return false
        val elapsed = elapsedMs()
        val due = nextFrameAtMs
        if (elapsed < due) return false
        nextFrameAtMs = if (elapsed - due > FRAME_INTERVAL_MS) elapsed + FRAME_INTERVAL_MS else due + FRAME_INTERVAL_MS
        return true
    }

    private fun onFrame(@Suppress("UNUSED_PARAMETER") pixels: IntArray) {
        frameCount++
        val count = frameCount
        LiveSession.state.update { it.copy(frames = count) }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = lifecycleScope.launch {
            while (true) {
                val s = LiveSession.state.value
                when (s.phase) {
                    Phase.COUNTDOWN -> {
                        val left = ceil((countdownEndsAt - SystemClock.elapsedRealtime()) / 1000.0).toInt()
                        if (left <= 0) beginRecording()
                        else if (left != s.countdown) LiveSession.state.update { it.copy(countdown = left) }
                    }
                    Phase.RECORDING -> {
                        val elapsed = elapsedMs()
                        if (elapsed / 1000 != s.elapsedMs / 1000) {
                            LiveSession.state.update { it.copy(elapsedMs = elapsed) }
                        }
                    }
                    else -> Unit
                }
                delay(200)
            }
        }
    }

    // ---- foreground notification ----------------------------------------------------------

    private fun ensureForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA,
        )
        true
    } catch (t: Exception) {
        Log.e(TAG, "startForeground failed", t)
        fail("Android didn't let the recording service start. Check the Camera permission.")
        false
    }

    private fun refreshNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val s = LiveSession.state.value
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lockin)
            .setContentTitle(if (s.category.isBlank()) "LockIn" else "LockIn · ${s.category}")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        when (s.phase) {
            Phase.RECORDING -> builder
                .setContentText("Recording your timelapse")
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis() - elapsedMs())
                .addAction(action(ACTION_PAUSE, "Pause", 1))
                .addAction(action(ACTION_STOP, "Finish", 2))
            Phase.PAUSED -> builder
                .setContentText("Paused")
                .setShowWhen(false)
                .addAction(action(ACTION_RESUME, "Resume", 3))
                .addAction(action(ACTION_STOP, "Finish", 2))
            Phase.SAVING -> builder.setContentText("Saving your timelapse…").setShowWhen(false)
            else -> builder.setContentText("Get in frame…").setShowWhen(false)
        }
        return builder.build()
    }

    private fun action(action: String, label: String, requestCode: Int): NotificationCompat.Action {
        val pending = PendingIntent.getService(
            this,
            requestCode,
            Intent(this, SessionService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action.Builder(0, label, pending).build()
    }

    // ---- wake lock ------------------------------------------------------------------------

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LockIn:session")
            .apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS) // safety net, a session never runs this long
            }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "session"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "SessionService"

        const val FRAME_INTERVAL_MS = 2_000L
        const val COUNTDOWN_SECONDS = 5
        private const val WAKE_LOCK_TIMEOUT_MS = 12 * 60 * 60 * 1000L

        private const val ACTION_START = "com.lockin.app.action.START"
        private const val ACTION_PAUSE = "com.lockin.app.action.PAUSE"
        private const val ACTION_RESUME = "com.lockin.app.action.RESUME"
        private const val ACTION_STOP = "com.lockin.app.action.STOP"
        private const val ACTION_SKIP_COUNTDOWN = "com.lockin.app.action.SKIP_COUNTDOWN"
        private const val ACTION_SWITCH_CAMERA = "com.lockin.app.action.SWITCH_CAMERA"

        private const val EXTRA_CATEGORY = "category"
        private const val EXTRA_GOAL_MS = "goalMs"
        private const val EXTRA_FRONT = "front"

        fun start(context: Context, category: String, goalMs: Long, front: Boolean) {
            val intent = Intent(context, SessionService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CATEGORY, category)
                .putExtra(EXTRA_GOAL_MS, goalMs)
                .putExtra(EXTRA_FRONT, front)
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)
        fun stop(context: Context) = send(context, ACTION_STOP)
        fun skipCountdown(context: Context) = send(context, ACTION_SKIP_COUNTDOWN)
        fun switchCamera(context: Context) = send(context, ACTION_SWITCH_CAMERA)

        private fun send(context: Context, action: String) {
            context.startService(Intent(context, SessionService::class.java).setAction(action))
        }
    }
}
