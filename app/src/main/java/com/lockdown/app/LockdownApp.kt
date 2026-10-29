package com.lockdown.app

import android.app.Application
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.service.BlockerAccessibilityService
import com.lockdown.app.service.LockdownService
import com.lockdown.app.service.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LockdownApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        LockdownStore.init(this)
        Notifications.createChannels(this)
        // Wake the background work up (or let it sleep) whenever limits, sessions or unlocks change.
        appScope.launch {
            LockdownStore.state
                .map { BlockEngine.needsBackground(it, System.currentTimeMillis()) }
                .distinctUntilChanged()
                .collect {
                    LockdownService.sync(this@LockdownApp)
                    BlockerAccessibilityService.instance?.onStateChanged()
                }
        }
    }
}
