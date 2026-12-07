package com.apexform.app.data

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Upgrades real version 1 and version 2 databases and checks that nothing was lost.
 *
 * The version-1 database is created from `schemas/…/1.json`, the schema Room exported from the
 * released version-1 code, and filled the way that version filled it: the default plan (written
 * out below, independent of today's code), some edits the user made to it, and workout history.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val dbName = "migration-test.db"
    private var database: AppDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(dbName)
    }

    /** One exercise row exactly as version 1 stored it. */
    private data class V1Exercise(
        val dayId: Long, val sortOrder: Int, val name: String, val cue: String, val targets: String, val restSec: Int,
        val estimated: Boolean = false, val optional: Boolean = false, val timed: Boolean = false,
        val perSide: Boolean = false, val weightKg: Double? = null, val modes: Int = 7, val note: String = "",
    )

    /** The plan version 1 shipped with (Mon + Thu Push = day 1, Tue + Fri Pull = day 2). */
    private val v1Plan = listOf(
        V1Exercise(1, 0, "Deficit Push-ups", "On push-up bars, chest below hands", "18,15,13,11", 120),
        V1Exercise(1, 1, "Dips", "Lean forward ~30°", "9,8,6,5", 120),
        V1Exercise(1, 2, "Pike Push-ups", "Hands on push-up bars", "8,6,5", 90, estimated = true),
        V1Exercise(1, 3, "Overhead Triceps Extension", "3 s lowering", "12,10,9", 90, estimated = true, weightKg = 5.0),
        V1Exercise(1, 4, "Plank-to-push-up", "Finisher", "8,8", 60),
        V1Exercise(1, 5, "Kickbacks", "", "12,10", 60, estimated = true, optional = true, weightKg = 5.0),
        V1Exercise(2, 0, "Inverted Rows", "Under dip bars or a table", "16,13,11,10", 120, estimated = true, modes = 1),
        V1Exercise(2, 1, "Pull-ups", "Sunny-day swap for Inverted Rows", "8,6,5", 120, estimated = true, modes = 2),
        V1Exercise(2, 2, "Chin-ups", "Sunny-day swap, curls are skipped", "9,7,5", 120, estimated = true, modes = 4),
        V1Exercise(2, 3, "One-arm Dumbbell Row", "3 s lowering", "15,13,12", 90, estimated = true, perSide = true, weightKg = 5.0),
        V1Exercise(2, 4, "Rear-delt Raises", "Or Reverse Snow Angels", "18,15,13", 75, estimated = true, weightKg = 2.0),
        V1Exercise(2, 5, "Bicep Curls", "", "18,15,13", 90, estimated = true, weightKg = 5.0, modes = 3),
        V1Exercise(2, 6, "Isometric Row Hold", "Finisher", "20,20", 60, timed = true),
    )

    /** What the user had changed in version 1: the migration must keep this, not the defaults. */
    private val v1Edited = v1Plan.map {
        when (it.name) {
            "Dips" -> it.copy(targets = "10,9,7,6", note = "elbows in")
            "Pike Push-ups" -> it.copy(targets = "9,7,6", estimated = false, restSec = 105)
            else -> it
        }
    }

    private fun Boolean.toInt() = if (this) 1 else 0

    /** An empty database of an old [version], built from the schema Room exported for it, filled by [fill]. */
    private fun createDatabase(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = JSONObject(File("schemas/com.apexform.app.data.AppDatabase/$version.json").readText())
            .getJSONObject("database")
        assertEquals(version, schema.getInt("version"))
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = version
            fill(db)
        }
    }

    private fun createVersion1Database(exercises: List<V1Exercise>) = createDatabase(1) { db ->

            db.execSQL("INSERT INTO days (id, name, weekdays, swapLabels, swapMode, sortOrder) VALUES (1, 'Push', '1,4', '', 0, 0)")
            // Pull day with the Chin-ups swap currently selected.
            db.execSQL("INSERT INTO days (id, name, weekdays, swapLabels, swapMode, sortOrder) VALUES (2, 'Pull', '2,5', 'Standard|Pull-ups|Chin-ups', 2, 1)")
            exercises.forEach { e ->
                db.insertOrThrow(
                    "exercises",
                    null,
                    ContentValues().apply {
                        put("dayId", e.dayId); put("name", e.name); put("cue", e.cue); put("targets", e.targets)
                        put("restSec", e.restSec); put("estimated", e.estimated.toInt()); put("optional", e.optional.toInt())
                        put("timed", e.timed.toInt()); put("perSide", e.perSide.toInt())
                        if (e.weightKg != null) put("weightKg", e.weightKg) else putNull("weightKg")
                        put("modes", e.modes); put("sortOrder", e.sortOrder); put("note", e.note)
                    },
                )
            }

            // History: two finished workouts with notes and one still in progress.
            db.execSQL("INSERT INTO sessions (id, dayId, dayName, startedAt, finishedAt, note, swapMode, warmupDone, skippedIds) VALUES (1, 1, 'Push', 1000000, 2800000, 'neck felt tight', 0, 1, '6')")
            db.execSQL("INSERT INTO sessions (id, dayId, dayName, startedAt, finishedAt, note, swapMode, warmupDone, skippedIds) VALUES (2, 2, 'Pull', 90000000, 92000000, '', 1, 1, '')")
            db.execSQL("INSERT INTO sessions (id, dayId, dayName, startedAt, finishedAt, note, swapMode, warmupDone, skippedIds) VALUES (3, 1, 'Push', 180000000, NULL, 'in progress', 0, 1, '')")
            val logs = listOf(
                // sessionId, exerciseId, name, setIndex, target, actual, timed, perSide, loggedAt
                arrayOf<Any>(1, 1, "Deficit Push-ups", 0, 18, 18, 0, 0, 1100000),
                arrayOf<Any>(1, 1, "Deficit Push-ups", 1, 15, 14, 0, 0, 1300000),
                arrayOf<Any>(1, 2, "Dips", 0, 9, 10, 0, 0, 1500000),
                arrayOf<Any>(2, 8, "Pull-ups", 0, 8, 7, 0, 0, 90100000),
                arrayOf<Any>(2, 10, "One-arm Dumbbell Row", 0, 15, 15, 0, 1, 90500000),
                arrayOf<Any>(2, 13, "Isometric Row Hold", 0, 20, 20, 1, 0, 91000000),
                arrayOf<Any>(3, 1, "Deficit Push-ups", 0, 18, 17, 0, 0, 180100000),
            )
            logs.forEach {
                db.execSQL(
                    "INSERT INTO set_logs (sessionId, exerciseId, exerciseName, setIndex, target, actual, timed, perSide, loggedAt) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    it,
                )
            }
    }

    private fun open(): AppDatabase = AppDatabase.create(context, dbName).also { database = it }

    private fun assertSameAsV1(expected: List<V1Exercise>, actual: List<Exercise>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual.sortedWith(compareBy({ it.dayId }, { it.sortOrder }))).forEach { (v1, now) ->
            val what = "exercise ${v1.name}"
            assertEquals(what, v1.name, now.name)
            assertEquals(what, v1.cue, now.cue)
            assertEquals(what, v1.targets, now.targets)
            assertEquals(what, v1.restSec, now.restSec)
            assertEquals(what, v1.estimated, now.estimated)
            assertEquals(what, v1.optional, now.optional)
            assertEquals(what, v1.timed, now.timed)
            assertEquals(what, v1.perSide, now.perSide)
            assertEquals(what, v1.weightKg, now.weightKg)
            assertEquals(what, v1.modes, now.modes)
            assertEquals(what, v1.sortOrder, now.sortOrder)
            assertEquals(what, v1.note, now.note)
            // New columns start empty, so nothing about the exercise changes.
            assertEquals(what, "", now.setWeights)
            assertEquals(what, false, now.supersetWithNext)
        }
    }

    @Test
    fun `upgrade keeps the plan as it was and turns it into the active Luka's Plan`() = runBlocking {
        createVersion1Database(v1Edited)
        val db = open()
        val dao = db.planDao()

        val plans = dao.getPlans()
        assertEquals(listOf("Luka's Plan", "Ski Legs"), plans.map { it.name })
        val plan = plans.first()
        assertEquals("Luka's Plan", plan.name)
        assertTrue(plan.active)
        assertEquals("Ski Legs is added, but not active", false, plans[1].active)
        assertEquals(plan, dao.getActivePlan())
        assertEquals("luka", plan.templateKey)
        assertEquals(
            listOf("Arm circles", "Scapular squeezes × 10", "Wrist prep", "1 easy set of Deficit Push-ups"),
            plan.warmUpItems("Deficit Push-ups"),
        )
        // Wed = "Rest / easy run", Sat + Sun = "Rest".
        assertEquals("Rest / easy run", plan.restLabel(3))
        assertEquals("Rest", plan.restLabel(6))
        assertEquals("Rest", plan.restLabel(7))

        val days = dao.getDaysOfPlan(plan.id)
        assertEquals(listOf(1L, 2L), days.map { it.id })
        assertEquals("", plan.safetyNote)
        assertEquals(listOf("Push", "Pull"), days.map { it.name })
        assertEquals(listOf("1,4", "2,5"), days.map { it.weekdays })
        assertEquals(listOf("Standard", "Pull-ups", "Chin-ups"), days[1].swapOptions())
        assertEquals("the selected sunny-day swap survives", 2, days[1].swapMode)
        assertEquals(days, dao.getActiveDays())

        // Exercise ids are unchanged (history refers to them) and so is every value, edits included.
        val exercises = dao.getExercises().filter { it.dayId in setOf(1L, 2L) }
        assertEquals((1L..13L).toList(), exercises.map { it.id }.sorted())
        assertSameAsV1(v1Edited, exercises)
        assertEquals("elbows in", exercises.first { it.name == "Dips" }.note)
    }

    @Test
    fun `upgrade keeps all workouts, logged sets and notes`() = runBlocking {
        createVersion1Database(v1Edited)
        val db = open()
        val sessions = db.sessionDao()
        val planId = db.planDao().getPlans().first { it.templateKey == "luka" }.id

        val all = sessions.getAllSessions()
        assertEquals(listOf(1L, 2L, 3L), all.map { it.id })
        assertEquals(listOf("Push", "Pull", "Push"), all.map { it.dayName })
        assertEquals(listOf(1L, 2L, 1L), all.map { it.dayId })
        assertEquals(listOf(1_000_000L, 90_000_000L, 180_000_000L), all.map { it.startedAt })
        assertEquals(listOf(2_800_000L, 92_000_000L, null), all.map { it.finishedAt })
        assertEquals(listOf("neck felt tight", "", "in progress"), all.map { it.note })
        assertEquals(listOf(0, 1, 0), all.map { it.swapMode })
        assertEquals("6", all[0].skippedIds)
        assertTrue(all.all { it.warmupDone })
        // History is now linked to the plan it was done in.
        assertTrue(all.all { it.planId == planId && it.planName == "Luka's Plan" })
        // The workout that was in progress is still in progress.
        assertEquals(3L, sessions.getActive()?.id)
        assertEquals(listOf(2L, 1L), sessions.getFinished().map { it.id })

        val logs = sessions.getAllLogs()
        assertEquals(7, logs.size)
        assertEquals(listOf(18, 14, 10, 7, 15, 20, 17), logs.map { it.actual })
        assertEquals(listOf(18, 15, 9, 8, 15, 20, 18), logs.map { it.target })
        assertEquals(
            listOf("Deficit Push-ups", "Deficit Push-ups", "Dips", "Pull-ups", "One-arm Dumbbell Row", "Isometric Row Hold", "Deficit Push-ups"),
            logs.map { it.exerciseName },
        )
        assertEquals(listOf(1L, 1L, 2L, 8L, 10L, 13L, 1L), logs.map { it.exerciseId })
        assertEquals(listOf(0, 1, 0, 0, 0, 0, 0), logs.map { it.setIndex })
        assertTrue(logs.single { it.exerciseName == "Isometric Row Hold" }.timed)
        assertTrue(logs.single { it.exerciseName == "One-arm Dumbbell Row" }.perSide)
        assertEquals(1_300_000L, logs[1].loggedAt)
        assertTrue(logs.all { it.weightKg == null && it.leftActual == null && it.rightActual == null })
        assertEquals(3, sessions.getLogs(1).size)
    }

    @Test
    fun `upgraded database is fully usable and Reset to original restores the plan exactly`() = runBlocking {
        createVersion1Database(v1Edited)
        val repo = WorkoutRepository(open())
        val luka = repo.getActivePlan()!!

        // A second plan can be added and activated without touching history.
        val other = repo.createPlan(PlanSpec(name = "Legs", days = listOf(DaySpec("Legs", listOf(3)))), active = true)
        assertEquals(other, repo.getActivePlan()!!.id)
        assertEquals(3, repo.getPlans().size)
        assertEquals(3, repo.getAllSessions().size)
        assertEquals(7, repo.getAllLogs().size)
        repo.setActivePlan(luka.id)

        // Reset: back to the plan exactly as it shipped, schedule, swap and warm-up included.
        assertTrue(repo.resetPlanToTemplate(luka.id))
        val days = repo.getDaysOfPlan(luka.id)
        assertEquals(listOf("Push", "Pull"), days.map { it.name })
        assertEquals(listOf("1,4", "2,5"), days.map { it.weekdays })
        assertEquals("Standard|Pull-ups|Chin-ups", days[1].swapLabels)
        assertEquals(0, days[1].swapMode)
        val reset = days.flatMap { repo.getExercisesOfDay(it.id) }
        // Day ids are new after a reset, so compare per day in order.
        val expected = v1Plan.map { it.copy(dayId = days[(it.dayId - 1).toInt()].id) }
        assertSameAsV1(expected, reset)
        assertEquals("Luka's Plan", repo.getPlan(luka.id)!!.name)
        assertEquals("Rest / easy run", repo.getPlan(luka.id)!!.restLabel(3))

        // History is untouched by plan changes and resets.
        assertEquals(3, repo.getAllSessions().size)
        assertEquals(7, repo.getAllLogs().size)
        assertEquals("neck felt tight", repo.getSession(1)!!.note)
        // A plan that is not based on a template has nothing to reset to.
        assertEquals(false, repo.resetPlanToTemplate(other))
    }

    @Test
    fun `fresh install has Ski Legs but no active plan, and never Luka's Plan`() = runBlocking {
        val repo = WorkoutRepository(open())
        val plans = repo.getPlans()
        assertEquals(listOf("Ski Legs"), plans.map { it.name })
        assertEquals(false, plans.single().active)
        assertNull(repo.getActivePlan())
        assertNull(repo.activePlan.first())
        assertTrue(repo.getActiveDays().isEmpty())
        assertEquals(SkiLegsPlan.spec, repo.planSpec(plans.single().id))

        // The first plan a new user creates (or picks in onboarding) becomes the active one.
        val id = repo.createPlan(PlanSpec(name = "Mine"))
        assertNotNull(repo.getActivePlan())
        assertEquals(id, repo.getActivePlan()!!.id)
    }

    /** A real version 2 database: Luka's Plan, a plan of the user's own, a finished workout. */
    private fun createVersion2Database() = createDatabase(2) { db ->
        db.execSQL(
            "INSERT INTO plans (id, name, note, active, templateKey, warmUp, restLabels, createdAt) VALUES " +
                "(1, 'Luka''s Plan', '', 1, 'luka', 'Arm circles\nWrist prep', '||Rest / easy run||||', 100), " +
                "(2, 'My legs', 'own plan', 0, NULL, '', '', 200)",
        )
        db.execSQL(
            "INSERT INTO days (id, planId, name, weekdays, swapLabels, swapMode, sortOrder) VALUES " +
                "(1, 1, 'Push', '1,4', '', 0, 0), (2, 2, 'Legs', '3', '', 0, 0)",
        )
        db.execSQL(
            "INSERT INTO exercises (id, dayId, name, cue, targets, restSec, estimated, optional, timed, perSide, weightKg, modes, sortOrder, note, setWeights, supersetWithNext) VALUES " +
                "(1, 1, 'Dips', 'Lean forward ~30°', '10,9,7,6', 120, 0, 0, 0, 0, NULL, 7, 0, 'elbows in', '', 0), " +
                "(2, 2, 'Lunges', 'Long step', '10,10', 75, 1, 0, 0, 1, 6.0, 7, 0, '', '6,8', 1), " +
                "(3, 2, 'Plank', '', '30,30', 45, 0, 1, 1, 0, NULL, 7, 1, '', '', 0)",
        )
        db.execSQL(
            "INSERT INTO sessions (id, dayId, dayName, startedAt, finishedAt, note, swapMode, warmupDone, skippedIds, planId, planName) VALUES " +
                "(1, 1, 'Push', 1000, 2000, 'neck felt tight', 0, 1, '', 1, 'Luka''s Plan'), " +
                "(2, 2, 'Legs', 5000, 6000, '', 0, 1, '', 2, 'My legs')",
        )
        db.execSQL(
            "INSERT INTO set_logs (sessionId, exerciseId, exerciseName, setIndex, target, actual, timed, perSide, loggedAt, weightKg) VALUES " +
                "(1, 1, 'Dips', 0, 10, 11, 0, 0, 1500, NULL), (2, 2, 'Lunges', 0, 10, 9, 0, 1, 5500, 6.0), (2, 3, 'Plank', 0, 30, 35, 1, 0, 5800, NULL)",
        )
    }

    @Test
    fun `version 2 to 3 keeps every plan and all history, and adds Ski Legs`() = runBlocking {
        createVersion2Database()
        val repo = WorkoutRepository(open())

        // Plans: both old ones unchanged, Luka still active, Ski Legs added at the end, inactive.
        val plans = repo.getPlans()
        assertEquals(listOf("Luka's Plan", "My legs", "Ski Legs"), plans.map { it.name })
        assertEquals(listOf(true, false, false), plans.map { it.active })
        assertEquals(listOf(1L, 2L), plans.take(2).map { it.id })
        assertEquals("luka", plans[0].templateKey)
        assertEquals("own plan", plans[1].note)
        assertEquals(listOf("Arm circles", "Wrist prep"), plans[0].warmUpItems(null))
        assertEquals("Rest / easy run", plans[0].restLabel(3))
        assertTrue(plans.take(2).all { it.safetyNote.isEmpty() && !it.safetyDismissed })
        assertEquals(1L, repo.getActivePlan()!!.id)

        // Days and exercises of the old plans, value for value.
        assertEquals(listOf("Push"), repo.getDaysOfPlan(1).map { it.name })
        assertEquals(listOf("Legs"), repo.getDaysOfPlan(2).map { it.name })
        val dips = repo.getExercise(1)!!
        assertEquals(listOf("Dips", "Lean forward ~30°", "10,9,7,6", 120, "elbows in"), listOf(dips.name, dips.cue, dips.targets, dips.restSec, dips.note))
        val lunges = repo.getExercise(2)!!
        assertEquals(ExerciseType.PER_SIDE, lunges.type)
        assertEquals(listOf(6.0, 8.0), decodeSetWeights(lunges.setWeights))
        assertEquals(6.0, lunges.weightKg)
        assertTrue(lunges.estimated && lunges.supersetWithNext)
        val plank = repo.getExercise(3)!!
        assertEquals(ExerciseType.TIMED, plank.type)
        assertTrue(plank.optional)

        // History.
        val sessions = repo.getAllSessions()
        assertEquals(listOf("Luka's Plan", "My legs"), sessions.map { it.planName })
        assertEquals("neck felt tight", sessions[0].note)
        val logs = repo.getAllLogs()
        assertEquals(listOf(11, 9, 35), logs.map { it.actual })
        assertEquals(listOf(null, 6.0, null), logs.map { it.weightKg })
        assertTrue(logs.all { it.leftActual == null && it.rightActual == null })

        // Ski Legs is complete and identical to the built-in definition, safety card included.
        val ski = plans[2]
        assertEquals("skilegs", ski.templateKey)
        assertEquals(SkiLegsPlan.spec, repo.planSpec(ski.id))
        assertEquals(3, ski.safetyLines().size)
        assertEquals(listOf("Day A – Strength", "Day B – Explosiveness + Stability"), repo.getDaysOfPlan(ski.id).map { it.name })
        assertEquals(14, repo.getDaysOfPlan(ski.id).sumOf { repo.getExercisesOfDay(it.id).size })
    }

    @Test
    fun `Ski Legs is added once, and Reset to original restores it`() = runBlocking {
        createVersion2Database()
        val repo = WorkoutRepository(open())
        val ski = repo.getPlans().single { it.templateKey == "skilegs" }

        // Edited like any other plan …
        val wallSit = repo.getExercises().single { it.name == "Wall sit" }
        repo.updateExercise(wallSit.copy(targets = "45,45,45", restSec = 75, cue = "my tip"))
        repo.setSafetyNote(ski.id, "only one rule")
        repo.dismissSafety(ski.id)
        assertTrue(repo.getPlan(ski.id)!!.safetyDismissed)
        // … then reset: exactly the built-in plan again.
        assertTrue(repo.resetPlanToTemplate(ski.id))
        assertEquals(SkiLegsPlan.spec, repo.planSpec(ski.id))

        // Opening again (or a later migration) does not add a second copy.
        BuiltInPlans.insertMissing(database!!.openHelper.writableDatabase)
        assertEquals(1, repo.getPlans().count { it.templateKey == "skilegs" })
    }

    @Test
    fun `Luka's template is identical to the version 1 plan`() = runBlocking {
        val repo = WorkoutRepository(open())
        val id = repo.createPlan(DefaultPlan.spec, templateKey = DefaultPlan.KEY)
        val days = repo.getDaysOfPlan(id)
        assertSameAsV1(v1Plan.map { it.copy(dayId = days[(it.dayId - 1).toInt()].id) }, days.flatMap { repo.getExercisesOfDay(it.id) })
        assertEquals(listOf("1,4", "2,5"), days.map { it.weekdays })
    }
}
