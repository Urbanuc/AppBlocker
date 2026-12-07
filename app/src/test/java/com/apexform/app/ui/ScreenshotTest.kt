package com.apexform.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the main screens to PNG files (build/screenshots) so the layout can be looked at
 * without a device. Not an assertion test: it only fails if a screen cannot be drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val dir = File("build/screenshots").apply { mkdirs() }

    private fun waitFor(text: String, substring: Boolean = false) =
        rule.waitUntil(15_000) { rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        rule.waitForIdle()
        // Software-draw the activity window (dialogs and menus live in other windows and are not in it).
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun onboarding() {
        waitFor("Before you start")
        shot("01-welcome")
        rule.onNodeWithText("I understand").performClick()
        waitFor("How do you want to start?")
        shot("02-choose")
        rule.onNodeWithText("Start from a template").performClick()
        waitFor("Pick a template")
        shot("03-templates")
    }

    @Test
    fun ski_legs() {
        TestPlans.installLukasPlan()
        kotlinx.coroutines.runBlocking {
            val repo = app.container.repo
            val ski = repo.getPlans().single { it.templateKey == "skilegs" }
            repo.setActivePlan(ski.id)
            val dayB = repo.getDaysOfPlan(ski.id).single { it.name.startsWith("Day B") }
            repo.assignWeekday(ski.id, java.time.LocalDate.now().dayOfWeek.value, dayB.id)
        }
        waitFor("Start workout")
        shot("30-ski-today")
        rule.onNodeWithText("Start workout").performClick()
        waitFor("Train safe")
        shot("31-ski-safety")
        rule.onNodeWithText("Got it").performClick()
        waitFor("Warm-up")
        shot("32-ski-warmup")
        rule.onNodeWithText("Skip warm-up").performClick()
        waitFor("Left done")
        shot("33-ski-left")
        rule.onNodeWithText("Left done").performClick()
        waitFor("Right done")
        shot("34-ski-right")
        // Timed per side: skip to the balance exercise and catch the hold screen.
        listOf("Skater jumps", "Squat jumps", "Line hops (side to side)").forEach { name ->
            waitFor(name)
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText("Skip rest of this exercise").performClick()
        }
        waitFor("Start 30 s · left, right")
        shot("35-ski-timed-side")
        rule.onNodeWithContentDescription("Leave workout").performClick()
        rule.onNodeWithText("Discard workout").performClick()
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Ski Legs")
        rule.onNodeWithText("Ski Legs").performClick()
        waitFor("Add workout day")
        shot("36-ski-plan")
        rule.onAllNodes(hasText("Day B – Explosiveness + Stability"))[0].performClick()
        waitFor("Add exercise")
        rule.onNodeWithText("Copenhagen plank").performScrollTo().performClick()
        waitFor("Edit exercise")
        waitFor("Set 1")
        shot("37-ski-editor")
    }

    @Test
    fun workout() {
        TestPlans.installLukasPlan()
        kotlinx.coroutines.runBlocking {
            val repo = app.container.repo
            val today = java.time.LocalDate.now().dayOfWeek.value
            repo.getActiveDays().forEach { repo.updateDay(it.copy(weekdays = if (it.name == "Pull") "$today" else "")) }
        }
        waitFor("Start Pull")
        shot("20-today-pull")
        rule.onNodeWithText("Start Pull").performClick()
        waitFor("Warm-up")
        shot("21-warmup")
        rule.onNodeWithText("Skip warm-up").performClick()
        waitFor("Set 1 of 4")
        shot("22-set")
    }

    @Test
    fun plans_and_editor() {
        TestPlans.installLukasPlan()
        waitFor("Luka's Plan", substring = true)
        shot("10-today")
        rule.onNodeWithText("Plan").performClick()
        waitFor("New plan")
        shot("11-plans")
        rule.onNodeWithText("Luka's Plan").performClick()
        waitFor("Add workout day")
        shot("12-plan")
        rule.onAllNodes(hasText("Pull"))[0].performClick()
        waitFor("Add exercise")
        shot("13-day")
        rule.onNodeWithText("Add exercise").performClick()
        waitFor("Search", substring = true)
        shot("14-library")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Add exercise")
        rule.onNodeWithText("Bicep Curls").performScrollTo().performClick()
        waitFor("Edit exercise")
        waitFor("Set 1")
        shot("15-exercise")
        rule.onNodeWithText("Different weight per set").performScrollTo()
        shot("15b-exercise-lower")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Add exercise")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Add workout day")
        rule.onNodeWithContentDescription("Plan options").performClick()
        rule.onNodeWithText("Share or export").performClick()
        waitFor("Copy code")
        shot("16-share")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Add workout day")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("New plan")
        rule.onNodeWithText("New plan").performClick()
        waitFor("Import a plan")
        shot("17-new-plan")
        rule.onNodeWithText("Import a plan").performClick()
        waitFor("Paste a share code")
        shot("18-import")
    }
}
