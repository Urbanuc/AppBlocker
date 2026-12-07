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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import com.apexform.app.PendingImport
import com.apexform.app.data.PlanCodec
import com.apexform.app.data.PlanTemplates
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Share / export screen and the import flow with preview and rename. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ImportExportTest {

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

    private fun waitFor(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= 1 }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Never saw \"$text\". On screen:\n" + rule.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
        }
    }

    private fun openImport() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("New plan")
        rule.onNodeWithText("New plan").performClick()
        waitFor("Import a plan")
        rule.onNodeWithText("Import a plan").performClick()
    }

    @Test
    fun export_shows_a_share_code_for_the_plan() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("Luka's Plan").performClick()
        waitFor("Add workout day")
        rule.onNodeWithContentDescription("Plan options").performClick()
        rule.onNodeWithText("Share or export").performClick()
        waitFor("Copy code")
        val expected = runBlocking { PlanCodec.toShareCode(repo.planSpec(repo.getActivePlan()!!.id)!!) }
        rule.onNodeWithText(expected).assertExists()
        rule.onNodeWithText("Save as JSON file").assertExists()
        // Friends is off: there is no way to send it to anyone from here.
        assertEquals(0, count("Send to a friend", substring = true))
    }

    @Test
    fun import_validates_previews_renames_and_adds_a_copy() {
        openImport()
        waitFor("Paste a share code")

        // Rubbish is refused with a reason, nothing is created.
        rule.onNode(hasSetTextAction()).performTextReplacement("APEX1:this-is-not-a-plan")
        rule.onNodeWithText("Preview").performClick()
        waitFor("mistyped", substring = true)
        assertEquals(2, runBlocking { repo.getPlans().size })

        // A real code: preview first.
        rule.onNode(hasSetTextAction()).performTextReplacement(PlanCodec.toShareCode(PlanTemplates.upperLower.spec))
        rule.onNodeWithText("Preview").performClick()
        waitFor("Check the plan")
        rule.onNodeWithText("2 workout days · 4 days a week · 12 exercises").assertExists()
        rule.onNodeWithText("Goblet Squat").performScrollTo().assertExists()
        assertEquals("still only a preview", 2, runBlocking { repo.getPlans().size })

        // Rename, then import.
        rule.onNode(hasSetTextAction() and hasText("Upper / Lower")).performScrollTo().performTextReplacement("Borrowed plan")
        rule.onNodeWithText("Import plan").performClick()
        waitFor("Borrowed plan")
        waitFor("Add workout day")
        val plans = runBlocking { repo.getPlans() }
        assertEquals(listOf("Ski Legs", "Luka's Plan", "Borrowed plan"), plans.map { it.name })
        // The copy is not made active unless asked, and it is not tied to a template.
        assertTrue(plans[1].active)
        assertEquals(null, plans[2].templateKey)
        assertEquals(PlanTemplates.upperLower.spec.copy(name = "Borrowed plan"), runBlocking { repo.planSpec(plans[2].id) })
    }

    @Test
    fun plan_from_a_friend_goes_through_the_same_preview() {
        // What the Friends tab hands over when "Preview" is tapped on a received plan.
        app.container.pendingImport = PendingImport(PlanCodec.toShareCode(PlanTemplates.beginner.spec), from = "miha")
        openImport()
        waitFor("miha sent you a plan")
        rule.onNodeWithText("1 workout day · 3 days a week · 6 exercises").assertExists()
        assertEquals(2, runBlocking { repo.getPlans().size })
        rule.onNodeWithText("Make it my active plan").performScrollTo()
        rule.onNode(androidx.compose.ui.test.isToggleable()).performClick()
        rule.onNodeWithText("Import plan").performClick()
        waitFor("Add workout day")
        assertEquals("Beginner Full Body", runBlocking { repo.getActivePlan()!!.name })
        assertEquals(3, runBlocking { repo.getPlans().size })
    }
}
