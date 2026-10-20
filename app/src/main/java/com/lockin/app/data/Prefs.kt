package com.lockin.app.data

import android.content.Context

/** Tiny remembered choices for the session setup screen. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("lockin", Context.MODE_PRIVATE)

    var lastCategory: String?
        get() = sp.getString("lastCategory", null)
        set(value) = sp.edit().putString("lastCategory", value).apply()

    var lastGoalMin: Int
        get() = sp.getInt("lastGoalMin", 0)
        set(value) = sp.edit().putInt("lastGoalMin", value).apply()

    var lastFront: Boolean
        get() = sp.getBoolean("lastFront", false)
        set(value) = sp.edit().putBoolean("lastFront", value).apply()
}
