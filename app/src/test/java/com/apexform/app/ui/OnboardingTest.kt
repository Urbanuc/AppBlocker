package com.apexform.app.ui

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** First start on a fresh install, and that an existing install never sees it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val repo get() = app.container.repo
    private val settings get() = app.container.settings.state.value

    private fun count(text: String, substring: Boolean = false): Int =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    private fun waitFor(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= 1 }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Never saw \"$text\". On screen:\n" + rule.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
        }
    }

    private fun passSafetyNote() {
        waitFor("Before you start")
        rule.onNodeWithText("Apex Form gives general fitness guidance. It is not medical advice.").assertExists()
        rule.onNodeWithText("Stop if something hurts", substring = true).assertExists()
        // Only the built-in Ski Legs is there on a fresh install, not active; never Luka's Plan.
        assertEquals(listOf("Ski Legs"), runBlocking { repo.getPlans() }.map { it.name })
        assertNull(runBlocking { repo.getActivePlan() })
        assertFalse(settings.onboarded)
        rule.onNodeWithText("I understand").performClick()
        waitFor("How do you want to start?")
        rule.onNodeWithText("Build your own plan").assertExists()
        rule.onNodeWithText("Start from a template").assertExists()
    }

    @Test
    fun fresh_install_starts_from_a_template() {
        passSafetyNote()
        rule.onNodeWithText("Start from a template").performClick()
        waitFor("Pick a template")
        listOf(
            "Beginner Full Body", "Push / Pull / Legs · 3 days", "Push / Pull / Legs · 6 days",
            "Upper / Lower", "Calisthenics Basics", "Ski Legs", "Luka's Push/Pull", "Empty plan",
        ).forEach { rule.onNodeWithText(it).performScrollTo().assertExists() }

        rule.onNodeWithText("Upper / Lower").performScrollTo().performClick()
        // Straight into the app, on Today, following the new active plan.
        waitFor("Progress") // the bottom bar: onboarding is gone
        waitFor("· Upper / Lower", substring = true)
        val plan = runBlocking { repo.getActivePlan()!! }
        assertEquals("Upper / Lower", plan.name)
        assertEquals("upperlower", plan.templateKey)
        assertEquals(listOf("Upper", "Lower"), runBlocking { repo.getActiveDays().map { it.name } })
        assertEquals(12, runBlocking { repo.getActiveDays().sumOf { repo.getExercisesOfDay(it.id).size } })
        assertTrue(settings.onboarded)
        assertEquals(0, count("How do you want to start?"))
    }

    @Test
    fun fresh_install_builds_its_own_plan() {
        passSafetyNote()
        rule.onNodeWithText("Build your own plan").performClick()
        waitFor("Name your plan")
        rule.onNode(hasSetTextAction()).performTextReplacement("Garage plan")
        rule.onNodeWithText("Create plan").performClick()
        // Lands in the editor of the new, empty plan.
        waitFor("No workout days yet")
        rule.onNodeWithText("Garage plan").assertExists()
        rule.onNodeWithText("ACTIVE").assertExists()
        val plan = runBlocking { repo.getActivePlan()!! }
        assertEquals("Garage plan", plan.name)
        assertNull(plan.templateKey)
        assertTrue(runBlocking { repo.getActiveDays() }.isEmpty())
        assertTrue(settings.onboarded)
    }

    @Test
    fun onboarding_can_be_skipped_and_does_not_come_back() {
        passSafetyNote()
        rule.onNodeWithText("Skip for now").performClick()
        waitFor("No plan yet")
        assertTrue(settings.onboarded)
        assertNull(runBlocking { repo.getActivePlan() })
        rule.onNodeWithText("Go to plans").performClick()
        waitFor("Ski Legs")
        assertEquals(0, count("How do you want to start?"))
    }

    @Test
    fun picking_ski_legs_activates_the_built_in_plan_instead_of_copying_it() {
        passSafetyNote()
        rule.onNodeWithText("Start from a template").performClick()
        waitFor("Pick a template")
        rule.onNodeWithText("Ski Legs").performScrollTo().performClick()
        waitFor("Progress")
        val plans = runBlocking { repo.getPlans() }
        assertEquals(listOf("Ski Legs"), plans.map { it.name })
        assertTrue(plans.single().active)
    }

    @Test
    fun existing_install_skips_onboarding_entirely() {
        // An upgraded install already has Luka's Plan when the app starts.
        TestPlans.installLukasPlan()
        waitFor("Luka's Plan", substring = true)
        rule.onNodeWithText("Today").assertExists()
        assertEquals(0, count("How do you want to start?"))
        assertEquals(0, count("Before you start"))
    }
}
