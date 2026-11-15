package com.apexform.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Plan
import com.apexform.app.data.restLabel
import com.apexform.app.data.Exercise
import com.apexform.app.data.Session
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutDay
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.inMode
import com.apexform.app.data.weekdayList
import com.apexform.app.domain.Stats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayUi(
    val loading: Boolean = true,
    val date: LocalDate = LocalDate.now(),
    /** The active plan; null when there is none (yet). */
    val plan: Plan? = null,
    /** The workout shown: today's planned one, or one picked on a rest day. */
    val day: WorkoutDay? = null,
    val scheduledToday: Boolean = false,
    val exercises: List<Exercise> = emptyList(),
    val allDays: List<WorkoutDay> = emptyList(),
    val active: Session? = null,
    val doneToday: Session? = null,
    val restLabel: String = "Rest",
    val useLb: Boolean = false,
)

class TodayViewModel(
    private val repo: WorkoutRepository,
    settings: SettingsStore,
) : ViewModel() {

    private data class Local(val date: LocalDate = LocalDate.now(), val pickedDayId: Long? = null)

    private val local = MutableStateFlow(Local())

    private data class PlanData(val plan: Plan?, val days: List<WorkoutDay>, val exercises: List<Exercise>)

    private val plan = combine(repo.activePlan, repo.activeDays, repo.exercises, ::PlanData)
    private val sessions = combine(repo.activeSession, repo.finishedSessions) { active, done -> active to done }

    val ui: StateFlow<TodayUi> = combine(plan, sessions, local, settings.state) { (activePlan, days, exercises), (active, done), l, s ->
        val weekday = l.date.dayOfWeek.value
        val scheduled = days.firstOrNull { weekday in it.weekdayList() }
        val day = days.firstOrNull { it.id == l.pickedDayId } ?: scheduled
        TodayUi(
            loading = false,
            date = l.date,
            plan = activePlan,
            day = day,
            scheduledToday = day != null && day.id == scheduled?.id,
            exercises = exercises.filter { day != null && it.dayId == day.id && it.inMode(day.swapMode) },
            allDays = days,
            active = active,
            doneToday = done.firstOrNull { Stats.dateOf(it.startedAt) == l.date },
            restLabel = activePlan?.restLabel(weekday) ?: "Rest",
            useLb = s.useLb,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    /** Called when the screen comes back to the foreground, in case midnight has passed. */
    fun refreshDate() = local.update { if (it.date == LocalDate.now()) it else Local() }

    fun pickDay(dayId: Long?) = local.update { it.copy(pickedDayId = dayId) }

    fun setSwapMode(mode: Int) {
        val day = ui.value.day ?: return
        viewModelScope.launch { repo.setSwapMode(day.id, mode) }
    }

    fun start(onStarted: (Long) -> Unit) {
        val day = ui.value.day ?: return
        viewModelScope.launch { onStarted(repo.startSession(day)) }
    }

    fun discardActive() {
        val active = ui.value.active ?: return
        viewModelScope.launch { repo.deleteSession(active.id) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { TodayViewModel(container.repo, container.settings) }
        }
    }
}
