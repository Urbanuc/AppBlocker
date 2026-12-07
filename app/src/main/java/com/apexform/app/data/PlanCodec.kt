package com.apexform.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/** The text is not a plan this app can import. The message is safe to show to the user. */
class PlanFormatException(message: String) : Exception(message)

/**
 * Plans as text: a JSON document (for files) or a compact share code (for chat messages).
 *
 * Importing treats the text as untrusted data. Only known fields are read, everything else is
 * dropped; every value is type-checked and range-checked; sizes are capped before and after
 * decompression. The result is a plain [PlanSpec]: nothing imported is ever executed, and personal
 * notes are never written into an export.
 */
object PlanCodec {
    const val CODE_PREFIX = "APEX1:"
    private const val FORMAT = "apexform.plan"
    private const val VERSION = 1

    const val MAX_DAYS = 14
    const val MAX_EXERCISES_PER_DAY = 20
    const val MAX_SETS = 20
    const val MAX_WARM_UP_ITEMS = 12
    const val MAX_SAFETY_ITEMS = 8
    const val MAX_NAME = 60
    const val MAX_TEXT = 300
    private const val MAX_TARGET = 999
    private const val MAX_REST_SEC = 900
    private const val MAX_SWAP_LABELS = 3

    /** Largest pasted text / file accepted, and largest JSON after decompression. */
    const val MAX_INPUT_CHARS = 200_000
    private const val MAX_JSON_BYTES = 400_000

    // ---- Export ----------------------------------------------------------------------------

    fun toJson(spec: PlanSpec, pretty: Boolean = false): String {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("name", spec.name)
            .put("note", spec.note)
            .put("warmUp", JSONArray(spec.warmUp))
            .put("safety", JSONArray(spec.safety))
            .put("restLabels", JSONObject().apply { spec.restLabels.forEach { (day, label) -> put(day.toString(), label) } })
            .put(
                "days",
                JSONArray(
                    spec.days.map { d ->
                        JSONObject()
                            .put("name", d.name)
                            .put("weekdays", JSONArray(d.weekdays))
                            .put("swapLabels", JSONArray(d.swapLabels))
                            .put("exercises", JSONArray(d.exercises.map(::exerciseToJson)))
                    },
                ),
            )
        return if (pretty) root.toString(2) else root.toString()
    }

    private fun exerciseToJson(e: ExerciseSpec): JSONObject = JSONObject()
        .put("name", e.name)
        .put("cue", e.cue)
        .put("targets", JSONArray(e.targets))
        .put("rest", e.restSec)
        .put("type", e.type.name.lowercase())
        .put("optional", e.optional)
        .put("estimated", e.estimated)
        .put("weightKg", e.weightKg ?: JSONObject.NULL)
        .put("setWeights", JSONArray(e.setWeights.map { it ?: JSONObject.NULL }))
        .put("superset", e.supersetWithNext)
        .put("modes", e.modes)
    // The personal note of an exercise is deliberately not exported.

    /** `APEX1:` + URL-safe Base64 of the deflated JSON. Short enough to paste into a message. */
    fun toShareCode(spec: PlanSpec): String {
        val json = toJson(spec).toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(json)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    // ---- Import ----------------------------------------------------------------------------

    /** Reads a share code or a JSON document. Throws [PlanFormatException] for anything else. */
    fun parse(text: String): PlanSpec {
        if (text.length > MAX_INPUT_CHARS) throw PlanFormatException("That is too large to be a plan.")
        val trimmed = text.trim()
        val json = when {
            trimmed.startsWith(CODE_PREFIX) -> decodeShareCode(trimmed.removePrefix(CODE_PREFIX))
            trimmed.startsWith("{") -> trimmed
            trimmed.isEmpty() -> throw PlanFormatException("Paste a share code or pick a plan file.")
            else -> throw PlanFormatException("This is not an Apex Form plan. A share code starts with $CODE_PREFIX")
        }
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            throw PlanFormatException("The plan is damaged and cannot be read.")
        }
        return try {
            readPlan(root)
        } catch (e: JSONException) {
            throw PlanFormatException("The plan is damaged and cannot be read.")
        }
    }

