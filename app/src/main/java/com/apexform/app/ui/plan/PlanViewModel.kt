package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
import com.apexform.app.data.ExerciseSpec
import com.apexform.app.data.Plan
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutDay
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.weekdayList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DayPlan(val day: WorkoutDay, val exercises: List<Exercise>)

data class PlanUi(
    val loading: Boolean = true,
    val plan: Plan? = null,
    val days: List<DayPlan> = emptyList(),
    val useLb: Boolean = false,
)

class PlanViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    private val planId: Long = checkNotNull(savedState["planId"])

    val ui: StateFlow<PlanUi> = combine(repo.observePlan(planId), repo.allDays, repo.exercises, settings.state) { plan, days, exercises, s ->
        PlanUi(
            loading = false,
            plan = plan,
            days = days.filter { it.planId == planId }.map { d -> DayPlan(d, exercises.filter { it.dayId == d.id }.sortedBy { it.sortOrder }) },
            useLb = s.useLb,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanUi())

    fun move(exercise: Exercise, up: Boolean) {
        val list = ui.value.days.firstOrNull { it.day.id == exercise.dayId }?.exercises?.toMutableList() ?: return
        val from = list.indexOfFirst { it.id == exercise.id }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        viewModelScope.launch { repo.reorder(list) }
    }

    fun addExercise(dayId: Long, onAdded: (Long) -> Unit) {
        val spec = ExerciseSpec(name = "New exercise", targets = listOf(10, 10, 10), restSec = settings.state.value.defaultRestSec)
        viewModelScope.launch { onAdded(repo.addExercise(dayId, spec)) }
    }

    fun setActive() {
        viewModelScope.launch { repo.setActivePlan(planId) }
    }

    fun renameDay(day: WorkoutDay, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.updateDay(day.copy(name = name.trim())) }
    }

    /** A weekday belongs to at most one workout: assigning it here removes it elsewhere. */
    fun toggleWeekday(day: WorkoutDay, weekday: Int) {
        viewModelScope.launch {
            val turnOn = weekday !in day.weekdayList()
            ui.value.days.map { it.day }.forEach { d ->
                val current = d.weekdayList()
                val updated = when {
                    d.id == day.id && turnOn -> (current + weekday).sorted()
                    else -> current - weekday
                }
                if (updated != current) repo.updateDay(d.copy(weekdays = updated.joinToString(",")))
            }
        }
    }

    /** Restores a template-based plan (e.g. Luka's Plan) to exactly its original. */
    fun resetPlan() {
        val plan = ui.value.plan ?: return
        viewModelScope.launch { repo.resetPlanToTemplate(plan.id) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { PlanViewModel(createSavedStateHandle(), container.repo, container.settings) }
        }
    }
}
