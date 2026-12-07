package com.apexform.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.PlanSpec
import com.apexform.app.data.PlanTemplate
import com.apexform.app.data.PlanTemplates
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Decides whether the app starts with onboarding, and creates the first plan.
 *
 * Onboarding is for a fresh install only: no plan in the database and never finished before. An
 * install upgraded from the first version already has Luka's Plan and never sees it.
 */
class OnboardingViewModel(
    private val repo: WorkoutRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    /** `null` while the database is loading, then whether onboarding has to be shown. */
    val needed: StateFlow<Boolean?> = combine(repo.plans, settings.state) { plans, s ->
        !s.onboarded && plans.none { it.active }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Starts from a template; the plan becomes the active one. A built-in plan that is already
     * there (Ski Legs) is activated instead of copied.
     */
    fun startFromTemplate(template: PlanTemplate, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val builtIn = repo.getPlans().firstOrNull { it.templateKey == template.key && template.key != PlanTemplates.empty.key }
            val id = builtIn?.id?.also { repo.setActivePlan(it) }
                ?: repo.createPlan(template.spec, active = true, templateKey = PlanTemplates.byKey(template.key)?.key)
            settings.update { it.copy(onboarded = true) }
            onDone(id)
        }
    }

    /** Starts with an empty plan of the user's own. */
    fun buildOwn(name: String, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repo.createPlan(PlanSpec(name = name), active = true)
            settings.update { it.copy(onboarded = true) }
            onDone(id)
        }
    }

    fun skip() = settings.update { it.copy(onboarded = true) }

    companion object {
        val Factory = viewModelFactory {
            initializer { OnboardingViewModel(container.repo, container.settings) }
        }
    }
}
