package com.apexform.app.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Exercise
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

data class PlanUi(val loading: Boolean = true, val days: List<DayPlan> = emptyList(), val useLb: Boolean = false)

class PlanViewModel(
    private val repo: WorkoutRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    val ui: StateFlow<PlanUi> = combine(repo.days, repo.exercises, settings.state) { days, exercises, s ->
        PlanUi(
            loading = false,
            days = days.map { d -> DayPlan(d, exercises.filter { it.dayId == d.id }.sortedBy { it.sortOrder }) },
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
        viewModelScope.launch { onAdded(repo.addExercise(dayId, settings.state.value.defaultRestSec)) }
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

    fun resetPlan() {
        viewModelScope.launch { repo.resetPlan() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { PlanViewModel(container.repo, container.settings) }
        }
    }
}
