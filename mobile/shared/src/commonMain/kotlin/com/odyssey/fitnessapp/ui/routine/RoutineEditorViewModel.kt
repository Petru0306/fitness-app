package com.odyssey.fitnessapp.ui.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.RoutineDraft
import com.odyssey.fitnessapp.data.repository.RoutineExerciseDraft
import com.odyssey.fitnessapp.data.repository.RoutineProblem
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Recommendation
import com.odyssey.fitnessapp.domain.TrainingGuidance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Numbers are kept as typed text, so a field can be empty while it is being edited.
 * [repsMin] empty = a single target ([reps]); [rest] empty = automatic rest.
 */
data class EditorExercise(
    val id: String,
    val exerciseId: String,
    val name: String,
    val sets: String,
    val repsMin: String,
    val reps: String,
    val rest: String,
    val linkedToNext: Boolean,
    /** What the app recommends for this exercise, shown as a hint; null if it has none (cardio). */
    val recommendation: Recommendation? = null,
)

data class RoutineEditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val exercises: List<EditorExercise> = emptyList(),
    val problem: RoutineProblem? = null,
    val saving: Boolean = false,
)

class RoutineEditorViewModel(
    private val routineId: String?,
    private val routines: RoutineRepository,
    private val exercises: ExerciseRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {

    private val _state = MutableStateFlow(RoutineEditorState(loading = routineId != null, isNew = routineId == null))
    val state: StateFlow<RoutineEditorState> = _state.asStateFlow()

    /** The name and exercises as opened (empty for a new routine), to tell whether leaving loses anything. */
    private var opened: Pair<String, List<EditorExercise>> = "" to emptyList()

    /** True when going back now would lose edits: the editor asks first. */
    val hasChanges: Boolean
        get() = _state.value.let { !it.loading && (it.name.trim() to it.exercises) != (opened.first.trim() to opened.second) }

    init {
        if (routineId != null) {
            viewModelScope.launch {
                val draft = routines.load(routineId)
                val recommendations = draft?.exercises.orEmpty().associate {
                    it.exerciseId to exercises.profile(it.exerciseId)?.second?.let(TrainingGuidance::recommendation)
                }
                _state.value = if (draft == null) {
                    RoutineEditorState(loading = false, isNew = true)
                } else {
                    RoutineEditorState(
                        loading = false,
                        isNew = false,
                        name = draft.name,
                        exercises = draft.exercises.map {
                            EditorExercise(it.id, it.exerciseId, it.exerciseName, it.targetSets.toString(),
                                it.targetRepsMin?.toString().orEmpty(), it.targetReps.toString(),
                                it.restSeconds?.toString().orEmpty(), it.linkedToNext, recommendations[it.exerciseId])
                        },
                    )
                }
                opened = _state.value.name to _state.value.exercises
            }
        }
    }

    fun onNameChange(value: String) = _state.update { it.copy(name = value, problem = null) }

    fun addExercise(exerciseId: String) {
        viewModelScope.launch {
            val (name, profile) = exercises.profile(exerciseId) ?: return@launch
            // Starts from the recommended range for this kind of exercise, with automatic rest.
            val recommendation = TrainingGuidance.recommendation(profile)
            val entry = EditorExercise(
                id = newId(),
                exerciseId = exerciseId,
                name = name,
                sets = (recommendation?.defaultSets ?: 3).toString(),
                repsMin = recommendation?.repsMin?.toString() ?: "",
                reps = (recommendation?.repsMax ?: 10).toString(),
                rest = "",
                linkedToNext = false,
                recommendation = recommendation,
            )
            _state.update { it.copy(problem = null, exercises = it.exercises + entry) }
        }
    }

    fun update(index: Int, change: (EditorExercise) -> EditorExercise) = _state.update {
        it.copy(problem = null, exercises = it.exercises.mapIndexed { i, e -> if (i == index) change(e) else e })
    }

    fun move(index: Int, by: Int) = _state.update {
        val target = index + by
        if (target !in it.exercises.indices) return@update it
        val list = it.exercises.toMutableList()
        list.add(target, list.removeAt(index))
        it.copy(exercises = list)
    }

    fun remove(index: Int) = _state.update {
        it.copy(problem = null, exercises = it.exercises.filterIndexed { i, _ -> i != index })
    }

    fun save(onSaved: () -> Unit) {
        val current = _state.value
        if (current.saving) return
        val draft = RoutineDraft(
            id = routineId,
            name = current.name,
            exercises = current.exercises.map {
                RoutineExerciseDraft(
                    id = it.id,
                    exerciseId = it.exerciseId,
                    exerciseName = it.name,
                    targetSets = it.sets.toIntOrNull() ?: 0,
                    targetReps = it.reps.toIntOrNull() ?: 0,
                    targetRepsMin = if (it.repsMin.isBlank()) null else it.repsMin.toIntOrNull() ?: 0,
                    restSeconds = if (it.rest.isBlank()) null else it.rest.toIntOrNull() ?: -1,
                    linkedToNext = it.linkedToNext,
                )
            },
        )
        routines.validate(draft)?.let { problem ->
            _state.update { it.copy(problem = problem) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            routines.save(draft)
            sync.requestSync()
            onSaved()
        }
    }
}
