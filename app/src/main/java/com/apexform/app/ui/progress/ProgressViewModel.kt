package com.apexform.app.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.Session
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.weekdayList
import com.apexform.app.domain.Stats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

enum class DayState { DONE, MISSED, PLANNED, REST }

data class CalendarDay(val date: LocalDate, val state: DayState, val isToday: Boolean)

data class HistoryItem(val session: Session, val sets: Int, val reps: Int)

data class ProgressUi(
    val loading: Boolean = true,
    val streak: Int = 0,
    val sessionsThisWeek: Int = 0,
    val plannedPerWeek: Int = 0,
    val totalSessions: Int = 0,
    /** Weeks (oldest first), each Monday to Sunday. */
    val calendar: List<List<CalendarDay>> = emptyList(),
    val weeks: List<Stats.Week> = emptyList(),
    val exerciseNames: List<String> = emptyList(),
    val selectedExercise: String? = null,
    val exerciseTimed: Boolean = false,
    val exercisePoints: List<Stats.ExercisePoint> = emptyList(),
    val bests: List<Stats.PersonalBest> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
)

class ProgressViewModel(repo: WorkoutRepository) : ViewModel() {

    private val picked = MutableStateFlow<String?>(null)

    val ui: StateFlow<ProgressUi> = combine(repo.finishedSessions, repo.allLogs, repo.activeDays, picked) { sessions, allLogs, days, pick ->
        val finishedIds = sessions.map { it.id }.toSet()
        val logs = allLogs.filter { it.sessionId in finishedIds }
        val today = LocalDate.now()
        val training = days.flatMap { it.weekdayList() }.toSet()
        val doneDates = sessions.map { Stats.dateOf(it.startedAt) }.toSet()
        // Days before the very first workout were never "missed".
        val firstDate = doneDates.minOrNull()
        val weeks = Stats.weeks(sessions, logs, WEEKS, today)

        // Most recently trained exercises first.
        val names = logs.asReversed().map { it.exerciseName }.distinct()
        val selected = pick?.takeIf { it in names } ?: names.firstOrNull()
        val logsBySession = logs.groupBy { it.sessionId }

        ProgressUi(
            loading = false,
            streak = Stats.streak(sessions, training, today),
            sessionsThisWeek = weeks.lastOrNull()?.sessions ?: 0,
            plannedPerWeek = training.size,
            totalSessions = sessions.size,
            calendar = weeks.takeLast(CALENDAR_WEEKS).map { week ->
                (0..6).map { offset ->
                    val date = week.start.plusDays(offset.toLong())
                    val planned = date.dayOfWeek.value in training
                    val state = when {
                        date in doneDates -> DayState.DONE
                        planned && date.isBefore(today) && firstDate != null && date.isAfter(firstDate) -> DayState.MISSED
                        planned -> DayState.PLANNED
                        else -> DayState.REST
                    }
                    CalendarDay(date, state, date == today)
                }
            },
            weeks = weeks,
            exerciseNames = names,
            selectedExercise = selected,
            exerciseTimed = logs.lastOrNull { it.exerciseName == selected }?.timed ?: false,
            exercisePoints = selected?.let { Stats.exerciseHistory(it, sessions, logs) }.orEmpty(),
            bests = Stats.personalBests(logs),
            history = sessions.map { s ->
                val list = logsBySession[s.id].orEmpty()
                HistoryItem(s, list.size, Stats.reps(list))
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUi())

    fun selectExercise(name: String) {
        picked.value = name
    }

    companion object {
        private const val WEEKS = 8
        private const val CALENDAR_WEEKS = 6

        val Factory = viewModelFactory {
            initializer { ProgressViewModel(container.repo) }
        }
    }
}
