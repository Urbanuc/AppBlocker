package com.apexform.app.ui

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.MainActivity
import com.apexform.app.timer.RestTimer
import com.apexform.app.timer.TimerKind
import com.apexform.app.timer.TimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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

/**
 * Smoke test of the real app (activity, navigation, ViewModels, Room, timer) on the JVM:
 * start a workout, log a set, rest, fix the set, finish early and visit every tab.
 *
 * Robolectric fast-forwards virtual time while the countdown ring animates, so the rest period
 * passes "instantly" here. The test therefore records the timer states instead of watching the
 * rest screen; the timer's own buttons are covered in RestTimerTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi") // a typical phone, so layout problems show up
class WorkoutFlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val started = mutableListOf<TimerState>()
    private val finished = mutableListOf<TimerState>()

    @Before
    fun setUp() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        TestPlans.installLukasPlan()
        scope.launch { RestTimer.state.collect { it?.let(started::add) } }
        scope.launch { RestTimer.finished.collect(finished::add) }
    }

    @After
    fun tearDown() {
        scope.cancel()
        RestTimer.cancel()
    }

    private fun exists(text: String, substring: Boolean = false): Boolean =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(vararg anyOf: String, substring: Boolean = false) {
        try {
            rule.waitUntil(15_000) { anyOf.any { exists(it, substring) } }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // Show what is on screen instead, which is what makes a failure readable.
            throw AssertionError(
                "Never saw \"${anyOf.joinToString(" / ")}\". Timer: ${RestTimer.state.value}. On screen:\n" +
                    rule.onAllNodes(isRoot()).printToString(maxDepth = 40),
                e,
            )
        }
    }

    @Test
    fun startLogRestFinishAndBrowseTabs() {
        // Today opens on today's workout or, on a rest day, on the rest card with "Train anyway".
        waitFor("Rest day", "Start ", substring = true)
        if (exists("Rest day")) {
            rule.onNodeWithText("Push").performScrollTo().performClick()
            waitFor("Start Push")
        }
        val pushDay = exists("Start Push")
        val firstExercise = if (pushDay) "Deficit Push-ups" else "Inverted Rows"
        val firstTarget = if (pushDay) 18 else 16
        rule.onNodeWithText(firstExercise).assertExists()
        rule.onNode(hasText("Start ", substring = true)).performClick()

        // Warm-up checklist, then the first set.
        waitFor("Warm-up")
        rule.onNodeWithText("1 easy set of $firstExercise").assertExists()
        rule.onNodeWithText("Skip warm-up").performClick()
        waitFor("Set 1 of 4")
        rule.onNodeWithText(firstExercise).assertIsDisplayed()
        rule.onNodeWithText("target $firstTarget reps").assertExists()

        // One rep less than planned, then Done: the set is logged and the rest timer starts by itself.
        rule.onNodeWithText("−").performClick()
        waitFor("${firstTarget - 1}")
        rule.onNodeWithText("Done").performClick()
        waitFor("Set 2 of 4")
        val rest = started.single { it.kind == TimerKind.REST }
        assertEquals(120_000L, rest.totalMs)
        assertTrue(rest.label, rest.label.contains("set 2"))
        // It ran to zero (virtual time) and handed over to the next set.
        assertEquals(listOf(rest), finished)
        rule.onNodeWithText("${firstTarget - 1}", substring = true).assertExists() // the logged chip

        // Go back to the logged set and fix it.
        rule.onNodeWithContentDescription("Previous set").performClick()
        waitFor("Save fix")
        rule.onNodeWithText("+").performClick()
        rule.onNodeWithText("Save fix").performClick()
        waitFor("Done")
        rule.onNodeWithText("Set 2 of 4").assertExists()

        // Finish early: summary with one set and the corrected reps.
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Finish workout now").performClick()
        waitFor(" done", substring = true)
        rule.onNodeWithText("sets").assertExists()
        rule.onNodeWithText("$firstTarget").assertExists()
        rule.onNodeWithText("Done").performClick()
        waitFor("Done for today")

        // Every tab renders.
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("ACTIVE").assertExists()
        rule.onNodeWithText("Progress").performClick()
        waitFor("workout streak")
        waitFor("Volume per week")
        rule.onNodeWithText("Friends").performClick()
        waitFor("Friends is off")
        rule.onNodeWithText("Turn on Friends").performClick()
        waitFor("Firebase is not set up")
    }
}
