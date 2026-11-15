package com.apexform.app.timer

import android.app.AlarmManager
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The shared countdown: start, ±15 s, skip, running to zero, and the alarm that backs it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RestTimerTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val finished = mutableListOf<TimerState>()

    @Before
    fun setUp() {
        RestTimer.cancel()
        scope.launch { RestTimer.finished.collect(finished::add) }
    }

    @After
    fun tearDown() {
        scope.cancel()
        RestTimer.cancel()
    }

    private fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Test
    fun `start arms the countdown and an alarm for the same moment`() {
        RestTimer.start(TimerKind.REST, 90, "Dips · set 2 · 8 reps")
        val state = RestTimer.state.value
        assertNotNull(state)
        assertEquals(TimerKind.REST, state!!.kind)
        assertEquals(90_000L, state.totalMs)
        assertTrue(state.remainingMs() in 89_900L..90_000L)
        assertEquals(state.endAt, alarms().single().triggerAtMs)
    }

    @Test
    fun `plus and minus 15 seconds move the end and the alarm`() {
        RestTimer.start(TimerKind.REST, 90, "")
        val end = RestTimer.state.value!!.endAt
        RestTimer.adjust(15)
        assertEquals(end + 15_000, RestTimer.state.value!!.endAt)
        // The ring's full circle grows with the added time (minus the few ms that already passed).
        assertTrue(RestTimer.state.value!!.totalMs in 104_900L..105_000L)
        RestTimer.adjust(-15)
        RestTimer.adjust(-15)
        assertEquals(end - 15_000, RestTimer.state.value!!.endAt)
        assertEquals(end - 15_000, alarms().single().triggerAtMs)
    }

    @Test
    fun `skip clears everything without counting as finished`() {
        RestTimer.start(TimerKind.REST, 90, "")
        RestTimer.cancel()
        assertNull(RestTimer.state.value)
        assertTrue(alarms().isEmpty())
        assertTrue(finished.isEmpty())
    }

    @Test
    fun `taking more time off than is left ends it like a skip`() {
        RestTimer.start(TimerKind.REST, 10, "")
        RestTimer.adjust(-15)
        assertNull(RestTimer.state.value)
        assertTrue(finished.isEmpty())
    }

    @Test
    fun `running to zero finishes exactly once`() {
        RestTimer.start(TimerKind.REST, 60, "next")
        val state = RestTimer.state.value!!
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(59))
        assertNotNull(RestTimer.state.value)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertNull(RestTimer.state.value)
        assertEquals(listOf(state), finished)
    }
}
