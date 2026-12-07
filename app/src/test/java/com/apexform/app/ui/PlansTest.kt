package com.apexform.app.ui

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Plans screen: new, duplicate, rename, set active, delete, and that history survives all of it.
 *
 * Runs at Robolectric's default (small) screen: with a custom screen size Robolectric never settles
 * while a dialog that contains a text field is open, whatever the dialog is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlansTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val repo get() = app.container.repo

    @Before
    fun setUp() {
        TestPlans.installLukasPlan()
    }

    private fun count(text: String, substring: Boolean = false): Int =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    private fun waitFor(text: String, substring: Boolean = false, atLeast: Int = 1) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= atLeast }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError(
                "Never saw \"$text\". On screen:\n" + rule.onAllNodes(isRoot()).printToString(maxDepth = 40),
                e,
            )
        }
    }

    @Test
    fun manage_plans() {
        // One finished workout in Luka's Plan, to prove history survives plan changes.
        runBlocking {
            val push = repo.getActiveDays().first { it.name == "Push" }
            val id = repo.startSession(push)
            repo.logSet(id, repo.getExercisesOfDay(push.id).first(), 0, 18, 18)
            repo.finishSession(id)
        }

        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("ACTIVE").assertExists()
        rule.onNodeWithText("2 workouts · 4 days a week · 13 exercises").assertExists()

        // New plan → opens its (empty) editor.
        rule.onNodeWithText("New plan").performClick()
        waitFor("Build your own")
        rule.onNodeWithText("Build your own").performClick()
        waitFor("Name your plan")
        rule.onNodeWithText("My plan").performTextReplacement("Legs and core")
        rule.onNodeWithText("Create").performClick()
        waitFor("Legs and core")
        rule.onNodeWithText("Set active").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Empty: add a workout day")

        // Duplicate Luka's Plan.
        rule.onNodeWithContentDescription("Options for Luka's Plan").performScrollTo().performClick()
        rule.onNodeWithText("Duplicate").performClick()
        waitFor("Luka's Plan copy")
        assertEquals(13 + 13 + 14, runBlocking { repo.getExercises().size })

        // Rename the copy.
        rule.onNodeWithContentDescription("Options for Luka's Plan copy").performScrollTo().performClick()
        rule.onNodeWithText("Rename").performClick()
        waitFor("Rename plan")
        rule.onNode(hasSetTextAction() and hasText("Luka's Plan copy")).performTextReplacement("Summer plan")
        rule.onNodeWithText("Save").performClick()
        waitFor("Summer plan")

        // Set it active: Today follows it.
        rule.onNodeWithContentDescription("Options for Summer plan").performScrollTo().performClick()
        rule.onAllNodes(hasText("Set active")).onLast().performClick() // the menu entry, not the card buttons
        rule.waitUntil(15_000) { runBlocking { repo.getActivePlan()?.name } == "Summer plan" }
        assertEquals(1, runBlocking { repo.getPlans().count { it.active } })
        rule.onNodeWithText("Today").performClick()
        waitFor("Summer plan", substring = true)
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Summer plan")

        // Delete asks first, and deleting the active plan activates another one.
        rule.onNodeWithContentDescription("Options for Summer plan").performScrollTo().performClick()
        rule.onNodeWithText("Delete").performClick()
        waitFor("Delete Summer plan?")
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(4, runBlocking { repo.getPlans().size })
        rule.onNodeWithContentDescription("Options for Summer plan").performScrollTo().performClick()
        rule.onNodeWithText("Delete").performClick()
        waitFor("Delete Summer plan?")
        rule.onNodeWithText("Delete").performClick()
        rule.waitUntil(15_000) { runBlocking { repo.getPlans().size } == 3 }
        // The oldest remaining plan takes over: in this test the built-in Ski Legs (seeded when the
        // database was created); on an upgraded install Luka's Plan is older.
        assertEquals(runBlocking { repo.getPlans().first().id }, runBlocking { repo.getActivePlan()!!.id })
        assertEquals(1, runBlocking { repo.getPlans().count { it.active } })
        assertEquals(13 + 14, runBlocking { repo.getExercises().size })

        // History is untouched and still knows its plan.
        val sessions = runBlocking { repo.getFinishedSessions() }
        assertEquals(1, sessions.size)
        assertEquals("Luka's Plan", sessions.single().planName)
        assertTrue(runBlocking { repo.getAllLogs() }.size == 1)
    }

    @Test
    fun no_plans_shows_empty_states() {
        runBlocking { repo.getPlans().forEach { repo.deletePlan(it.id) } }
        waitFor("No plan yet")
        rule.onNodeWithText("Go to plans").performClick()
        waitFor("No plans yet")
        rule.onNodeWithText("New plan").assertExists()
    }
}
