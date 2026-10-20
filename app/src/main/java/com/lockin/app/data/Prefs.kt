package com.lockin.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Profile(
    val name: String = DEFAULT_NAME,
    val bio: String = "",
    /** File name inside the app's files dir, or null for the initial-letter avatar. */
    val avatarFile: String? = null,
) {
    companion object {
        const val DEFAULT_NAME = "Your name"
    }
}

/** Small remembered choices (session setup) and the profile, kept in SharedPreferences. */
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

    private val _profile = MutableStateFlow(readProfile())
    val profile: StateFlow<Profile> = _profile

    private fun readProfile() = Profile(
        name = sp.getString("profileName", null) ?: Profile.DEFAULT_NAME,
        bio = sp.getString("profileBio", null).orEmpty(),
        avatarFile = sp.getString("profileAvatar", null),
    )

    fun saveProfile(profile: Profile) {
        sp.edit()
            .putString("profileName", profile.name)
            .putString("profileBio", profile.bio)
            .putString("profileAvatar", profile.avatarFile)
            .apply()
        _profile.value = profile
    }
}
