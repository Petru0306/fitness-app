package com.odyssey.fitnessapp.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.LoggedSet
import com.odyssey.fitnessapp.data.repository.Performance
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutExercise
import com.odyssey.fitnessapp.data.repository.WorkoutLimitException
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.timer.RestTimer
import com.odyssey.fitnessapp.data.timer.RestTimerState
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.Suggestion
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.UndoState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the previous workouts say about an exercise: shown as "last time" and as a suggestion.
 * [bestBeforeMilli]: the best estimated 1RM before this workout (kg x 1000), the bar for a record;
 * null when there is nothing to beat yet.
 */
data class ExerciseContext(val last: Performance?, val suggestion: Suggestion?, val bestBeforeMilli: Long? = null)

/** How the workout screen is left: to the summary of a finished workout, or simply closed. */
sealed interface WorkoutExit {
    data class Finished(val sessionId: String) : WorkoutExit
    data object Closed : WorkoutExit
}

/** The set being typed for an exercise; only stored once the user edits it (otherwise defaults apply). */
data class SetInput(
    val weight: String,
    val reps: String,
    val warmup: Boolean,
    val error: String? = null,
    /** Reps in reserve, if given; a new set always starts without. */
    val rir: Int? = null,
)

sealed interface ActiveWorkoutState {
    data object Loading : ActiveWorkoutState

    /** Finished, discarded, or never started: the screen closes. */
    data object None : ActiveWorkoutState

    data class Active(val workout: Workout) : ActiveWorkoutState
}

