package com.apexform.app.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import com.apexform.app.data.WorkoutDay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The plan editor on a phone-sized screen: schedule, drag to reorder, library, custom exercises, editor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanEditorTest {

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

    private fun <T> db(block: suspend () -> T): T = runBlocking { block() }

    private fun day(name: String): WorkoutDay = db { repo.getActiveDays().first { it.name == name } }

    private fun names(dayName: String) = db { repo.getExercisesOfDay(day(dayName).id).map { it.name } }

    private fun openPushDay() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("Luka's Plan").performClick()
        waitFor("Add workout day")
        rule.onAllNodes(hasText("Push"))[0].performClick() // the day card; the week card repeats the name
        waitFor("Add exercise")
    }

    @Test
    fun weekly_schedule_assigns_any_weekday() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Luka's Plan")
        rule.onNodeWithText("Luka's Plan").performClick()
        waitFor("Add workout day")
        // The week card shows Luka's schedule, Wednesday with its own rest label.
        rule.onNodeWithText("Rest / easy run").performScrollTo().assertExists()
        assertEquals("1,4", day("Push").weekdays)

        // Saturday (plain "Rest") becomes a Pull day.
        rule.onAllNodes(hasText("Rest")).onLast().performScrollTo()
        rule.onAllNodes(hasText("Rest"))[0].performClick()
        rule.onAllNodes(hasText("Pull")).onLast().performClick()
        rule.waitUntil(15_000) { day("Pull").weekdays == "2,5,6" }

        // Monday goes from Push to rest.
        rule.onAllNodes(hasText("Push"))[1].performScrollTo().performClick()
        rule.onNodeWithText("Rest day").performClick()
        rule.waitUntil(15_000) { day("Push").weekdays == "4" }
        assertEquals("2,5,6", day("Pull").weekdays)
    }

    @Test
    fun day_editor_reorders_by_drag_and_toggles_weekdays() {
        openPushDay()
        assertEquals(listOf("Deficit Push-ups", "Dips", "Pike Push-ups"), names("Push").take(3))

        // Drag Dips up over Deficit Push-ups.
        rule.onNodeWithContentDescription("Drag Dips to reorder", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, -30f)) }
            up()
        }
        rule.waitUntil(15_000) { names("Push").take(2) == listOf("Dips", "Deficit Push-ups") }
        assertEquals(6, names("Push").size)

        // Drag Deficit Push-ups (now second) down by two places.
        rule.onNodeWithContentDescription("Drag Deficit Push-ups to reorder", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(24) { moveBy(Offset(0f, 30f)) }
            up()
        }
        rule.waitUntil(15_000) { names("Push").indexOf("Deficit Push-ups") == 3 }
        assertEquals(listOf("Dips", "Pike Push-ups", "Overhead Triceps Extension", "Deficit Push-ups"), names("Push").take(4))

        // Weekday chips: add Saturday; taking Tuesday moves it away from Pull.
        rule.onNodeWithContentDescription("Saturday, off").performClick()
        rule.waitUntil(15_000) { day("Push").weekdays == "1,4,6" }
        rule.onNodeWithContentDescription("Tuesday, off").performClick()
        rule.waitUntil(15_000) { day("Push").weekdays == "1,2,4,6" }
        assertEquals("5", day("Pull").weekdays)
    }

    @Test
    fun library_search_adds_an_exercise_and_opens_its_editor() {
        openPushDay()
        rule.onNodeWithText("Add exercise").performClick()
        waitFor("Search", substring = true)
        rule.onNode(hasSetTextAction()).performTextInput("goblet")
        waitFor("Goblet Squat")
        assertEquals(0, count("Push-ups"))
        rule.onNodeWithText("Goblet Squat").performClick()

        // Straight into the editor of the new exercise: three sets, estimated, default rest.
        waitFor("Edit exercise")
        waitFor("Set 3")
        val added = db { repo.getExercisesOfDay(day("Push").id).last() }
        assertEquals("Goblet Squat", added.name)
        assertEquals("12,12,12", added.targets)
        assertTrue(added.estimated)
        assertEquals(90, added.restSec)

        // Make it a timed hold supersetted with the next exercise, then save.
        rule.onNodeWithText("Timed hold").performClick()
        rule.onNodeWithText("Superset with next exercise").performScrollTo()
        rule.onAllNodes(androidx.compose.ui.test.isToggleable())[1].performClick()
        rule.onNodeWithText("Save").performClick()
        waitFor("Add exercise")
        val saved = db { repo.getExercise(added.id)!! }
        assertTrue(saved.timed)
        assertTrue(saved.supersetWithNext)
        rule.onNodeWithText("superset with next").assertExists()
    }

    @Test
    fun custom_exercise_is_created_inline_and_kept_in_the_library() {
        openPushDay()
        rule.onNodeWithText("Add exercise").performClick()
        waitFor("Search", substring = true)
        rule.onNode(hasSetTextAction()).performTextInput("ring dips")
        waitFor("Nothing found")
        rule.onNodeWithText("Create custom exercise").performClick()
        waitFor("Custom exercise")
        // The search text is carried over as the name.
        rule.onNode(hasSetTextAction() and hasText("ring dips")).performTextReplacement("Ring Dips")
        rule.onNodeWithText("Reps per side").performClick()
        rule.onNodeWithText("Add to day").performClick()
        waitFor("Edit exercise")
        val added = db { repo.getExercisesOfDay(day("Push").id).last() }
        assertEquals("Ring Dips", added.name)
        assertTrue(added.perSide)
        assertEquals(listOf("Ring Dips"), db { repo.getCustomExercises().map { it.name } })
    }
}