    private fun decodeShareCode(code: String): String {
        val bytes = try {
            Base64.getUrlDecoder().decode(code.filterNot { it.isWhitespace() })
        } catch (e: IllegalArgumentException) {
            throw PlanFormatException("The share code is incomplete or mistyped.")
        }
        // Inflate with a hard cap, so a tiny code cannot expand into something huge.
        val inflater = Inflater(true)
        try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw PlanFormatException("The share code is incomplete or mistyped.")
                }
                out.write(buffer, 0, n)
                if (out.size() > MAX_JSON_BYTES) throw PlanFormatException("That is too large to be a plan.")
            }
            return out.toString(Charsets.UTF_8.name())
        } catch (e: DataFormatException) {
            throw PlanFormatException("The share code is incomplete or mistyped.")
        } finally {
            inflater.end()
        }
    }

    private fun readPlan(root: JSONObject): PlanSpec {
        if (root.opt("format") != FORMAT) throw PlanFormatException("This is not an Apex Form plan.")
        val version = root.opt("version") as? Int ?: throw PlanFormatException("This is not an Apex Form plan.")
        if (version > VERSION) throw PlanFormatException("This plan was made with a newer version of the app.")

        val dayArray = root.array("days")
        if (dayArray.length() > MAX_DAYS) throw PlanFormatException("A plan can have at most $MAX_DAYS workout days.")
        val warmUp = root.array("warmUp")
        if (warmUp.length() > MAX_WARM_UP_ITEMS) throw PlanFormatException("The warm-up list is too long.")
        val safety = root.array("safety")
        if (safety.length() > MAX_SAFETY_ITEMS) throw PlanFormatException("The safety card is too long.")

        // A weekday can be used by one workout day only; later claims are dropped.
        val taken = mutableSetOf<Int>()
        val days = dayArray.objects().map { d ->
            val exercises = d.array("exercises")
            if (exercises.length() > MAX_EXERCISES_PER_DAY) {
                throw PlanFormatException("A workout day can have at most $MAX_EXERCISES_PER_DAY exercises.")
            }
            val swapLabels = d.array("swapLabels").strings(MAX_NAME).take(MAX_SWAP_LABELS)
            val weekdays = d.array("weekdays").ints("weekday", 1, 7).distinct().filter { taken.add(it) }
            val list = exercises.objects().map { readExercise(it, hasSwap = swapLabels.size > 1) }
            DaySpec(
                name = d.text("name", MAX_NAME).ifEmpty { throw PlanFormatException("A workout day has no name.") },
                weekdays = weekdays,
                swapLabels = if (swapLabels.size > 1) swapLabels else emptyList(),
                // The last exercise has nothing after it to superset with.
                exercises = list.mapIndexed { i, e -> if (i == list.lastIndex) e.copy(supersetWithNext = false) else e },
            )
        }

        val labels = root.optJSONObject("restLabels")
        return PlanSpec(
            name = root.text("name", MAX_NAME).ifEmpty { "Imported plan" },
            note = root.text("note", MAX_TEXT),
            warmUp = warmUp.strings(MAX_TEXT),
            safety = safety.strings(MAX_TEXT),
            restLabels = (1..7).mapNotNull { day ->
                (labels?.opt(day.toString()) as? String)?.let(::clean)?.take(MAX_NAME)?.takeIf { it.isNotEmpty() }?.let { day to it }
            }.toMap(),
            days = days,
        )
    }

    private fun readExercise(o: JSONObject, hasSwap: Boolean): ExerciseSpec {
        val name = o.text("name", MAX_NAME).ifEmpty { throw PlanFormatException("An exercise has no name.") }
        val targets = o.array("targets").ints("target of $name", 1, MAX_TARGET)
        if (targets.isEmpty()) throw PlanFormatException("$name has no sets.")
        if (targets.size > MAX_SETS) throw PlanFormatException("An exercise can have at most $MAX_SETS sets.")
        val type = when (o.opt("type") ?: "reps") {
            "reps" -> ExerciseType.REPS
            "timed" -> ExerciseType.TIMED
            "per_side" -> ExerciseType.PER_SIDE
            "timed_per_side" -> ExerciseType.TIMED_PER_SIDE
            else -> throw PlanFormatException("$name has an unknown exercise type.")
        }
        val setWeights = o.optJSONArray("setWeights")?.let { array ->
            (0 until minOf(array.length(), targets.size)).map { weight(array.opt(it)) }
        }.orEmpty()
        val modes = ((o.opt("modes") as? Int) ?: ALL_MODES) and ALL_MODES
        return ExerciseSpec(
            name = name,
            cue = o.text("cue", MAX_TEXT),
            targets = targets,
            restSec = o.int("rest", 0, MAX_REST_SEC, default = 90, what = "rest time of $name"),
            type = type,
            optional = o.opt("optional") == true,
            estimated = o.opt("estimated") == true,
            weightKg = weight(o.opt("weightKg")),
            setWeights = if (setWeights.all { it == null }) emptyList() else setWeights,
            supersetWithNext = o.opt("superset") == true,
            // Variant masks only mean something on a day with swap variants.
            modes = if (hasSwap && modes != 0) modes else ALL_MODES,
        )
    }

    // ---- Strict readers --------------------------------------------------------------------

    /** Removes control characters, so imported text cannot hide anything or break layouts. */
    private fun clean(text: String): String = text.filter { !it.isISOControl() }.trim()

    private fun JSONObject.text(key: String, max: Int): String = when (val v = opt(key)) {
        null, JSONObject.NULL -> ""
        is String -> clean(v).take(max)
        else -> throw PlanFormatException("The plan is damaged: \"$key\" is not text.")
    }

    private fun JSONObject.array(key: String): JSONArray = when (val v = opt(key)) {
        null, JSONObject.NULL -> JSONArray()
        is JSONArray -> v
        else -> throw PlanFormatException("The plan is damaged: \"$key\" is not a list.")
    }

    private fun JSONObject.int(key: String, min: Int, max: Int, default: Int, what: String): Int = when (val v = opt(key)) {
        null, JSONObject.NULL -> default
        is Int -> if (v in min..max) v else throw PlanFormatException("The $what is out of range.")
        else -> throw PlanFormatException("The plan is damaged: \"$key\" is not a number.")
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map {
        opt(it) as? JSONObject ?: throw PlanFormatException("The plan is damaged and cannot be read.")
    }

    private fun JSONArray.strings(max: Int): List<String> = (0 until length()).map {
        (opt(it) as? String)?.let(::clean)?.take(max) ?: throw PlanFormatException("The plan is damaged and cannot be read.")
    }.filter { it.isNotEmpty() }

    private fun JSONArray.ints(what: String, min: Int, max: Int): List<Int> = (0 until length()).map {
        val v = opt(it) as? Int ?: throw PlanFormatException("The plan is damaged: a $what is not a whole number.")
        if (v !in min..max) throw PlanFormatException("A $what is out of range.")
        v
    }

    /** A weight in kg, or null for "none" and for anything that is not a sane number. */
    private fun weight(value: Any?): Double? =
        (value as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 && it < 1000 }
}
