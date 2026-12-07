package com.apexform.app.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.apexform.app.ApexFormApp
import com.apexform.app.data.DefaultPlan
import kotlinx.coroutines.runBlocking

/** Test set-up shared by the UI tests. */
object TestPlans {
    private val app: ApexFormApp get() = ApplicationProvider.getApplicationContext<Application>() as ApexFormApp

    /** Puts the app in the state of an upgraded install: Luka's Plan is the active plan, no onboarding. */
    fun installLukasPlan() = runBlocking {
        val repo = app.container.repo
        if (repo.getPlans().none { it.templateKey == DefaultPlan.KEY }) {
            repo.createPlan(DefaultPlan.spec, active = true, templateKey = DefaultPlan.KEY)
        }
        app.container.settings.update { it.copy(onboarded = true) }
    }
}
