package com.apexform.app.ui

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import com.apexform.app.data.Session
import com.apexform.app.data.WorkoutDay
import com.apexform.app.timer.RestTimer
import com.apexform.app.timer.TimerKind
import com.apexform.app.timer.TimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Drives the screens the main flow test does not reach: swap toggle, timed hold, editor, settings, history. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensSmokeTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val repo get() = app.container.repo
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val finished = mutableListOf<TimerState>()

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        scope.launch { RestTimer.finished.collect(finished::add) }
        TestPlans.installLukasPlan()
    }

    @After
    fun tearDown() {
        scope.cancel()
        RestTimer.cancel()
    }

    /** Makes [name] the workout planned for today, whatever weekday the test runs on. */
    private fun planForToday(name: String): WorkoutDay = runBlocking {
        val today = LocalDate.now().dayOfWeek.value
        repo.getActiveDays().forEach { day ->
            repo.updateDay(day.copy(weekdays = if (day.name == name) "$today" else ""))
        }
        repo.getActiveDays().first { it.name == name }
    }

    private fun count(text: String, substring: Boolean = false): Int =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    private fun waitFor(text: String, substring: Boolean = false, atLeast: Int = 1) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= atLeast }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError(
                "Never saw \"$text\". Timer: ${RestTimer.state.value}. On screen:\n" +
                    rule.onAllNodes(isRoot()).printToString(maxDepth = 40),
                e,
            )
        }
    }

    private fun waitUntilGone(text: String) = rule.waitUntil(15_000) { count(text) == 0 }

    @Test
    fun pullDay_swapToggle_and_timedHold() {
        planForToday("Pull")
        waitFor("Start Pull")
        rule.onNodeWithText("Inverted Rows").assertExists()
        rule.onNodeWithText("Bicep Curls").assertExists()

        // Sunny-day swap: Chin-ups replace the rows and the curls are dropped.
        rule.onNodeWithText("Chin-ups").performClick()
        waitFor("Chin-ups", atLeast = 2) // the toggle and the exercise
        waitUntilGone("Inverted Rows")
        assertEquals(0, count("Bicep Curls"))
        rule.onNodeWithText("Standard").performClick()
        waitFor("Inverted Rows")

        // Skip ahead to the timed finisher.
        rule.onNodeWithText("Start Pull").performClick()
        waitFor("Skip warm-up")
        rule.onNodeWithText("Skip warm-up").performClick()
        for (name in listOf("Inverted Rows", "One-arm Dumbbell Row", "Rear-delt Raises", "Bicep Curls")) {
            waitFor(name)
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText("Skip rest of this exercise").performClick()
        }
        waitFor("Isometric Row Hold")
        rule.onNodeWithText("Set 1 of 2").assertExists()

        // Hold 1: get-ready countdown, 20 s hold, logged by itself, then 60 s rest (virtual time).
        rule.onNodeWithText("Start 20 s hold").performClick()
        waitFor("Set 2 of 2")
        assertEquals(listOf(TimerKind.PREP, TimerKind.HOLD, TimerKind.REST), finished.map { it.kind })
        assertEquals(20_000L, finished[1].totalMs)
        assertEquals(60_000L, finished[2].totalMs)

        // Hold 2 is the last set of the workout: straight to the summary.
        rule.onNodeWithText("Start 20 s hold").performClick()
        waitFor("Pull done")
        rule.onNodeWithText("Plus 40 s of timed holds.").assertExists()
        val logs = runBlocking { repo.getAllLogs() }
        assertEquals(listOf(20, 20), logs.map { it.actual })
        assertTrue(logs.all { it.timed })
    }

    @Test
    fun editor_settings_and_history() {
        // A finished workout from yesterday, so Progress has something to show.
        runBlocking {
            val push = repo.getActiveDays().first { it.name == "Push" }
            val dips = repo.getExercises().first { it.name == "Dips" }
            val start = System.currentTimeMillis() - 24 * 3_600_000L
            val id = repo.startSession(push)
            repo.updateSession(Session(id = id, dayId = push.id, dayName = "Push", startedAt = start, warmupDone = true))
            repo.logSet(id, dips, 0, 9, 9)
            repo.logSet(id, dips, 1, 8, 7)
            repo.updateSession(repo.getSession(id)!!.copy(finishedAt = start + 30 * 60_000L, note = "neck felt tight"))
        }

        // Plans → Luka's Plan → Push → edit Dips: add a fifth set and save.
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("Luka's Plan").performClick()
        waitFor("Add workout day")
        rule.onAllNodes(hasText("Push"))[0].performClick()
        waitFor("Dips")
        rule.onNodeWithText("Dips").performScrollTo().performClick()
        waitFor("Edit exercise")
        waitFor("Set 4")
        rule.onNodeWithText("Add set").performScrollTo().performClick()
        waitFor("Set 5")
        rule.onNodeWithText("Save").performClick()
        waitFor("9/8/6/5/5")
        assertEquals("9,8,6,5,5", runBlocking { repo.getExercises().first { it.name == "Dips" }.targets })

        // Reset to original brings the plan back exactly.
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Add workout day")
        rule.onNodeWithContentDescription("Plan options").performClick()
        rule.onNodeWithText("Reset to original").performClick()
        waitFor("Reset Luka's Plan?")
        rule.onNodeWithText("Reset").performClick()
        rule.waitUntil(15_000) { runBlocking { repo.getExercises().first { it.name == "Dips" }.targets } == "9,8,6,5" }

        // Settings: default rest goes up in 15 s steps.
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("New plan")
        rule.onNodeWithText("Today").performClick()
        rule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Default rest")
        rule.onNodeWithText("90 s").assertExists()
        rule.onNodeWithText("+").performClick()
        waitFor("105 s")
        rule.onNodeWithText("Export").performScrollTo().assertExists()
        rule.onNodeWithContentDescription("Back").performClick()

        // Progress → history → every set of that workout.
        rule.onNodeWithText("Progress").performClick()
        waitFor("Volume per week")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("neck felt tight"))
        rule.onNodeWithText("neck felt tight").performClick()
        waitFor("Session note")
        rule.onNodeWithText("neck felt tight").assertExists()
        rule.onNodeWithText("9 reps").assertExists()
        rule.onNodeWithText("7 reps").assertExists()
        rule.onNodeWithText("target 8").assertExists()
    }
}
