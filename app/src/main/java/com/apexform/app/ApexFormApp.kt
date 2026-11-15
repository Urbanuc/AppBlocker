package com.apexform.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.apexform.app.data.AppDatabase
import com.apexform.app.data.Backup
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.friends.FriendsRepository
import com.apexform.app.reminder.ReminderScheduler
import com.apexform.app.timer.Notifications
import com.apexform.app.timer.RestTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container: one instance of each app-wide object. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(context)
    val repo = WorkoutRepository(AppDatabase.create(context))
    val backup = Backup(repo, settings)
    val friends = FriendsRepository(context.applicationContext, repo)

    /** Pushes the shared numbers after a workout. A no-op unless Friends is on and set up. */
    fun syncFriends() {
        if (!settings.state.value.friendsEnabled || !friends.available) return
        appScope.launch { runCatching { friends.syncStats() } }
    }
}

class ApexFormApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        RestTimer.init(this, container.settings)
        // An install that already has a plan (i.e. one upgraded from version 1) is not a new user.
        container.appScope.launch {
            if (!container.settings.state.value.onboarded && container.repo.getPlans().isNotEmpty()) {
                container.settings.update { it.copy(onboarded = true) }
            }
        }
        ReminderScheduler.schedule(this)
    }
}

/** Access to the container from a `viewModelFactory { initializer { … } }` block. */
val CreationExtras.container: AppContainer
    get() = (this[APPLICATION_KEY] as ApexFormApp).container
