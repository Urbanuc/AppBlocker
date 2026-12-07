package com.apexform.app.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 1 → 2: plans.
 *
 * Version 1 had exactly one implicit plan (the days and exercises tables). This migration keeps
 * every existing row and only adds to them: a `plans` table with one row, "Luka's Plan", set as
 * the active plan; all existing days are attached to it; all existing sessions are stamped with
 * it. Nothing is dropped, recreated or rewritten, so history, logged sets and notes are untouched.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `plans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `note` TEXT NOT NULL, `active` INTEGER NOT NULL, `templateKey` TEXT, " +
                "`warmUp` TEXT NOT NULL, `restLabels` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO `plans` (`name`, `note`, `active`, `templateKey`, `warmUp`, `restLabels`, `createdAt`) " +
                "VALUES (?, '', 1, ?, ?, ?, ?)",
            arrayOf<Any>(
                DefaultPlan.NAME,
                DefaultPlan.KEY,
                DefaultPlan.warmUp.joinToString("\n"),
                encodeRestLabels(DefaultPlan.restLabels),
                System.currentTimeMillis(),
            ),
        )

        // Existing days (with their exercises) become the days of that plan, unchanged.
        db.execSQL("ALTER TABLE `days` ADD COLUMN `planId` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `days` SET `planId` = (SELECT `id` FROM `plans` LIMIT 1)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_days_planId` ON `days` (`planId`)")

        db.execSQL("ALTER TABLE `exercises` ADD COLUMN `setWeights` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `exercises` ADD COLUMN `supersetWithNext` INTEGER NOT NULL DEFAULT 0")

        // History is linked to the plan it was done in.
        db.execSQL("ALTER TABLE `sessions` ADD COLUMN `planId` INTEGER")
        db.execSQL("ALTER TABLE `sessions` ADD COLUMN `planName` TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            "UPDATE `sessions` SET `planId` = (SELECT `id` FROM `plans` LIMIT 1), `planName` = ?",
            arrayOf<Any>(DefaultPlan.NAME),
        )

        db.execSQL("ALTER TABLE `set_logs` ADD COLUMN `weightKg` REAL")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_exercises` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `cue` TEXT NOT NULL, `timed` INTEGER NOT NULL, `perSide` INTEGER NOT NULL, " +
                "`category` TEXT NOT NULL)",
        )
    }
}

/**
 * Version 2 → 3: safety cards, per-side results, and the built-in "Ski Legs" plan.
 *
 * Adds columns only (plans: safety card; set_logs: left and right results) and inserts Ski Legs
 * as a new, inactive plan. The active plan, every other plan and all history stay as they are.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `plans` ADD COLUMN `safetyNote` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `plans` ADD COLUMN `safetyDismissed` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `set_logs` ADD COLUMN `leftActual` INTEGER")
        db.execSQL("ALTER TABLE `set_logs` ADD COLUMN `rightActual` INTEGER")
        BuiltInPlans.insertMissing(db)
    }
}

/** Plans the app ships ready to use (not just as templates), written with plain SQL. */
object BuiltInPlans {

    /** Inserts each built-in plan that is not in the database yet, inactive. */
    fun insertMissing(db: SupportSQLiteDatabase) {
        val exists = db.query("SELECT COUNT(*) FROM `plans` WHERE `templateKey` = ?", arrayOf(SkiLegsPlan.KEY)).use {
            it.moveToFirst() && it.getInt(0) > 0
        }
        if (!exists) insert(db, SkiLegsPlan.spec, SkiLegsPlan.KEY)
    }

    private fun insert(db: SupportSQLiteDatabase, spec: PlanSpec, templateKey: String) {
        val planId = db.insert(
            "plans",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("name", spec.name)
                put("note", spec.note)
                put("active", 0)
                put("templateKey", templateKey)
                put("warmUp", spec.warmUp.joinToString("\n"))
                put("restLabels", encodeRestLabels(spec.restLabels))
                put("createdAt", System.currentTimeMillis())
                put("safetyNote", spec.safety.joinToString("\n"))
                put("safetyDismissed", 0)
            },
        )
        spec.days.forEachIndexed { dayOrder, day ->
            val dayId = db.insert(
                "days",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("planId", planId)
                    put("name", day.name)
                    put("weekdays", day.weekdays.joinToString(","))
                    put("swapLabels", day.swapLabels.joinToString("|"))
                    put("swapMode", 0)
                    put("sortOrder", dayOrder)
                },
            )
            day.exercises.forEachIndexed { order, e ->
                val row = e.toExercise(dayId, order)
                db.insert(
                    "exercises",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("dayId", dayId)
                        put("name", row.name)
                        put("cue", row.cue)
                        put("targets", row.targets)
                        put("restSec", row.restSec)
                        put("estimated", if (row.estimated) 1 else 0)
                        put("optional", if (row.optional) 1 else 0)
                        put("timed", if (row.timed) 1 else 0)
                        put("perSide", if (row.perSide) 1 else 0)
                        if (row.weightKg != null) put("weightKg", row.weightKg) else putNull("weightKg")
                        put("modes", row.modes)
                        put("sortOrder", row.sortOrder)
                        put("note", row.note)
                        put("setWeights", row.setWeights)
                        put("supersetWithNext", if (row.supersetWithNext) 1 else 0)
                    },
                )
            }
        }
    }
}
