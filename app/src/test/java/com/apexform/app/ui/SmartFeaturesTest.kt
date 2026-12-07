package com.apexform.app.ui

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import com.apexform.app.data.DaySpec
import com.apexform.app.data.ExerciseSpec
import com.apexform.app.data.PlanSpec
import com.apexform.app.domain.Stats
import com.apexform.app.timer.RestTimer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Smart features on a plan that is not Luka's: a custom plan built from scratch. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SmartFeaturesTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val repo get() = app.container.repo

    @After
    fun tearDown() = RestTimer.cancel()

    private fun count(text: String, substring: Boolean = false): Int =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    private fun waitFor(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= 1 }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Never saw \"$text\". Timer: ${RestTimer.state.value}. On screen:\n" + rule.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
        }
    }

    /**
     * Waits for a database state. The main looper is idled on every check: a ViewModel coroutine
     * that makes several database calls in a row needs it to continue between them.
     */
    private fun waitForDb(condition: suspend () -> Boolean) = rule.waitUntil(15_000) {
        rule.waitForIdle()
        runBlocking { condition() }
    }

    /** Exercises of the active plan (every install also has the built-in Ski Legs). */
    private suspend fun activeExercises() = repo.getActiveDays().flatMap { repo.getExercisesOfDay(it.id) }

    /** A user's own plan with one workout scheduled for today. */
    private fun installOwnPlan(vararg exercises: ExerciseSpec): Long = runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.container.settings.update { it.copy(onboarded = true) }
        repo.createPlan(
            PlanSpec(name = "Garage plan", days = listOf(DaySpec("Legs", listOf(LocalDate.now().dayOfWeek.value), exercises = exercises.toList()))),
            active = true,
        )
    }

    @Test
    fun workout_runs_on_a_custom_plan_and_offers_recalibration() {
        installOwnPlan(
            ExerciseSpec("Goblet Squat", targets = listOf(12, 12), restSec = 45, estimated = true, weightKg = 10.0, setWeights = listOf(10.0, 12.5)),
        )
        waitFor("Start Legs")
        rule.onNodeWithText("Start Legs").performClick()

        // No warm-up list in this plan: straight to set 1, with the weight of that set.
        waitFor("Set 1 of 2")
        rule.onNodeWithText("Goblet Squat").assertExists()
        rule.onNodeWithText("10 kg", substring = true).assertExists()
        rule.onNodeWithText("Stop set 1 with about 2 reps left.").assertExists()
        repeat(3) { rule.onNodeWithText("+").performClick() }
        waitFor("15")
        rule.onNodeWithText("Done").performClick()
        // Rest runs (in virtual time) and set 2 shows its own weight.
        waitFor("Set 2 of 2")
        rule.onNodeWithText("12.5 kg", substring = true).assertExists()
        rule.onNodeWithText("Done").performClick()

        // Summary: recalibration from the first set (15 → 15 / 12).
        waitFor("Legs done")
        waitFor("Use 15/12") // suggestions are computed right after the summary appears
        rule.onNodeWithText("Use 15/12").performScrollTo().performClick()
        waitForDb { activeExercises().single().targets == "15,12" }
        assertFalse(runBlocking { activeExercises().single().estimated })

        // The logged sets carry the plan and the weights.
        val session = runBlocking { repo.getFinishedSessions().single() }
        assertEquals("Garage plan", session.planName)
        assertEquals(listOf(10.0, 12.5), runBlocking { repo.getAllLogs().map { it.weightKg } })
        assertEquals(listOf(15, 12), runBlocking { repo.getAllLogs().map { it.actual } })
    }

    @Test
    fun missing_the_first_set_offers_to_lower_on_any_plan() {
        installOwnPlan(ExerciseSpec("Squats", targets = listOf(20, 18, 16), restSec = 30))
        waitFor("Start Legs")
        rule.onNodeWithText("Start Legs").performClick()
        waitFor("Set 1 of 3")
        repeat(4) { rule.onNodeWithText("−").performClick() }
        waitFor("16")
        rule.onNodeWithText("Done").performClick()
        waitFor("Set 2 of 3")
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Finish workout now").performClick()
        waitFor("Legs done")
        // 20 → 17, 18 → 15, 16 → 14.
        waitFor("Lower to 17/15/14")
        rule.onNodeWithText("Lower to 17/15/14").performScrollTo().performClick()
        waitForDb { activeExercises().single().targets == "17,15,14" }
    }

    @Test
    fun progression_and_charts_follow_the_exercise_across_plans() {
        // Two sessions of Dips in Luka's Plan, both hitting every target …
        TestPlans.installLukasPlan()
        runBlocking {
            val push = repo.getActiveDays().first { it.name == "Push" }
            val dips = repo.getExercisesOfDay(push.id).first { it.name == "Dips" }
            val id = repo.startSession(push)
            listOf(9, 8, 6, 5).forEachIndexed { i, reps -> repo.logSet(id, dips, i, reps, reps) }
            repo.finishSession(id)
            val started = repo.getSession(id)!!
            repo.updateSession(started.copy(startedAt = started.startedAt - 3 * 86_400_000L, finishedAt = started.startedAt - 3 * 86_400_000L + 1000))
        }
        // … then the same exercise in a different plan.
        installOwnPlan(ExerciseSpec("Dips", targets = listOf(9, 8, 6, 5), restSec = 30))
        waitFor("Start Legs")
        rule.onNodeWithText("Start Legs").performClick()
        for (set in 1..4) {
            waitFor("Set $set of 4")
            rule.onNodeWithText("Done").performClick()
        }
        waitFor("Legs done")
        // Second session in a row with all targets hit, although the first was in another plan.
        waitFor("+1 rep → 10/9/7/6")

        val sessions = runBlocking { repo.getFinishedSessions() }
        val logs = runBlocking { repo.getAllLogs() }
        assertEquals(setOf("Luka's Plan", "Garage plan"), sessions.map { it.planName }.toSet())
        // One chart line and one personal best for Dips, over both plans.
        assertEquals(listOf(28, 28), Stats.exerciseHistory("Dips", sessions, logs).map { it.total })
        assertEquals(1, Stats.personalBests(logs).count { it.exerciseName == "Dips" })
    }

    @Test
    fun test_your_max_proposes_starting_targets_for_a_new_exercise() {
        installOwnPlan(ExerciseSpec("Squats", targets = listOf(20), restSec = 30))
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Garage plan")
        rule.onNodeWithText("Garage plan").performClick()
        waitFor("Add workout day")
        rule.onAllNodes(hasText("Legs"))[0].performClick()
        waitFor("Add exercise")
        rule.onNodeWithText("Add exercise").performClick()
        waitFor("Search", substring = true)
        rule.onNode(hasSetTextAction()).performTextInput("pull-ups")
        waitFor("Negative Pull-ups")
        rule.onAllNodes(hasText("Pull-ups"))[0].performClick()

        // A new exercise opens with the helper ready.
        waitFor("Max reps in one set")
        rule.onNode(hasSetTextAction() and hasText("Max reps in one set")).performTextInput("10")
        waitFor("Suggested start: 6 / 5 / 5 reps")
        rule.onNodeWithText("Use these").performClick()
        waitFor("Test your max") // collapsed again
        rule.onNodeWithText("Save").performClick()
        waitFor("Add exercise")
        val added = runBlocking { repo.getExercises().first { it.name == "Pull-ups" } }
        assertEquals("6,5,5", added.targets)
        assertFalse("numbers from a real test are no estimate", added.estimated)
        assertTrue(runBlocking { activeExercises().size } == 2)
    }
}
