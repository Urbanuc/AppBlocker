package com.lockin.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.google.firebase.FirebaseApp
import com.lockin.app.data.AppDatabase
import com.lockin.app.data.LockInRepository
import com.lockin.app.data.Prefs
import com.lockin.app.session.SessionService
import com.lockin.app.social.SocialRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LockInApplication : Application() {

    lateinit var repository: LockInRepository
        private set
    lateinit var prefs: Prefs
        private set

    /** Null unless this build contains google-services.json (see README: Firebase setup). */
    val social: SocialRepository? by lazy {
        if (FirebaseApp.getApps(this).isNotEmpty()) SocialRepository(this) else null
    }

    /** Outlives screens, so saves finish even if you leave the app right after tapping Save. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        repository = LockInRepository(this, AppDatabase.create(this))
        prefs = Prefs(this)

        val channel = NotificationChannel(
            SessionService.CHANNEL_ID,
            "Active session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "Shown while LockIn is recording a session" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

val Context.lockIn: LockInApplication
    get() = applicationContext as LockInApplication
