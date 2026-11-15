package com.apexform.app.domain

import com.apexform.app.data.Exercise
import com.apexform.app.data.SetLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutStepsTest {

    private fun ex(id: Long, name: String, targets: String, rest: Int = 60, superset: Boolean = false) =
        Exercise(id = id, dayId = 1, name = name, targets = targets, restSec = rest, sortOrder = id.toInt(), supersetWithNext = superset)

    private fun log(exerciseId: Long, set: Int) =
        SetLog(sessionId = 1, exerciseId = exerciseId, exerciseName = "x", setIndex = set, target = 1, actual = 1, loggedAt = 0)

    private fun List<WorkoutStep>.labels() = map { "${it.exercise.name}${it.setIndex + 1}" }

    @Test
    fun `plain exercises are done one after the other with their own rest`() {
        val steps = WorkoutSteps.build(listOf(ex(1, "A", "10,8", rest = 90), ex(2, "B", "5", rest = 45)), emptyList(), emptySet())
        assertEquals(listOf("A1", "A2", "B1"), steps.labels())
        assertEquals(listOf(90, 90, 45), steps.map { it.restAfterSec })
        assertEquals(listOf(10, 8, 5), steps.map { it.target })
        assertNull(steps.first().supersetWith)
    }

    @Test
    fun `a superset alternates sets and only rests after the pair`() {
        val a = ex(1, "A", "10,10,10", rest = 90, superset = true)
        val b = ex(2, "B", "8,8", rest = 60)
        val c = ex(3, "C", "5", rest = 30)
        val steps = WorkoutSteps.build(listOf(a, b, c), emptyList(), emptySet())
        // Round 3 has only A left, so A rests there.
        assertEquals(listOf("A1", "B1", "A2", "B2", "A3", "C1"), steps.labels())
        assertEquals(listOf(0, 60, 0, 60, 90, 30), steps.map { it.restAfterSec })
        assertEquals("B", steps[0].supersetWith)
        assertEquals("A", steps[1].supersetWith)
        assertNull(steps.last().supersetWith)
    }

    @Test
    fun `three exercises can be chained into one circuit`() {
        val steps = WorkoutSteps.build(
            listOf(ex(1, "A", "5,5", superset = true), ex(2, "B", "5,5", superset = true), ex(3, "C", "5,5", rest = 120)),
            emptyList(),
            emptySet(),
        )
        assertEquals(listOf("A1", "B1", "C1", "A2", "B2", "C2"), steps.labels())
        assertEquals(listOf(0, 0, 120, 0, 0, 120), steps.map { it.restAfterSec })
    }

    @Test
    fun `skipping drops unlogged sets and gives the rest back to the remaining partner`() {
        val a = ex(1, "A", "10,10", rest = 90, superset = true)
        val b = ex(2, "B", "8,8", rest = 60)
        val logs = listOf(log(1, 0), log(2, 0))
        val steps = WorkoutSteps.build(listOf(a, b), logs, skipped = setOf(2))
        // B's logged set stays, its second set is gone, so A2 is alone and rests.
        assertEquals(listOf("A1", "B1", "A2"), steps.labels())
        assertEquals(listOf(0, 60, 90), steps.map { it.restAfterSec })
        assertEquals(listOf(true, true, false), steps.map { it.log != null })
    }

    @Test
    fun `order follows sortOrder, not list order`() {
        val steps = WorkoutSteps.build(listOf(ex(2, "B", "5"), ex(1, "A", "5")), emptyList(), emptySet())
        assertEquals(listOf("A1", "B1"), steps.labels())
    }
}
