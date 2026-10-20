package com.lockin.app.session

import androidx.camera.core.Preview
import kotlinx.coroutines.flow.MutableStateFlow

enum class Phase { IDLE, COUNTDOWN, RECORDING, PAUSED, SAVING, FINISHED }

data class LiveState(
    val phase: Phase = Phase.IDLE,
    val category: String = "",
    val goalMs: Long = 0L,
    /** Active focus time, pauses excluded. */
    val elapsedMs: Long = 0L,
    val countdown: Int = 0,
    val frames: Int = 0,
    val frontCamera: Boolean = false,
    val startedAt: Long = 0L,
    /** Set once the session row exists in the database. */
    val finishedSessionId: Long? = null,
    /** False if the MP4 could not be written (the session and its stats are still saved). */
    val videoSaved: Boolean = true,
    val error: String? = null,
)

/**
 * Process-wide session state. [SessionService] writes it, the UI only reads it.
 * (Service and UI live in the same process, so a plain object is enough.)
 */
object LiveSession {
    val state = MutableStateFlow(LiveState())

    /** The camera preview use case owned by the service; the UI attaches a surface to it while visible. */
    val preview = MutableStateFlow<Preview?>(null)

    fun reset() {
        state.value = LiveState()
    }
}
