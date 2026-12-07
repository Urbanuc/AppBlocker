package com.apexform.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Export / import of everything stored locally as one JSON document. */
class Backup(private val repo: WorkoutRepository, private val settings: SettingsStore) {

    suspend fun export(): String {
        val root = JSONObject()
        root.put("app", "Apex Form")
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("plans", JSONArray(repo.getPlans().map(::planToJson)))
        root.put("days", JSONArray(repo.getAllDays().map(::dayToJson)))
        root.put("exercises", JSONArray(repo.getExercises().map(::exerciseToJson)))
        root.put("customExercises", JSONArray(repo.getCustomExercises().map(::customToJson)))
        root.put("sessions", JSONArray(repo.getAllSessions().map(::sessionToJson)))
        root.put("sets", JSONArray(repo.getAllLogs().map(::logToJson)))
        val s = settings.state.value
        root.put(
            "settings",
            JSONObject()
                .put("sound", s.sound)
                .put("vibration", s.vibration)
                .put("defaultRestSec", s.defaultRestSec)
                .put("useLb", s.useLb)
                .put("reminderEnabled", s.reminderEnabled)
                .put("reminderMinutes", s.reminderMinutes),
        )
        return root.toString(2)
    }

    /** Replaces all local data with the backup. Throws if the file is not an Apex Form backup. */
    suspend fun import(json: String) {
        val root = JSONObject(json)
        require(root.optString("app") == "Apex Form" && root.has("days")) { "Not an Apex Form backup" }
        var days = root.getJSONArray("days").objects().map(::dayFromJson)
        val exercises = root.getJSONArray("exercises").objects().map(::exerciseFromJson)
        var plans = root.optJSONArray("plans")?.objects()?.map(::planFromJson).orEmpty()
        val custom = root.optJSONArray("customExercises")?.objects()?.map(::customFromJson).orEmpty()
        val sessions = root.getJSONArray("sessions").objects().map(::sessionFromJson)
        val sessionIds = sessions.map { it.id }.toSet()
        val logs = root.getJSONArray("sets").objects().map(::logFromJson).filter { it.sessionId in sessionIds }
        if (plans.isEmpty() && days.isNotEmpty()) {
            // Backup from version 1: its single implicit plan was Luka's plan.
            val restored = Plan(
                id = 1, name = DefaultPlan.NAME, active = true, templateKey = DefaultPlan.KEY,
                warmUp = DefaultPlan.warmUp.joinToString("\n"),
                restLabels = encodeRestLabels(DefaultPlan.restLabels),
                createdAt = System.currentTimeMillis(),
            )
            plans = listOf(restored)
            days = days.map { it.copy(planId = restored.id) }
        }
        val planIds = plans.map { it.id }.toSet()
        require(days.all { it.planId in planIds }) { "The backup is inconsistent" }
        repo.replaceAll(plans, days, exercises, custom, sessions, logs)

        root.optJSONObject("settings")?.let { o ->
            settings.update {
                it.copy(
                    sound = o.optBoolean("sound", it.sound),
                    vibration = o.optBoolean("vibration", it.vibration),
                    defaultRestSec = o.optInt("defaultRestSec", it.defaultRestSec),
                    useLb = o.optBoolean("useLb", it.useLb),
                    reminderEnabled = o.optBoolean("reminderEnabled", it.reminderEnabled),
                    reminderMinutes = o.optInt("reminderMinutes", it.reminderMinutes),
                )
            }
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun planToJson(p: Plan) = JSONObject()
        .put("id", p.id).put("name", p.name).put("note", p.note).put("active", p.active)
        .put("templateKey", p.templateKey ?: JSONObject.NULL).put("warmUp", p.warmUp)
        .put("restLabels", p.restLabels).put("createdAt", p.createdAt)
        .put("safetyNote", p.safetyNote).put("safetyDismissed", p.safetyDismissed)

    private fun planFromJson(o: JSONObject) = Plan(
        id = o.getLong("id"), name = o.getString("name"), note = o.optString("note"),
        active = o.optBoolean("active"), templateKey = if (o.isNull("templateKey")) null else o.getString("templateKey"),
        warmUp = o.optString("warmUp"), restLabels = o.optString("restLabels"), createdAt = o.optLong("createdAt"),
        safetyNote = o.optString("safetyNote"), safetyDismissed = o.optBoolean("safetyDismissed"),
    )

    private fun customToJson(c: CustomExercise) = JSONObject()
        .put("id", c.id).put("name", c.name).put("cue", c.cue).put("timed", c.timed)
        .put("perSide", c.perSide).put("category", c.category)

    private fun customFromJson(o: JSONObject) = CustomExercise(
        id = o.getLong("id"), name = o.getString("name"), cue = o.optString("cue"),
        timed = o.optBoolean("timed"), perSide = o.optBoolean("perSide"), category = o.optString("category", "Custom"),
    )

    private fun dayToJson(d: WorkoutDay) = JSONObject()
        .put("id", d.id).put("planId", d.planId).put("name", d.name).put("weekdays", d.weekdays)
        .put("swapLabels", d.swapLabels).put("swapMode", d.swapMode).put("sortOrder", d.sortOrder)

    private fun dayFromJson(o: JSONObject) = WorkoutDay(
        id = o.getLong("id"), planId = o.optLong("planId"), name = o.getString("name"), weekdays = o.optString("weekdays"),
        swapLabels = o.optString("swapLabels"), swapMode = o.optInt("swapMode"), sortOrder = o.optInt("sortOrder"),
    )

    private fun exerciseToJson(e: Exercise) = JSONObject()
        .put("id", e.id).put("dayId", e.dayId).put("name", e.name).put("cue", e.cue)
        .put("targets", e.targets).put("restSec", e.restSec).put("estimated", e.estimated)
        .put("optional", e.optional).put("timed", e.timed).put("perSide", e.perSide)
        .put("weightKg", e.weightKg ?: JSONObject.NULL).put("modes", e.modes)
        .put("sortOrder", e.sortOrder).put("note", e.note)
        .put("setWeights", e.setWeights).put("supersetWithNext", e.supersetWithNext)

    private fun exerciseFromJson(o: JSONObject) = Exercise(
        id = o.getLong("id"), dayId = o.getLong("dayId"), name = o.getString("name"), cue = o.optString("cue"),
        targets = o.getString("targets"), restSec = o.optInt("restSec", 90), estimated = o.optBoolean("estimated"),
        optional = o.optBoolean("optional"), timed = o.optBoolean("timed"), perSide = o.optBoolean("perSide"),
        weightKg = if (o.isNull("weightKg")) null else o.getDouble("weightKg"), modes = o.optInt("modes", ALL_MODES),
        sortOrder = o.optInt("sortOrder"), note = o.optString("note"),
        setWeights = o.optString("setWeights"), supersetWithNext = o.optBoolean("supersetWithNext"),
    )

    private fun sessionToJson(s: Session) = JSONObject()
        .put("id", s.id).put("dayId", s.dayId).put("dayName", s.dayName).put("startedAt", s.startedAt)
        .put("finishedAt", s.finishedAt ?: JSONObject.NULL).put("note", s.note).put("swapMode", s.swapMode)
        .put("warmupDone", s.warmupDone).put("skippedIds", s.skippedIds)
        .put("planId", s.planId ?: JSONObject.NULL).put("planName", s.planName)

    private fun sessionFromJson(o: JSONObject) = Session(
        id = o.getLong("id"), dayId = o.getLong("dayId"), dayName = o.getString("dayName"),
        startedAt = o.getLong("startedAt"), finishedAt = if (o.isNull("finishedAt")) null else o.getLong("finishedAt"),
        note = o.optString("note"), swapMode = o.optInt("swapMode"), warmupDone = o.optBoolean("warmupDone"),
        skippedIds = o.optString("skippedIds"),
        planId = if (o.isNull("planId")) null else o.getLong("planId"), planName = o.optString("planName"),
    )

    private fun logToJson(l: SetLog) = JSONObject()
        .put("id", l.id).put("sessionId", l.sessionId).put("exerciseId", l.exerciseId)
        .put("exerciseName", l.exerciseName).put("setIndex", l.setIndex).put("target", l.target)
        .put("actual", l.actual).put("timed", l.timed).put("perSide", l.perSide).put("loggedAt", l.loggedAt)
        .put("weightKg", l.weightKg ?: JSONObject.NULL)
        .put("leftActual", l.leftActual ?: JSONObject.NULL).put("rightActual", l.rightActual ?: JSONObject.NULL)

    private fun logFromJson(o: JSONObject) = SetLog(
        id = o.getLong("id"), sessionId = o.getLong("sessionId"), exerciseId = o.getLong("exerciseId"),
        exerciseName = o.getString("exerciseName"), setIndex = o.getInt("setIndex"), target = o.getInt("target"),
        actual = o.getInt("actual"), timed = o.optBoolean("timed"), perSide = o.optBoolean("perSide"),
        loggedAt = o.getLong("loggedAt"), weightKg = if (o.isNull("weightKg")) null else o.getDouble("weightKg"),
        leftActual = if (o.isNull("leftActual")) null else o.optInt("leftActual"),
        rightActual = if (o.isNull("rightActual")) null else o.optInt("rightActual"),
    )

    private companion object {
        const val VERSION = 3
    }
}
