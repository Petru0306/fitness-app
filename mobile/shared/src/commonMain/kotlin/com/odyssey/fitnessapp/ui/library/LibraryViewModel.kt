package com.odyssey.fitnessapp.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.components.filterByName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Backs both the Exercises tab and the exercise picker (routine editor, active workout). */
class LibraryViewModel(
    private val exercises: ExerciseRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Always from the local database, so it works offline; null until first loaded. */
    val sections: StateFlow<List<MuscleGroupSection>?> =
        combine(exercises.observeLibrary(), _query) { all, q -> all.filterByName(q) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val muscleGroups: StateFlow<List<MuscleGroup>> = exercises.observeMuscleGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncStatus: StateFlow<SyncStatus> = sync.status

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun refresh() = sync.requestSync()

    fun createExercise(name: String, muscleGroupId: String, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val id = exercises.createCustomExercise(name, muscleGroupId)
            sync.requestSync()
            onCreated(id)
        }
    }
}
