package com.odyssey.fitnessapp.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.LoggedSet
import com.odyssey.fitnessapp.data.repository.Performance
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutExercise
import com.odyssey.fitnessapp.data.repository.WorkoutLimitException
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.timer.RestTimer
import com.odyssey.fitnessapp.data.timer.RestTimerState
import com.odyssey.fitnessapp.domain.MuscleLoad
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.SetPlanner
import com.odyssey.fitnessapp.domain.SetResult
import com.odyssey.fitnessapp.domain.SetTarget
import com.odyssey.fitnessapp.domain.Suggestion
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.domain.TrainingProfile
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
data class ExerciseContext(
    val last: Performance?,
    val suggestion: Suggestion?,
    val bestBeforeMilli: Long? = null,
    /** Working sets of the latest workout that had any: what each set is compared with. */
    val lastWorking: List<SetResult> = emptyList(),
)

/** How the workout screen is left: to the summary of a finished workout, or simply closed. */
sealed interface WorkoutExit {
    data class Finished(val sessionId: String) : WorkoutExit
    data object Closed : WorkoutExit
}

/** The set being typed for an exercise. An empty field stands for the target shown in it. */
data class SetInput(
    val weight: String = "",
    val reps: String = "",
    val warmup: Boolean = false,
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
    trainingProfiles: TrainingProfileRepository,
    private val restTimer: RestTimer,
    private val sync: SyncCoordinator,
) : ViewModel() {

    val state: StateFlow<ActiveWorkoutState> = workouts.observeActive()
        .map { if (it == null) ActiveWorkoutState.None else ActiveWorkoutState.Active(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveWorkoutState.Loading)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.KG)

    /** Focus and experience shape the targets and the rest. */
    val training: StateFlow<TrainingProfile?> = trainingProfiles.observe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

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
            val recent = workouts.recentPerformances(
                exercise.exerciseId, excludeSessionId = workout.id, requireWorkingSet = true,
                limit = Progression.LOOKBACK.toLong(),
            ).map { it.workingSets }
            val suggestion = plan(exercise)?.takeIf { suggest }
                ?.let { Progression.suggest(recent, it.sets, it.repsMin, it.repsMax, unit) }
            val best = workouts.bestEstimatedBefore(exercise.exerciseId, workout.id, workout.startedAt)
            _contexts.update { it + (exercise.exerciseId to ExerciseContext(last, suggestion, best, recent.firstOrNull().orEmpty())) }
        }
    }

    /**
     * What the sets still to do aim for, the next one first. The parameters are the screen's current
     * state, so the targets follow every set logged.
     */
    fun targets(
        exercise: WorkoutExercise,
        context: ExerciseContext? = _contexts.value[exercise.exerciseId],
        training: TrainingProfile? = this.training.value,
        unit: WeightUnit = this.unit.value,
    ): List<SetTarget> = SetPlanner.plan(request(exercise, context, training, unit))

    /** The sets after the first are lighter on purpose (strength work on a big lift). */
    fun hasTopSet(exercise: WorkoutExercise): Boolean = _contexts.value[exercise.exerciseId]
        ?.takeIf { it.suggestion != null }
        ?.let { SetPlanner.hasTopSet(request(exercise, it, training.value, unit.value)) } ?: false

    private fun request(exercise: WorkoutExercise, context: ExerciseContext?, training: TrainingProfile?, unit: WeightUnit): SetPlanner.Request {
        val recommendation = TrainingGuidance.recommendation(exercise.profile)
        val target = exercise.target
        return SetPlanner.Request(
            profile = exercise.profile,
            training = training,
            unit = unit,
            plannedSets = exercise.plannedSets(),
            // 0: nothing to propose (cardio added freely).
            repsMin = target?.repsMin ?: recommendation?.repsMin ?: 0,
            repsMax = target?.targetReps ?: recommendation?.repsMax ?: 0,
            held = exercise.held,
            suggestion = context?.suggestion,
            last = context?.lastWorking.orEmpty(),
            done = exercise.sets.filter { !it.warmup }.map { SetResult(it.weightMilli, it.reps, it.rir) },
        )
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
        val typed = _inputs.value[exercise.exerciseId] ?: SetInput()
        val input = typed.orTarget(targets(exercise).first())
        input.validationError()?.let { error ->
            _inputs.update { it + (exercise.exerciseId to typed.copy(error = error)) }
            return
        }
        val parsed = parse(input)
        viewModelScope.launch {
            try {
                workouts.logSet(workout.id, exercise.exerciseId, parsed.first, parsed.second, input.warmup, input.rir)
            } catch (e: WorkoutLimitException) {
                _inputs.update { it + (exercise.exerciseId to typed.copy(error = e.message)) }
                return@launch
            }
            // The next set starts from its own target, with warmup reset.
            _inputs.update { it - exercise.exerciseId }
            startRest(workout, exercise, SetResult(parsed.first, parsed.second, input.rir), input.warmup)
        }
    }

    /**
     * Rest after a set; inside a superset only after its last exercise (the group is done
     * back-to-back). A fixed rest from the routine wins; otherwise it is sized from the exercise
     * and the set just done (heavier, harder and bigger lifts rest longer, warm-ups less).
     */
    private suspend fun startRest(workout: Workout, exercise: WorkoutExercise, set: SetResult, warmup: Boolean) {
        val group = exercise.target?.supersetGroup
        val index = workout.exercises.indexOfFirst { it.exerciseId == exercise.exerciseId }
        val next = workout.exercises.getOrNull(index + 1)
        if (group != null && next?.target?.supersetGroup == group) return
        val previous = exercise.sets.lastOrNull { !it.warmup }
        val seconds = exercise.target?.restSeconds ?: automaticRest(exercise, set, warmup, previous)
        restTimer.start(seconds, exercise.name)
    }

    private fun automaticRest(exercise: WorkoutExercise, set: SetResult, warmup: Boolean, previous: LoggedSet?): Int =
        TrainingGuidance.restAfter(
            exercise.profile,
            // Seconds held say nothing about how heavy the set was.
            reps = set.reps.takeUnless { exercise.held },
            warmup = warmup,
            rir = set.rir,
            focus = training.value?.focus,
            previousReps = previous?.takeIf { it.weightMilli == set.weightMilli && !exercise.held }?.reps,
        )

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

    /**
     * Rates a set already logged (null takes the rating back); weight and reps stay. If its automatic
     * rest is still running, the rest follows the answer (longer after a set close to failure).
     */
    fun rateSet(exercise: WorkoutExercise, set: LoggedSet, rir: Int?) {
        viewModelScope.launch {
            workouts.updateSet(set.id, set.weightMilli, set.reps, set.warmup, rir)
            val resting = restTimer.state.value?.exerciseName == exercise.name && exercise.sets.lastOrNull()?.id == set.id
            if (!resting || exercise.target?.restSeconds != null) return@launch
            val previous = exercise.sets.lastOrNull { !it.warmup && it.id != set.id }
            fun rest(rir: Int?) = automaticRest(exercise, SetResult(set.weightMilli, set.reps, rir), set.warmup, previous)
            val change = rest(rir) - rest(set.rir)
            if (change != 0) restTimer.adjust(change)
        }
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

    /** Empty fields take the target's values (a warm-up: half the weight). */
    private fun SetInput.orTarget(target: SetTarget): SetInput {
        val (targetWeight, targetReps) =
            if (warmup) SetPlanner.warmup(target.weightHundredths, unit.value) else target.weightHundredths to target.reps
        return copy(
            weight = weight.ifBlank { targetWeight?.let(::formatHundredths).orEmpty() },
            reps = reps.ifBlank { targetReps.toString() },
        )
    }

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

internal fun WorkoutExercise.workingSets() = sets.count { !it.warmup }

/** The routine's sets; without a plan, the middle of the guideline for this kind of exercise. */
internal fun WorkoutExercise.plannedSets() = target?.targetSets ?: TrainingGuidance.recommendation(profile)?.defaultSets ?: 1

internal fun WorkoutExercise.needsSets() = workingSets() < plannedSets()

/** Its "reps" are seconds. */
internal val WorkoutExercise.held: Boolean get() = TrainingGuidance.recommendation(profile)?.holdSeconds == true

/** What the working sets done so far trained. */
internal fun Workout.muscleLoad(): MuscleLoad = MuscleLoad.of(exercises.map { it.profile to it.workingSets() })

/** Repetitions of the working sets, without holds and cardio (whose numbers aren't repetitions). */
internal fun Workout.countedReps(): Int = exercises
    .filter { !it.held && TrainingGuidance.recommendation(it.profile) != null }
    .sumOf { e -> e.sets.filter { !it.warmup }.sumOf { it.reps } }
