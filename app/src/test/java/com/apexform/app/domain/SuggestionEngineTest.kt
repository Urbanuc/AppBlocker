package com.apexform.app.domain

import com.apexform.app.data.Exercise
import com.apexform.app.data.SetLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionEngineTest {

    private fun exercise(targets: String, estimated: Boolean = false, timed: Boolean = false) =
        Exercise(id = 1, dayId = 1, name = "Dips", targets = targets, restSec = 120, estimated = estimated, timed = timed)

    private fun logs(session: Long, targets: List<Int>, actual: List<Int>) = actual.mapIndexed { i, a ->
        SetLog(sessionId = session, exerciseId = 1, exerciseName = "Dips", setIndex = i, target = targets[i], actual = a, loggedAt = 0)
    }

    @Test
    fun `recalibration uses 100, 80, 70 and 65 percent of the first set`() {
        assertEquals(listOf(10, 8, 7, 7), SuggestionEngine.recalibrated(4, 10))
        assertEquals(listOf(20, 16, 14), SuggestionEngine.recalibrated(3, 20))
        // Never drops to zero.
        assertEquals(listOf(1, 1, 1), SuggestionEngine.recalibrated(3, 1))
    }

    @Test
    fun `lowering takes about 15 percent off every set`() {
        assertEquals(listOf(15, 13, 11, 9), SuggestionEngine.lowered(listOf(18, 15, 13, 11)))
    }

    @Test
    fun `missing the first set by three or more suggests lowering`() {
        val ex = exercise("18,15,13,11")
        assertNull(SuggestionEngine.lowerAfterFirstSet(ex, target = 18, actual = 16))
        val s = SuggestionEngine.lowerAfterFirstSet(ex, target = 18, actual = 15)
        assertNotNull(s)
        assertEquals(SuggestionType.LOWER, s!!.type)
        assertEquals(listOf(15, 13, 11, 9), s.options.single().targets)
    }

    @Test
    fun `no second lowering once the plan was already lowered`() {
        assertNull(SuggestionEngine.lowerAfterFirstSet(exercise("15,13,11,9"), target = 18, actual = 14))
    }

    @Test
    fun `estimated exercise offers recalibration after its first session`() {
        val ex = exercise("8,6,5", estimated = true)
        val result = SuggestionEngine.forFinishedSession(listOf(ex), logs(1, listOf(8, 6, 5), listOf(10, 7, 6)), emptyMap())
        val s = result.single()
        assertEquals(SuggestionType.RECALIBRATE, s.type)
        assertEquals(listOf(10, 8, 7), s.options.first().targets)
        assertEquals(listOf(8, 6, 5), s.options.last().targets)
    }

    @Test
    fun `hitting every target two sessions in a row suggests progression`() {
        val ex = exercise("9,8,6,5")
        val targets = listOf(9, 8, 6, 5)
        val now = logs(2, targets, listOf(9, 8, 7, 5))
        val before = logs(1, targets, targets)
        val s = SuggestionEngine.forFinishedSession(listOf(ex), now, mapOf(1L to before)).single()
        assertEquals(SuggestionType.PROGRESS, s.type)
        assertEquals(listOf(10, 9, 7, 6), s.options[0].targets)
        assertEquals(listOf(11, 10, 8, 7), s.options[1].targets)
    }

    @Test
    fun `one good session is not enough for progression`() {
        val ex = exercise("9,8,6,5")
        val targets = listOf(9, 8, 6, 5)
        val missed = logs(1, targets, listOf(9, 8, 5, 5))
        assertTrue(SuggestionEngine.forFinishedSession(listOf(ex), logs(2, targets, targets), mapOf(1L to missed)).isEmpty())
        assertTrue(SuggestionEngine.forFinishedSession(listOf(ex), logs(2, targets, targets), emptyMap()).isEmpty())
    }

    @Test
    fun `progression is not repeated right after it was accepted`() {
        // Targets were raised to 10/9/7/6; the two earlier sessions hit the old, lower targets.
        val ex = exercise("10,9,7,6")
        val old = listOf(9, 8, 6, 5)
        val result = SuggestionEngine.forFinishedSession(listOf(ex), logs(2, old, old), mapOf(1L to logs(1, old, old)))
        assertTrue(result.isEmpty())
    }

    @Test
    fun `timed holds progress in seconds`() {
        val ex = exercise("20,20", timed = true)
        val t = listOf(20, 20)
        val s = SuggestionEngine.forFinishedSession(listOf(ex), logs(2, t, t), mapOf(1L to logs(1, t, t))).single()
        assertEquals(listOf(25, 25), s.options.first().targets)
    }
}
