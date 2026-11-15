package com.apexform.app.ui.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.CustomExercise
import com.apexform.app.data.ExerciseLibrary
import com.apexform.app.data.ExerciseType
import com.apexform.app.data.LibraryExercise
import com.apexform.app.data.SettingsStore
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.toLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUi(
    val query: String = "",
    /** Null = all categories. */
    val category: String? = null,
    val categories: List<String> = ExerciseLibrary.categories,
    val results: List<LibraryExercise> = emptyList(),
    val total: Int = 0,
)

/** Searchable exercise library (built-in + the user's own) for adding an exercise to a day. */
class LibraryViewModel(
    savedState: SavedStateHandle,
    private val repo: WorkoutRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    private val dayId: Long = checkNotNull(savedState["dayId"])

    private data class Filter(val query: String = "", val category: String? = null)

    private val filter = MutableStateFlow(Filter())

    val ui: StateFlow<LibraryUi> = combine(repo.customExercises, filter) { custom, f ->
        val mine = custom.map { it.toLibrary() }
        val all = mine + ExerciseLibrary.all
        LibraryUi(
            query = f.query,
            category = f.category,
            categories = ExerciseLibrary.categories + listOfNotNull(ExerciseLibrary.CUSTOM.takeIf { mine.isNotEmpty() }),
            results = ExerciseLibrary.search(all, f.query, f.category),
            total = all.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUi(results = ExerciseLibrary.all))

    fun setQuery(query: String) = filter.update { it.copy(query = query.take(40)) }

    fun setCategory(category: String?) = filter.update { it.copy(category = category) }

    /** Adds a library entry to the day and returns the new exercise's id for the editor. */
    fun add(entry: LibraryExercise, onAdded: (Long) -> Unit) {
        viewModelScope.launch {
            onAdded(repo.addExercise(dayId, entry.toSpec(settings.state.value.defaultRestSec)))
        }
    }

    /** Creates the user's own exercise, optionally keeps it in the library, and adds it to the day. */
    fun createCustom(name: String, cue: String, type: ExerciseType, saveToLibrary: Boolean, onAdded: (Long) -> Unit) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val custom = CustomExercise(
                name = clean,
                cue = cue.trim().take(200),
                timed = type == ExerciseType.TIMED,
                perSide = type == ExerciseType.PER_SIDE,
            )
            val known = repo.getCustomExercises().any { it.name.equals(clean, ignoreCase = true) }
            if (saveToLibrary && !known) repo.addCustomExercise(custom)
            onAdded(repo.addExercise(dayId, custom.toLibrary().toSpec(settings.state.value.defaultRestSec)))
        }
    }

    fun deleteCustom(entry: LibraryExercise) {
        val custom = entry.custom ?: return
        viewModelScope.launch { repo.deleteCustomExercise(custom) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { LibraryViewModel(createSavedStateHandle(), container.repo, container.settings) }
        }
    }
}
