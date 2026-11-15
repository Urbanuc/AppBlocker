package com.apexform.app.data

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