class ActiveWorkoutViewModel(
    private val workouts: WorkoutRepository,
    profile: ProfileRepository,
    private val restTimer: RestTimer,
    private val sync: SyncCoordinator,
) : ViewModel() {

    val state: StateFlow<ActiveWorkoutState> = workouts.observeActive()
        .map { if (it == null) ActiveWorkoutState.None else ActiveWorkoutState.Active(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveWorkoutState.Loading)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.KG)

    val timer: StateFlow<RestTimerState?> = restTimer.state

    val canAlertOnTime: Boolean get() = restTimer.canAlertOnTime

    private val _contexts = MutableStateFlow<Map<String, ExerciseContext>>(emptyMap())
    val contexts: StateFlow<Map<String, ExerciseContext>> = _contexts.asStateFlow()

    private val _inputs = MutableStateFlow<Map<String, SetInput>>(emptyMap())
    val inputs: StateFlow<Map<String, SetInput>> = _inputs.asStateFlow()

    /** The unit [contexts] were computed in (suggestions are in the user's unit). */
    private var contextsUnit: WeightUnit? = null

    init {
        // Load "last time" + suggestion once per exercise, and again for all if the unit changes.
        viewModelScope.launch {
            val workoutShape = state.map { (it as? ActiveWorkoutState.Active)?.workout }
                .filterNotNull()
                .distinctUntilChanged { a, b ->
                    a.id == b.id && a.exercises.map { it.exerciseId to it.target } == b.exercises.map { it.exerciseId to it.target }
                }
            combine(workoutShape, unit) { workout, unit -> workout to unit }
                .collect { (workout, unit) -> loadContexts(workout, unit) }
        }
    }

    private suspend fun loadContexts(workout: Workout, unit: WeightUnit) {
        if (contextsUnit != unit) {
            _contexts.value = emptyMap()
            contextsUnit = unit
        }
        val suggest = workouts.observeSuggestionsEnabled().first()
        for (exercise in workout.exercises) {
            if (exercise.exerciseId in _contexts.value) continue
            val last = workouts.recentPerformances(exercise.exerciseId, excludeSessionId = workout.id).firstOrNull()
            val suggestion = plan(exercise)?.takeIf { suggest }?.let { plan ->
                val recent = workouts.recentPerformances(
                    exercise.exerciseId, excludeSessionId = workout.id, requireWorkingSet = true,
                    limit = Progression.LOOKBACK.toLong(),
                )
                Progression.suggest(recent.map { it.workingSets }, plan.sets, plan.repsMin, plan.repsMax, unit)
            }
            val best = workouts.bestEstimatedBefore(exercise.exerciseId, workout.id, workout.startedAt)
            _contexts.update { it + (exercise.exerciseId to ExerciseContext(last, suggestion, best)) }
        }
    }

    /** What the input row shows before the user types: the last set done, else the suggestion, else last time. */
    fun defaultInput(exercise: WorkoutExercise): SetInput {
        val unit = unit.value
        exercise.sets.lastOrNull()?.let { return SetInput(unit.format(it.weightMilli, withUnit = false), it.reps.toString(), false) }
        val context = _contexts.value[exercise.exerciseId]
        context?.suggestion?.weightHundredths?.let { return SetInput(formatHundredths(it), context.suggestion.reps.toString(), false) }
        context?.last?.sets?.firstOrNull { !it.warmup }?.let {
            return SetInput(unit.format(it.weightMilli, withUnit = false), it.reps.toString(), false)
        }
        return SetInput("", plan(exercise)?.repsMin?.toString() ?: "", false)
    }

    /**
     * What the suggestion works toward: the routine's target, or for an exercise added freely the
     * recommended range for its kind (none for stretches and cardio, which aren't loaded).
     */
    private fun plan(exercise: WorkoutExercise): Plan? = exercise.target
        ?.let { Plan(it.targetSets, it.repsMin, it.targetReps) }
        ?: TrainingGuidance.recommendation(exercise.profile)
            ?.takeUnless { it.holdSeconds }
            ?.let { Plan(it.defaultSets, it.repsMin, it.repsMax) }

    private data class Plan(val sets: Int, val repsMin: Int, val repsMax: Int)

    fun onInputChange(exerciseId: String, input: SetInput) = _inputs.update { it + (exerciseId to input.copy(error = null)) }

    fun logSet(workout: Workout, exercise: WorkoutExercise) {
        val input = _inputs.value[exercise.exerciseId] ?: defaultInput(exercise)
        input.validationError()?.let { error ->
            _inputs.update { it + (exercise.exerciseId to input.copy(error = error)) }
            return
        }
        val parsed = parse(input)
        viewModelScope.launch {
            try {
                workouts.logSet(workout.id, exercise.exerciseId, parsed.first, parsed.second, input.warmup, input.rir)
            } catch (e: WorkoutLimitException) {
                _inputs.update { it + (exercise.exerciseId to input.copy(error = e.message)) }
                return@launch
            }
            // Next set starts from what was just done (the default), with warmup reset.
            _inputs.update { it - exercise.exerciseId }
            startRest(workout, exercise, parsed.second, input.warmup)
        }
    }

    /**
     * Rest after a set; inside a superset only after its last exercise (the group is done
     * back-to-back). A fixed rest from the routine wins; otherwise it is sized from the exercise
     * and the set just done (heavier and bigger lifts rest longer, warm-ups less).
     */
    private suspend fun startRest(workout: Workout, exercise: WorkoutExercise, reps: Int, warmup: Boolean) {
        val group = exercise.target?.supersetGroup
        val index = workout.exercises.indexOfFirst { it.exerciseId == exercise.exerciseId }
        val next = workout.exercises.getOrNull(index + 1)
        if (group != null && next?.target?.supersetGroup == group) return
        val seconds = exercise.target?.restSeconds ?: TrainingGuidance.restAfter(exercise.profile, reps, warmup)
        restTimer.start(seconds, exercise.name)
    }

    /** Returns an error message, or null when saved. */
    suspend fun updateSet(set: LoggedSet, input: SetInput): String? {
        input.validationError()?.let { return it }
        val parsed = parse(input)
        return try {
            workouts.updateSet(set.id, parsed.first, parsed.second, input.warmup, input.rir)
            null
        } catch (e: WorkoutLimitException) {
            e.message
        }
    }

    /** Rates a set already logged (null takes the rating back); weight and reps stay. */
    fun rateSet(set: LoggedSet, rir: Int?) {
        viewModelScope.launch { workouts.updateSet(set.id, set.weightMilli, set.reps, set.warmup, rir) }
    }

    val undo = UndoState(viewModelScope)

    fun deleteSet(set: LoggedSet) {
        viewModelScope.launch {
            val deleted = workouts.deleteSet(set.id) ?: return@launch
            undo.offer(Strings.undoDeletedSet(unit.value.format(set.weightMilli), set.reps)) { workouts.restoreSet(deleted) }
        }
    }

    fun addExercise(workoutId: String, exerciseId: String) {
        viewModelScope.launch { workouts.addExercise(workoutId, exerciseId) }
    }

    /** Takes the exercise out with its sets; undo brings back both, and what was being typed for it. */
    fun removeExercise(workoutId: String, exercise: WorkoutExercise) {
        val id = exercise.exerciseId
        viewModelScope.launch {
            val removed = workouts.removeExercise(workoutId, id)
            val typed = _inputs.value[id]
            _inputs.update { it - id }
            undo.offer(Strings.undoRemovedExercise(exercise.name)) {
                workouts.restoreExercise(removed)
                if (typed != null) _inputs.update { it + (id to typed) }
            }
        }
    }

    private val _exit = MutableStateFlow<WorkoutExit?>(null)

    /** Set once the workout is finished or discarded: where to go next. */
    val exit: StateFlow<WorkoutExit?> = _exit.asStateFlow()

    /**
     * True from the moment finish/discard is asked: the workout disappears from the database before
     * [exit] is known, and the screen must not close itself in between.
     */
    var leaving = false
        private set

    fun finish(workoutId: String) {
        leaving = true
        viewModelScope.launch {
            restTimer.skip()
            val kept = workouts.finish(workoutId)
            sync.requestSync()
            _exit.value = if (kept) WorkoutExit.Finished(workoutId) else WorkoutExit.Closed
        }
    }

    fun discard(workoutId: String) {
        leaving = true
        viewModelScope.launch {
            restTimer.skip()
            workouts.delete(workoutId)
            sync.requestSync()
            _exit.value = WorkoutExit.Closed
        }
    }

    fun adjustRest(seconds: Int) {
        viewModelScope.launch { restTimer.adjust(seconds) }
    }

    fun skipRest() {
        viewModelScope.launch { restTimer.skip() }
    }

    fun requestOnTimeAlerts() = restTimer.requestOnTimePermission()

    private fun SetInput.validationError(): String? {
        val hundredths = parseHundredths(weight)
        val reps = reps.toIntOrNull()
        return when {
            hundredths == null || unit.value.toMilli(hundredths) > WorkoutRepository.MAX_WEIGHT_MILLI -> Strings.weightInvalid
            reps == null || reps !in 1..WorkoutRepository.MAX_REPS -> Strings.repsInvalid
            else -> null
        }
    }

    /** (weight kg x 1000, reps) of an input that passed [validationError]. */
    private fun parse(input: SetInput): Pair<Long, Int> =
        unit.value.toMilli(parseHundredths(input.weight)!!) to input.reps.toInt()
}
