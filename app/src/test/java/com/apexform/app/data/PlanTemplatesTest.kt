package com.apexform.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTemplatesTest {

    private fun PlanSpec.trainingDays() = days.flatMap { it.weekdays }

    @Test
    fun `all requested templates exist with the right number of training days`() {
        val daysPerWeek = PlanTemplates.all.associate { it.key to it.spec.trainingDays().size }
        assertEquals(
            mapOf("beginner" to 3, "ppl3" to 3, "ppl6" to 6, "upperlower" to 4, "calisthenics" to 3, "skilegs" to 2, "luka" to 4, "empty" to 0),
            daysPerWeek,
        )
        assertEquals("Luka's Push/Pull", PlanTemplates.luka.title)
        assertEquals(DefaultPlan.spec, PlanTemplates.luka.spec)
    }

    @Test
    fun `templates are well formed`() {
        PlanTemplates.all.forEach { t ->
            val spec = t.spec
            assertTrue(t.key, spec.name.isNotBlank())
            // A weekday is used by one workout day at most.
            assertEquals(t.key, spec.trainingDays().size, spec.trainingDays().distinct().size)
            assertTrue(t.key, spec.trainingDays().all { it in 1..7 })
            spec.days.forEach { day ->
                assertTrue("${t.key}/${day.name}", day.exercises.size in 1..20)
                day.exercises.forEach { e ->
                    assertTrue("${t.key}/${e.name}", e.targets.size in 1..20 && e.targets.all { it in 1..999 })
                    assertTrue("${t.key}/${e.name}", e.restSec in 0..900)
                }
                // A superset needs an exercise after it.
                assertTrue("${t.key}/${day.name}", !day.exercises.last().supersetWithNext)
            }
        }
    }

    @Test
    fun `template exercises come from the library with its type and cue`() {
        val library = ExerciseLibrary.all.associateBy { it.name }
        // Luka's and Ski Legs use their own names and tips, written for those plans.
        PlanTemplates.all.filter { it.key != "luka" && it.key != "skilegs" }.flatMap { it.spec.days }.flatMap { it.exercises }.forEach { e ->
            val entry = library[e.name]
            assertNotNull(e.name, entry)
            assertEquals(e.name, entry!!.type, e.type)
            assertEquals(e.name, entry.cue, e.cue)
            // Starting numbers are estimates, so the app offers to recalibrate them.
            assertTrue(e.name, e.estimated)
        }
    }

    @Test
    fun `only real templates can be reset to`() {
        assertNotNull(PlanTemplates.byKey("luka"))
        assertNotNull(PlanTemplates.byKey("ppl6"))
        assertNull(PlanTemplates.byKey("empty"))
        assertNull(PlanTemplates.byKey(null))
        assertNull(PlanTemplates.byKey("nope"))
    }

    @Test
    fun `library is big enough, unique and searchable`() {
        val all = ExerciseLibrary.all
        assertTrue(all.size >= 60)
        assertEquals(all.size, all.map { it.name.lowercase() }.distinct().size)
        assertTrue(all.all { it.cue.isNotBlank() && it.start > 0 && it.category in ExerciseLibrary.categories })
        listOf("Push-ups", "Dips", "Inverted Rows", "Squats", "Lunges", "Plank", "Bicep Curls", "Pull-ups").forEach { name ->
            assertTrue(name, all.any { it.name == name })
        }
        assertEquals(listOf("Goblet Squat"), ExerciseLibrary.search(all, "gob", null).map { it.name })
        assertTrue(ExerciseLibrary.search(all, "dumbbell", ExerciseLibrary.LEGS).all { it.equipment == "Dumbbell" && it.category == "Legs" })
        assertTrue(ExerciseLibrary.search(all, "", ExerciseLibrary.CORE).size >= 10)
        assertTrue(ExerciseLibrary.search(all, "zzz", null).isEmpty())
        assertEquals(ExerciseType.TIMED, all.first { it.name == "Plank" }.type)
        assertEquals(ExerciseType.PER_SIDE, all.first { it.name == "Lunges" }.type)
    }
}
