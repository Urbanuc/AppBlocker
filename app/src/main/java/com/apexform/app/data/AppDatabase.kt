package com.apexform.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Plan::class, WorkoutDay::class, Exercise::class, CustomExercise::class, Session::class, SetLog::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun sessionDao(): SessionDao

    companion object {
        const val NAME = "apexform.db"

        /**
         * Upgrades always go through an explicit migration. There is deliberately no
         * destructive fallback: a missing migration must fail loudly, never wipe workouts.
         */
        fun create(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(
                    object : Callback() {
                        // A brand-new install gets the built-in plans too (inactive: onboarding
                        // still lets the user choose). Upgrades get them from MIGRATION_2_3.
                        override fun onCreate(db: SupportSQLiteDatabase) = BuiltInPlans.insertMissing(db)
                    },
                )
                .build()
    }
}
