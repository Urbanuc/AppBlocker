package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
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

data class DayUi(
    val loading: Boolean = true,
    val day: WorkoutDay? = null,
    val exercises: List<Exercise> = emptyList(),
    val useLb: Boolean = false,
)

/** One workout day of a plan: its name, weekdays and ordered exercises. */
class DayViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    settings: SettingsStore,
) : ViewModel() {

    private val dayId: Long = checkNotNull(savedState["dayId"])

    val ui: StateFlow<DayUi> = combine(repo.observeDay(dayId), repo.exercises, settings.state) { day, exercises, s ->
        DayUi(
            loading = false,
            day = day,
            exercises = exercises.filter { it.dayId == dayId }.sortedBy { it.sortOrder },
            useLb = s.useLb,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayUi())

    fun rename(name: String) {
        val day = ui.value.day ?: return
        if (name.isBlank()) return
        viewModelScope.launch { repo.updateDay(day.copy(name = name.trim())) }
    }

    /** A weekday belongs to at most one workout day of the plan: taking it here frees it elsewhere. */
    fun toggleWeekday(weekday: Int) {
        val day = ui.value.day ?: return
        val turnOn = weekday !in day.weekdayList()
        viewModelScope.launch { repo.assignWeekday(day.planId, weekday, if (turnOn) day.id else null) }
    }

    fun reorder(ordered: List<Exercise>) {
        viewModelScope.launch { repo.reorder(ordered) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.deleteDay(dayId)
            onDone()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { DayViewModel(createSavedStateHandle(), container.repo, container.settings) }
        }
    }
}
