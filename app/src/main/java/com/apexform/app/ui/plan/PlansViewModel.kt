package com.apexform.app.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Plan
import com.apexform.app.data.PlanSpec
import com.apexform.app.data.PlanTemplate
import com.apexform.app.data.PlanTemplates
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.weekdayList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One row of the plan list. */
data class PlanSummary(val plan: Plan, val workouts: Int, val daysPerWeek: Int, val exercises: Int)

data class PlansUi(val loading: Boolean = true, val plans: List<PlanSummary> = emptyList())

class PlansViewModel(private val repo: WorkoutRepository) : ViewModel() {

    val ui: StateFlow<PlansUi> = combine(repo.plans, repo.allDays, repo.exercises) { plans, days, exercises ->
        PlansUi(
            loading = false,
            plans = plans.map { plan ->
                val planDays = days.filter { it.planId == plan.id }
                val dayIds = planDays.map { it.id }.toSet()
                PlanSummary(
                    plan = plan,
                    workouts = planDays.size,
                    daysPerWeek = planDays.flatMap { it.weekdayList() }.distinct().size,
                    exercises = exercises.count { it.dayId in dayIds },
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlansUi())

    /** Creates an empty plan and hands back its id so the editor can open on it. */
    fun create(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repo.createPlan(PlanSpec(name = name))) }
    }

    /** A new plan from a template. It is not made active: that stays the user's call. */
    fun createFromTemplate(template: PlanTemplate, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            onCreated(repo.createPlan(template.spec, templateKey = PlanTemplates.byKey(template.key)?.key))
        }
    }

    fun setNote(planId: Long, name: String, note: String) {
        viewModelScope.launch { repo.renamePlan(planId, name, note) }
    }

    fun duplicate(plan: Plan) {
        viewModelScope.launch { repo.duplicatePlan(plan.id) }
    }

    fun rename(plan: Plan, name: String, note: String) {
        viewModelScope.launch { repo.renamePlan(plan.id, name, note) }
    }

    /** Workout history is kept; it stays linked to the plan's name. */
    fun delete(plan: Plan) {
        viewModelScope.launch { repo.deletePlan(plan.id) }
    }

    fun setActive(plan: Plan) {
        viewModelScope.launch { repo.setActivePlan(plan.id) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { PlansViewModel(container.repo) }
        }
    }
}
