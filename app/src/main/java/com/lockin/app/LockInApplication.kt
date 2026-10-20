package com.lockin.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.lockin.app.data.AppDatabase
import com.lockin.app.data.LockInRepository
import com.lockin.app.data.Prefs
import com.lockin.app.session.SessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LockInApplication : Application() {

    lateinit var repository: LockInRepository
        private set
    lateinit var prefs: Prefs
        private set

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
