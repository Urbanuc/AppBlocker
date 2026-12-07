package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
import com.apexform.app.data.Plan
import com.apexform.app.data.WorkoutDay
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.restLabel
import com.apexform.app.data.weekdayList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DayPlan(val day: WorkoutDay, val exercises: List<Exercise>)

/** One weekday of the schedule: the workout day on it, or a rest day with its label. */
data class WeekdaySlot(val weekday: Int, val day: WorkoutDay?, val restLabel: String)

data class PlanUi(
    val loading: Boolean = true,
    val plan: Plan? = null,
    val days: List<DayPlan> = emptyList(),
    val week: List<WeekdaySlot> = emptyList(),
)

/** One plan: its name, weekly schedule and workout days. */
class PlanViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
) : ViewModel() {

    private val planId: Long = checkNotNull(savedState["planId"])

    val ui: StateFlow<PlanUi> = combine(repo.observePlan(planId), repo.allDays, repo.exercises) { plan, allDays, exercises ->
        val days = allDays.filter { it.planId == planId }
        PlanUi(
            loading = false,
            plan = plan,
            days = days.map { d -> DayPlan(d, exercises.filter { it.dayId == d.id }.sortedBy { it.sortOrder }) },
            week = (1..7).map { weekday ->
                WeekdaySlot(weekday, days.firstOrNull { weekday in it.weekdayList() }, plan?.restLabel(weekday) ?: "Rest")
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanUi())

    fun setActive() {
        viewModelScope.launch { repo.setActivePlan(planId) }
    }

    fun rename(name: String, note: String) {
        viewModelScope.launch { repo.renamePlan(planId, name, note) }
    }

    fun setSafety(text: String) {
        viewModelScope.launch { repo.setSafetyNote(planId, text) }
    }

    fun setWarmUp(text: String) {
        viewModelScope.launch { repo.setWarmUp(planId, text) }
    }

    /** Puts a weekday on a workout day, or makes it a rest day with `dayId = null`. */
    fun assign(weekday: Int, dayId: Long?) {
        viewModelScope.launch { repo.assignWeekday(planId, weekday, dayId) }
    }

    fun setRestLabel(weekday: Int, label: String) {
        viewModelScope.launch { repo.setRestLabel(planId, weekday, label) }
    }

    fun addDay(name: String, onAdded: (Long) -> Unit) {
        viewModelScope.launch { onAdded(repo.addDay(planId, name)) }
    }

    /** Restores a template-based plan (e.g. Luka's Plan) to exactly its original. */
    fun resetToOriginal() {
        viewModelScope.launch { repo.resetPlanToTemplate(planId) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { PlanViewModel(createSavedStateHandle(), container.repo) }
        }
    }
}
