package com.lockin.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

private val DefaultCategories = listOf(
    "Math" to 0xFFE6B450,
    "Latin" to 0xFFC77D5A,
    "Coding" to 0xFF6FA8DC,
    "Reading" to 0xFF8FBF8F,
)

/** Colours handed out to categories you add yourself, in order. */
val CategoryPalette = longArrayOf(
    0xFFB58AD6, 0xFFE08FA3, 0xFF5FC4BF, 0xFFD9D26A, 0xFFE39B55, 0xFF9AA5B8,
)

@Database(entities = [SessionEntity::class, CategoryEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessions(): SessionDao
    abstract fun categories(): CategoryDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lockin.db")
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DefaultCategories.forEachIndexed { index, (name, color) ->
                            db.execSQL(
                                "INSERT INTO categories (name, color, sortOrder) VALUES (?, ?, ?)",
                                arrayOf<Any?>(name, color.toInt(), index),
                            )
                        }
                    }
                })
                .build()
    }
}
