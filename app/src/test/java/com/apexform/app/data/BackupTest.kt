package com.apexform.app.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** JSON backup with plans, and restoring a backup made by version 1. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val db = AppDatabase.create(context, "backup-test.db")
    private val repo = WorkoutRepository(db)
    private val backup = Backup(repo, SettingsStore(context))

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase("backup-test.db")
    }

    @Test
    fun `backup and restore keep plans, custom exercises and history`() = runBlocking {
        val luka = repo.createPlan(DefaultPlan.spec, templateKey = DefaultPlan.KEY)
        val other = repo.createPlan(PlanTemplates.upperLower.spec, active = true, templateKey = "upperlower")
        repo.addCustomExercise(CustomExercise(name = "Ring Dips", cue = "slow", perSide = true))
        val day = repo.getDaysOfPlan(other).first()
        val exercise = repo.getExercisesOfDay(day.id).first()
        val session = repo.startSession(day)
        repo.logSet(session, exercise, 0, 12, 11)
        repo.finishSession(session)
        val before = Triple(repo.planSpec(luka), repo.planSpec(other), repo.getAllLogs())

        val json = backup.export()
        // Wreck everything, then restore.
        repo.deletePlan(luka)
        repo.deletePlan(other)
        repo.deleteSession(session)
        backup.import(json)

        assertEquals(listOf("Ski Legs", "Luka's Plan", "Upper / Lower"), repo.getPlans().map { it.name })
        assertEquals("Upper / Lower", repo.getActivePlan()!!.name)
        assertEquals(listOf("skilegs", "luka", "upperlower"), repo.getPlans().map { it.templateKey })
        assertEquals(before.first, repo.planSpec(luka))
        assertEquals(before.second, repo.planSpec(other))
        assertEquals(before.third, repo.getAllLogs())
        assertEquals("Upper / Lower", repo.getFinishedSessions().single().planName)
        assertEquals(listOf("Ring Dips"), repo.getCustomExercises().map { it.name })
    }

    @Test
    fun `a backup made by version 1 is restored as Luka's Plan`() = runBlocking {
        val v1 = JSONObject()
            .put("app", "Apex Form").put("version", 1)
            .put("days", org.json.JSONArray().put(JSONObject().put("id", 1).put("name", "Push").put("weekdays", "1,4").put("swapLabels", "").put("swapMode", 0).put("sortOrder", 0)))
            .put(
                "exercises",
                org.json.JSONArray().put(
                    JSONObject().put("id", 5).put("dayId", 1).put("name", "Dips").put("cue", "Lean forward ~30°").put("targets", "10,9,7,6")
                        .put("restSec", 120).put("estimated", false).put("optional", false).put("timed", false).put("perSide", false)
                        .put("weightKg", JSONObject.NULL).put("modes", 7).put("sortOrder", 0).put("note", "elbows in"),
                ),
            )
            .put("sessions", org.json.JSONArray().put(JSONObject().put("id", 3).put("dayId", 1).put("dayName", "Push").put("startedAt", 1000).put("finishedAt", 2000).put("note", "good").put("swapMode", 0).put("warmupDone", true).put("skippedIds", "")))
            .put("sets", org.json.JSONArray().put(JSONObject().put("id", 9).put("sessionId", 3).put("exerciseId", 5).put("exerciseName", "Dips").put("setIndex", 0).put("target", 10).put("actual", 11).put("timed", false).put("perSide", false).put("loggedAt", 1500)))
        backup.import(v1.toString())

        val plan = repo.getActivePlan()!!
        assertEquals("Luka's Plan", plan.name)
        assertEquals("luka", plan.templateKey)
        assertEquals(listOf("Push"), repo.getActiveDays().map { it.name })
        val dips = repo.getExercises().single()
        assertEquals("10,9,7,6", dips.targets)
        assertEquals("elbows in", dips.note)
        assertEquals("good", repo.getFinishedSessions().single().note)
        assertEquals(11, repo.getAllLogs().single().actual)
        assertTrue(plan.warmUp.contains("Arm circles"))
    }

    @Test
    fun `something that is not a backup is refused and changes nothing`() = runBlocking {
        repo.createPlan(DefaultPlan.spec)
        val result = runCatching { backup.import("{\"hello\":1}") }
        assertTrue(result.isFailure)
        assertEquals(2, repo.getPlans().size)
        assertEquals(13 + 14, repo.getExercises().size)
    }
}
