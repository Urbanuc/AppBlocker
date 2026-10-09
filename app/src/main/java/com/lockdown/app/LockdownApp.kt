package com.lockdown.app

import android.app.Application
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.service.Notifications

class LockdownApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LockdownStore.init(this)
        Notifications.createChannels(this)
    }
}
