package com.apexform.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater

/** Export / import of plans, and that imported text is validated, capped and never trusted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlanCodecTest {

    private fun rejected(text: String): String = try {
        PlanCodec.parse(text)
        fail("should have been rejected: ${text.take(80)}")
        ""
    } catch (e: PlanFormatException) {
        e.message.orEmpty()
    }

    /** The exported JSON of a small plan, to be bent out of shape by each test. */
    private fun json(edit: (JSONObject) -> Unit = {}): String {
        val spec = PlanSpec(
            name = "Test",
            days = listOf(
                DaySpec("A", listOf(1, 3), exercises = listOf(ExerciseSpec("Push-ups", targets = listOf(10, 8), restSec = 60))),
                DaySpec("B", listOf(5), exercises = listOf(ExerciseSpec("Squats", targets = listOf(15), restSec = 45))),
            ),
        )
        return JSONObject(PlanCodec.toJson(spec)).also(edit).toString()
    }

    private fun JSONObject.day(i: Int) = getJSONArray("days").getJSONObject(i)
    private fun JSONObject.exercise(day: Int, i: Int) = day(day).getJSONArray("exercises").getJSONObject(i)

    private fun code(json: String): String {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(json.toByteArray())
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        return PlanCodec.CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    @Test
    fun `every template survives share code and file unchanged`() {
        PlanTemplates.all.forEach { t ->
            assertEquals(t.key, t.spec, PlanCodec.parse(PlanCodec.toShareCode(t.spec)))
            assertEquals(t.key, t.spec, PlanCodec.parse(PlanCodec.toJson(t.spec, pretty = true)))
        }
        // Luka's plan with everything it uses: swap variants, weights, per-side, timed, rest label, warm-up.
        val luka = PlanCodec.parse(PlanCodec.toShareCode(DefaultPlan.spec))
        assertEquals(listOf("Standard", "Pull-ups", "Chin-ups"), luka.days[1].swapLabels)
        assertEquals(0b100, luka.days[1].exercises.first { it.name == "Chin-ups" }.modes)
        assertEquals("Rest / easy run", luka.restLabels[3])
        assertEquals(4, luka.warmUp.size)
    }

    @Test
    fun `share code is compact and tolerant of whitespace`() {
        val code = PlanCodec.toShareCode(DefaultPlan.spec)
        assertTrue(code.startsWith("APEX1:"))
        assertTrue("code has ${code.length} chars", code.length < 1500)
        assertTrue(code.length < PlanCodec.toJson(DefaultPlan.spec).length / 2)
        // Messengers wrap long lines.
        val wrapped = "  " + code.chunked(40).joinToString("\n") + "\n"
        assertEquals(DefaultPlan.spec, PlanCodec.parse(wrapped))
    }

    @Test
    fun `per-set weights and supersets are kept, personal notes are never exported`() {
        val spec = PlanSpec(
            name = "Mine",
            days = listOf(
                DaySpec(
                    "Arms",
                    listOf(2),
                    exercises = listOf(
                        ExerciseSpec("Curls", targets = listOf(12, 10, 8), restSec = 60, weightKg = 6.0, setWeights = listOf(6.0, null, 7.5), supersetWithNext = true, note = "left elbow hurts"),
                        ExerciseSpec("Kickbacks", targets = listOf(12), restSec = 60, type = ExerciseType.PER_SIDE, optional = true),
                    ),
                ),
            ),
        )
        val exported = PlanCodec.toJson(spec)
        assertFalse(exported.contains("left elbow"))
        assertFalse(PlanCodec.toJson(spec, pretty = true).contains("note\": \"left"))
        val back = PlanCodec.parse(PlanCodec.toShareCode(spec))
        assertEquals(spec.copy(days = spec.days.map { d -> d.copy(exercises = d.exercises.map { it.copy(note = "") }) }), back)
        assertEquals(listOf(6.0, null, 7.5), back.days[0].exercises[0].setWeights)
    }

    @Test
    fun `anything that is not a plan is rejected`() {
        assertTrue(rejected("").contains("Paste"))
        assertTrue(rejected("hello there").contains("not an Apex Form plan"))
        assertTrue(rejected("APEX1:!!!not base64!!!").contains("mistyped"))
        assertTrue(rejected("APEX1:AAAA").isNotEmpty())
        assertTrue(rejected(PlanCodec.toShareCode(DefaultPlan.spec).dropLast(30)).isNotEmpty())
        assertTrue(rejected("{\"name\":\"x\"}").contains("not an Apex Form plan"))
        assertTrue(rejected("{broken").contains("damaged"))
        assertTrue(rejected("[1,2,3]").contains("not an Apex Form plan"))
        assertTrue(rejected(json { it.put("format", "something.else") }).contains("not an Apex Form plan"))
        assertTrue(rejected(json { it.put("version", 2) }).contains("newer version"))
        assertTrue(rejected(json { it.put("version", "1") }).isNotEmpty())
    }

    @Test
    fun `sizes are limited`() {
        val exercise = JSONObject(json()).exercise(0, 0)
        val day = JSONObject(json()).day(0)
        assertTrue(rejected(json { it.put("days", JSONArray(List(15) { day })) }).contains("at most 14"))
        assertTrue(rejected(json { it.day(0).put("exercises", JSONArray(List(21) { exercise })) }).contains("at most 20 exercises"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(List(21) { 5 })) }).contains("at most 20 sets"))
        assertTrue(rejected(json { it.put("warmUp", JSONArray(List(13) { "x" })) }).contains("warm-up"))
        // The limits themselves are fine.
        val max = PlanCodec.parse(
            json {
                it.put("days", JSONArray(List(14) { day }))
                it.day(0).put("exercises", JSONArray(List(20) { exercise }))
                it.exercise(0, 0).put("targets", JSONArray(List(20) { 5 }))
            },
        )
        assertEquals(14, max.days.size)
        assertEquals(20, max.days[0].exercises.size)
        assertEquals(20, max.days[0].exercises[0].targets.size)

        assertTrue(rejected("{" + " ".repeat(PlanCodec.MAX_INPUT_CHARS)).contains("too large"))
        // A small code that would inflate into megabytes is cut off.
        val bomb = code(json().dropLast(1) + " ".repeat(2_000_000) + "}")
        assertTrue(bomb.length < 10_000)
        assertTrue(rejected(bomb).contains("too large"))
    }

    @Test
    fun `values are type-checked and range-checked`() {
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(listOf(10, 0))) }).contains("out of range"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(listOf(1000))) }).contains("out of range"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(listOf(-5))) }).contains("out of range"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(listOf("ten"))) }).contains("whole number"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray(listOf(2.5))) }).contains("whole number"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", JSONArray()) }).contains("no sets"))
        assertTrue(rejected(json { it.exercise(0, 0).put("targets", "10,8") }).contains("not a list"))
        assertTrue(rejected(json { it.exercise(0, 0).put("rest", 901) }).contains("out of range"))
        assertTrue(rejected(json { it.exercise(0, 0).put("rest", "long") }).contains("not a number"))
        assertTrue(rejected(json { it.exercise(0, 0).put("type", "explosive") }).contains("unknown exercise type"))
        assertTrue(rejected(json { it.exercise(0, 0).put("name", 42) }).contains("not text"))
        assertTrue(rejected(json { it.exercise(0, 0).put("name", "   ") }).contains("no name"))
        assertTrue(rejected(json { it.day(0).put("name", "") }).contains("no name"))
        assertTrue(rejected(json { it.day(0).put("weekdays", JSONArray(listOf(8))) }).contains("out of range"))
        assertTrue(rejected(json { it.day(0).put("exercises", JSONArray(listOf("Push-ups"))) }).contains("damaged"))
        assertTrue(rejected(json { it.put("days", "none") }).contains("not a list"))
    }

    @Test
    fun `unknown fields are stripped and content is sanitised`() {
        val plain = PlanCodec.parse(json())
        val noisy = PlanCodec.parse(
            json {
                it.put("script", "<script>alert(1)</script>")
                it.put("onImport", JSONObject().put("run", "rm -rf /"))
                it.day(0).put("id", 99).put("planId", 1)
                it.exercise(0, 0).put("note", "someone else's note").put("exec", "x").put("id", 7)
            },
        )
        assertEquals(plain, noisy)
        assertEquals("", noisy.days[0].exercises[0].note)

        val cleaned = PlanCodec.parse(
            json {
                it.put("name", "Evil\u0000\u0007 plan\n" + "x".repeat(200))
                it.put("note", "line1\r\nline2")
                // Friday is already taken by day B in the base plan; here day A claims 5 first.
                it.day(0).put("weekdays", JSONArray(listOf(1, 1, 5)))
                it.exercise(0, 0).put("weightKg", -3).put("setWeights", JSONArray(listOf(5, "heavy", 99999, 7.5)))
                it.exercise(0, 0).put("superset", true).put("modes", 0b010)
                it.exercise(1, 0).put("superset", true).put("weightKg", "NaN")
            },
        )
        assertEquals(60, cleaned.name.length)
        assertTrue(cleaned.name.startsWith("Evil plan"))
        assertEquals("line1line2", cleaned.note)
        assertEquals(listOf(1, 5), cleaned.days[0].weekdays)
        assertEquals("a weekday belongs to one workout day", emptyList<Int>(), cleaned.days[1].weekdays)
        val first = cleaned.days[0].exercises[0]
        assertEquals(null, first.weightKg)
        // Only as many per-set weights as there are sets, and only sane numbers.
        assertEquals(listOf(5.0, null), first.setWeights)
        // Last exercise of a day cannot be supersetted with a next one.
        assertFalse(first.supersetWithNext)
        assertFalse(cleaned.days[1].exercises[0].supersetWithNext)
        // Variant masks mean nothing without swap variants on the day.
        assertEquals(ALL_MODES, first.modes)
        assertEquals(null, cleaned.days[1].exercises[0].weightKg)
    }

    @Test
    fun `an imported plan becomes a normal plan in the database`() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = AppDatabase.create(context, "codec-test.db")
        try {
            val repo = WorkoutRepository(db)
            val luka = repo.createPlan(DefaultPlan.spec, templateKey = DefaultPlan.KEY)
            val copy = repo.createPlan(PlanCodec.parse(PlanCodec.toShareCode(repo.planSpec(luka)!!)).copy(name = "Copy"))
            assertEquals(repo.planSpec(luka)!!.copy(name = "Copy"), repo.planSpec(copy))
            // The copy is its own plan: not active, not tied to the template.
            assertEquals(luka, repo.getActivePlan()!!.id)
            assertEquals(null, repo.getPlan(copy)!!.templateKey)
            assertEquals(14 + 13 + 13, repo.getExercises().size)
        } finally {
            db.close()
            context.deleteDatabase("codec-test.db")
        }
    }
}
