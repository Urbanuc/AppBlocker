package com.apexform.app.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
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
import com.apexform.app.data.ExerciseType
import com.apexform.app.data.Plan
import com.apexform.app.data.SkiLegsPlan
import com.apexform.app.data.type
import com.apexform.app.timer.RestTimer
import com.apexform.app.timer.TimerKind
import com.apexform.app.timer.TimerState
import com.apexform.app.ui.components.howToUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** A Ski Legs workout end to end: safety card, warm-up, per-side counting and holds, history, editing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SkiLegsTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp
    private val repo get() = app.container.repo
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val finished = mutableListOf<TimerState>()

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // An upgraded install: Luka's Plan active, Ski Legs added next to it.
        TestPlans.installLukasPlan()
        scope.launch { RestTimer.finished.collect(finished::add) }
    }

    @After
    fun tearDown() {
        scope.cancel()
        RestTimer.cancel()
    }

    private fun count(text: String, substring: Boolean = false): Int =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    private fun waitFor(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(15_000) { count(text, substring) >= 1 }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError(
                "Never saw \"$text\". Timer: ${RestTimer.state.value}. On screen:\n" + rule.onAllNodes(isRoot()).printToString(maxDepth = 40),
                e,
            )
        }
    }

    private fun waitForDb(condition: suspend () -> Boolean) = rule.waitUntil(15_000) {
        rule.waitForIdle()
        runBlocking { condition() }
    }

    private fun skiLegs(): Plan = runBlocking { repo.getPlans().single { it.templateKey == SkiLegsPlan.KEY } }

    /** Makes Ski Legs the active plan with [dayName] on today's weekday. */
    private fun trainToday(dayName: String) = runBlocking {
        val plan = skiLegs()
        repo.setActivePlan(plan.id)
        val day = repo.getDaysOfPlan(plan.id).single { it.name == dayName }
        repo.assignWeekday(plan.id, LocalDate.now().dayOfWeek.value, day.id)
    }

    private fun leaveAndDiscard() {
        rule.onNodeWithContentDescription("Leave workout").performClick()
        waitFor("Discard workout")
        rule.onNodeWithText("Discard workout").performClick()
        waitFor("Start", substring = true)
        rule.waitUntil(15_000) { count("Resume workout") == 0 && count("Start Day A – Strength") == 1 }
    }

    @Test
    fun ski_legs_is_there_next_to_lukas_plan() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Ski Legs")
        rule.onNodeWithText("Luka's Plan").assertExists()
        rule.onNodeWithText("Ski Legs").performClick()
        waitFor("Add workout day")
        rule.onNodeWithText("Do Day A and Day B on separate days, with at least one rest day in between.").assertExists()
        // Each day shows in the day list and in the week (Wed, Sat).
        assertEquals(2, count("Day A – Strength"))
        assertEquals(2, count("Day B – Explosiveness + Stability"))
        // Not active: Luka's Plan still is.
        rule.onNodeWithText("Set active").assertExists()
        assertEquals("Luka's Plan", runBlocking { repo.getActivePlan()!!.name })
    }

    @Test
    fun safety_card_shows_every_workout_until_hidden_for_good() {
        trainToday("Day A – Strength")
        waitFor("Start Day A – Strength")

        // 1st workout: the card, then the warm-up checklist.
        rule.onNodeWithText("Start Day A – Strength").performClick()
        waitFor("Train safe")
        rule.onNodeWithText("Stop right away if you feel SHARP pain in your knee or ankle. Burning muscles are fine.").assertExists()
        rule.onNodeWithText("Land softly on every jump, knees out over toes, never caving in.").assertExists()
        rule.onNodeWithText("Get the movement right first, then add reps or jump higher.").assertExists()
        rule.onNodeWithText("Got it").performClick()
        waitFor("Warm-up")
        listOf(
            "Jumping in place – 1 min",
            "Leg swings – 10 front/back + 10 side/side per leg",
            "Bodyweight squats – 10",
            "Lunges – 5 per leg",
        ).forEach { rule.onNodeWithText(it).assertExists() }
        assertFalse(skiLegs().safetyDismissed)
        leaveAndDiscard()

        // 2nd workout: shown again; this time "don't show again".
        rule.onNodeWithText("Start Day A – Strength").performClick()
        waitFor("Train safe")
        rule.onNodeWithText("Don't show again for this plan").performClick()
        rule.onNodeWithText("Got it").performClick()
        waitFor("Warm-up")
        waitForDb { skiLegs().safetyDismissed }
        leaveAndDiscard()

        // 3rd workout: straight to the warm-up.
        rule.onNodeWithText("Start Day A – Strength").performClick()
        waitFor("Warm-up")
        assertEquals(0, count("Train safe"))
    }

    @Test
    fun reps_per_side_count_left_then_right_and_go_to_history() {
        trainToday("Day A – Strength")
        waitFor("Start Day A – Strength")
        rule.onNodeWithText("Start Day A – Strength").performClick()
        waitFor("Got it")
        rule.onNodeWithText("Got it").performClick()
        waitFor("Skip warm-up")
        rule.onNodeWithText("Skip warm-up").performClick()

        // Bulgarian split squat, set 1: tip, How to, left side first.
        waitFor("Set 1 of 3")
        rule.onNodeWithText("Bulgarian split squat").assertExists()
        rule.onNodeWithText("Back foot on a chair. Front knee over toes, don't let it cave in.").assertExists()
        rule.onNodeWithText("target 8 reps per side").assertExists()
        rule.onNodeWithText("Left done").assertExists()

        // "How to" opens a YouTube search for the exercise's form.
        rule.onNodeWithText("How to", substring = true).performClick()
        val opened: Intent = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("https://www.youtube.com/results?search_query=Bulgarian+split+squat+form", opened.data.toString())

        // Left: 7, right: 8.
        rule.onNodeWithText("−").performClick()
        waitFor("7")
        rule.onNodeWithText("Left done").performClick()
        waitFor("Right done")
        rule.onNodeWithText("Left: 7 reps · change").assertExists()
        rule.onNodeWithText("Right done").performClick()

        // Logged with both sides; the weaker side is the set's result. Rest is 90 s.
        waitForDb { repo.getAllLogs().any { it.exerciseName == "Bulgarian split squat" } }
        val log = runBlocking { repo.getAllLogs().single { it.exerciseName == "Bulgarian split squat" } }
        assertEquals(listOf(7, 8, 7), listOf(log.leftActual, log.rightActual, log.actual))
        assertTrue(log.perSide)
        waitFor("Set 2 of 3")
        assertEquals(90_000L, finished.single { it.kind == TimerKind.REST }.totalMs)

        // Finish and look it up in the history.
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Finish workout now").performClick()
        waitFor("Day A – Strength done")
        rule.onNodeWithText("Done").performClick()
        waitFor("Done for today")
        rule.onNodeWithText("Progress").performClick()
        waitFor("Volume per week")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("· Ski Legs", substring = true))
        rule.onNodeWithText("· Ski Legs", substring = true).performClick()
        waitFor("Session note")
        rule.onNodeWithText("L 7 · R 8 reps").assertExists()
        assertEquals("Ski Legs", runBlocking { repo.getFinishedSessions().single().planName })
    }

    @Test
    fun timed_holds_and_timed_per_side_run_their_countdowns() {
        trainToday("Day B – Explosiveness + Stability")
        waitFor("Start workout")
        rule.onNodeWithText("Start workout").performClick()
        waitFor("Got it")
        rule.onNodeWithText("Got it").performClick()
        waitFor("Skip warm-up")
        rule.onNodeWithText("Skip warm-up").performClick()
        for (name in listOf("Skater jumps", "Squat jumps")) {
            waitFor(name)
            rule.onNodeWithContentDescription("More").performClick()
            rule.onNodeWithText("Skip rest of this exercise").performClick()
        }

        // Line hops: one 20 s countdown (after the get-ready one), then 45 s rest; all in virtual time.
        waitFor("Line hops (side to side)")
        rule.onNodeWithText("Start 20 s hold").performClick()
        waitFor("Set 2 of 3")
        assertEquals(listOf(TimerKind.PREP, TimerKind.HOLD, TimerKind.REST), finished.map { it.kind })
        assertEquals(listOf(20_000L, 45_000L), finished.drop(1).map { it.totalMs })
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Skip rest of this exercise").performClick()
        finished.clear()

        // Single-leg balance: left 30 s, switch, right 30 s, one logged set, then 30 s rest.
        waitFor("Single-leg balance on a folded towel")
        rule.onNodeWithText("Sets 1–2 eyes open, set 3 eyes closed.").assertExists()
        rule.onNodeWithText("Start 30 s · left, right").performClick()
        waitFor("Set 2 of 3")
        assertEquals(
            listOf(TimerKind.PREP, TimerKind.HOLD, TimerKind.PREP, TimerKind.HOLD, TimerKind.REST),
            finished.map { it.kind },
        )
        assertEquals(listOf("Single-leg balance on a folded towel · left", "Single-leg balance on a folded towel · right"), finished.filter { it.kind == TimerKind.HOLD }.map { it.label })
        assertEquals(listOf(30_000L, 30_000L), finished.filter { it.kind == TimerKind.HOLD }.map { it.totalMs })
        assertEquals(30_000L, finished.last().totalMs)
        val logs = runBlocking { repo.getAllLogs() }
        val hops = logs.single { it.exerciseName == "Line hops (side to side)" }
        assertEquals(listOf(20, null, null), listOf(hops.actual, hops.leftActual, hops.rightActual))
        assertTrue(hops.timed)
        val balance = logs.single { it.exerciseName == "Single-leg balance on a folded towel" }
        assertEquals(listOf(30, 30, 30), listOf(balance.actual, balance.leftActual, balance.rightActual))
        assertTrue(balance.timed && balance.perSide)

        // A logged per-side hold can be fixed side by side.
        rule.onNodeWithContentDescription("Previous set").performClick()
        waitFor("Next: right side")
        rule.onNodeWithText("−").performClick()
        rule.onNodeWithText("Next: right side").performClick()
        waitFor("Save fix")
        rule.onNodeWithText("Save fix").performClick()
        waitForDb { repo.getAllLogs().single { it.exerciseName == "Single-leg balance on a folded towel" }.leftActual == 25 }
        val fixed = runBlocking { repo.getAllLogs().single { it.exerciseName == "Single-leg balance on a folded towel" } }
        assertEquals(listOf(25, 25, 30), listOf(fixed.actual, fixed.leftActual, fixed.rightActual))
    }

    @Test
    fun everything_in_ski_legs_is_editable() {
        waitFor("Plan")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Ski Legs")
        rule.onNodeWithText("Ski Legs").performClick()
        waitFor("Day B – Explosiveness + Stability")
        rule.onAllNodes(hasText("Day B – Explosiveness + Stability"))[0].performClick() // the day card, not the week row
        waitFor("Add exercise")
        rule.onNodeWithText("Side plank").performScrollTo().performClick()
        waitFor("Edit exercise")
        waitFor("Set 3")
        // The new type is selected, the tip is the editable "Tip" field.
        rule.onNode(hasText("Timed per side") and isSelected()).assertExists()
        rule.onNodeWithText("Straight line from head to feet, hips don't sag.").assertExists()
        rule.onAllNodes(hasText("+"))[0].performClick() // set 1: 30 → 35 s
        rule.onNodeWithText("Save").performClick()
        waitFor("Add exercise")
        val plank = runBlocking { repo.getExercises().single { it.name == "Side plank" } }
        assertEquals("35,30,30", plank.targets)
        assertEquals(ExerciseType.TIMED_PER_SIDE, plank.type)
    }

    @Test
    fun how_to_link_is_a_youtube_search_for_the_form() {
        assertEquals("https://www.youtube.com/results?search_query=Wall+sit+form", howToUrl("Wall sit"))
        assertEquals(
            "https://www.youtube.com/results?search_query=Line+hops+%28side+to+side%29+form",
            howToUrl("Line hops (side to side)"),
        )
    }
}
