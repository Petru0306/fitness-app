package com.odyssey.fitnessapp.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncStatus
import com.odyssey.fitnessapp.ui.components.ExerciseSearchIndex
import com.odyssey.fitnessapp.ui.components.MuscleGroupChip
import com.odyssey.fitnessapp.ui.components.equipmentKeys
import com.odyssey.fitnessapp.ui.components.filterByEquipment
import com.odyssey.fitnessapp.ui.components.filterByMuscleGroup
import com.odyssey.fitnessapp.ui.components.muscleGroupChips
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Backs both the Exercises tab and the exercise picker (routine editor, active workout). */
class LibraryViewModel(
    private val exercises: ExerciseRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _equipment = MutableStateFlow<String?>(null)
    /** Equipment filter (library key), null = all. */
    val equipment: StateFlow<String?> = _equipment.asStateFlow()

    private val _muscleGroup = MutableStateFlow<String?>(null)
    /** Muscle-group filter (section id), null = all. */
    val muscleGroup: StateFlow<String?> = _muscleGroup.asStateFlow()

    private val library = exercises.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Search index over the whole library, rebuilt only when the library changes. */
    private val index = library.map { it?.let(::ExerciseSearchIndex) }

    /** Always from the local database, so it works offline; null until first loaded. */
    val sections: StateFlow<List<MuscleGroupSection>?> =
        combine(index, _query, _equipment, _muscleGroup) { idx, q, eq, mg ->
            idx?.filter(q)?.filterByMuscleGroup(mg)?.filterByEquipment(eq)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The equipment chips: what the library actually contains. */
    val equipmentKeys: StateFlow<List<String>> = library.map { it?.equipmentKeys().orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The muscle-group chips: the library's groups, in its order. Empty = an empty library. */
    val muscleGroupChips: StateFlow<List<MuscleGroupChip>> = library.map { it?.muscleGroupChips().orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val muscleGroups: StateFlow<List<MuscleGroup>> = exercises.observeMuscleGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncStatus: StateFlow<SyncStatus> = sync.status

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun onEquipmentChange(value: String?) {
        _equipment.value = value
    }

    fun onMuscleGroupChange(value: String?) {
        _muscleGroup.value = value
    }

    /** "Șterge filtrele" from the no-results state: back to the whole library (search included). */
    fun clearFilters() {
        _query.value = ""
        _equipment.value = null
        _muscleGroup.value = null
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
