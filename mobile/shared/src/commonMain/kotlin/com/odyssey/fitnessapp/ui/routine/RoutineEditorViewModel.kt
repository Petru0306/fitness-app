package com.odyssey.fitnessapp.ui.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.RoutineDraft
import com.odyssey.fitnessapp.data.repository.RoutineExerciseDraft
import com.odyssey.fitnessapp.data.repository.RoutineProblem
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Recommendation
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.UndoState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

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
) {
    /**
     * Whether a value on the card is outside the recommendation, so "Aplică" would mean something:
     * sets outside its range, a rep range not inside the recommended one (an empty minimum = a
     * single target: 8 alone is inside 5–8), or a fixed rest more than [REST_TOLERANCE_SECONDS] away
     * from the recommended one (automatic rest is always fine). 3 × 6–8 against 3–5 × 5–8 is inside.
     *
     * A field being typed (empty or not a number) doesn't count: the chip doesn't flicker while
     * editing, and an unusable value is the save validation's to report. False without a recommendation.
     */
    val departsFromRecommendation: Boolean
        get() {
            val r = recommendation ?: return false
            val sets = sets.toIntOrNull()
            val max = reps.toIntOrNull()
            val min = if (repsMin.isBlank()) max else repsMin.toIntOrNull()
            val rest = rest.toIntOrNull()
            return (sets != null && !r.setsInRange(sets)) ||
                (min != null && min < r.repsMin) ||
                (max != null && max > r.repsMax) ||
                (rest != null && abs(rest - r.restSeconds) > REST_TOLERANCE_SECONDS)
        }

    /**
     * The card with the recommendation applied: the rep range and automatic rest; the sets are
     * kept when already in range (3 of "3–5" stays 3), otherwise they take the routine default.
     * Unchanged without a recommendation.
     */
    fun withRecommendation(): EditorExercise {
        val r = recommendation ?: return this
        val keptSets = sets.toIntOrNull()?.takeIf(r::setsInRange) ?: r.defaultSets
        return copy(
            sets = keptSets.toString(),
            repsMin = if (r.repsMin == r.repsMax) "" else r.repsMin.toString(),
            reps = r.repsMax.toString(),
            rest = "",
        )
    }

    companion object {
        /** A fixed rest this close to the recommended one counts as following it (2:30 or 3:30 for ~3:00). */
        const val REST_TOLERANCE_SECONDS = 30
    }
}

/**
 * The list with the card at [index] joined to (or separated from) the next one. The last card has
 * no next one: unchanged, as for an index outside the list.
 */
fun List<EditorExercise>.withSupersetToggled(index: Int): List<EditorExercise> =
    if (index !in 0 until lastIndex) this
    else mapIndexed { i, e -> if (i == index) e.copy(linkedToNext = !e.linkedToNext) else e }

/**
 * The list with a removed card back at [index] (at the end if the list got shorter meanwhile).
 * Superset links live on the cards, so a pair it was part of is joined again.
 */
fun List<EditorExercise>.withRestored(removed: EditorExercise, index: Int): List<EditorExercise> =
    if (any { it.id == removed.id }) this
    else toMutableList().apply { add(index.coerceIn(0, size), removed) }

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
    /** A new routine made from a split's page becomes its last day. */
    private val splits: SplitRepository,
    private val splitId: String? = null,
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

    /** "Aplică" on the card: its targets become the recommended ones. */
    fun applyRecommendation(index: Int) = update(index) { it.withRecommendation() }

    /** From the card's menu: joins it with the next one (or separates them). The last can't be joined. */
    fun toggleSuperset(index: Int) = _state.update {
        val exercises = it.exercises.withSupersetToggled(index)
        if (exercises == it.exercises) it else it.copy(problem = null, exercises = exercises)
    }

    val undo = UndoState(viewModelScope)

    /** Takes the card out; undo puts it back in its place, with everything typed on it. */
    fun remove(index: Int) {
        val removed = _state.value.exercises.getOrNull(index) ?: return
        _state.update { s -> s.copy(problem = null, exercises = s.exercises.filterNot { it.id == removed.id }) }
        undo.offer(Strings.undoRemovedExercise(removed.name)) {
            _state.update { it.copy(problem = null, exercises = it.exercises.withRestored(removed, index)) }
        }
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
            val savedId = routines.save(draft)
            if (routineId == null && splitId != null) splits.addDays(splitId, listOf(savedId))
            sync.requestSync()
            onSaved()
        }
    }
}
