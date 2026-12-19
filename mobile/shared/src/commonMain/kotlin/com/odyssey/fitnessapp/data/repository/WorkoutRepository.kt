package com.odyssey.fitnessapp.data.repository

import com.odyssey.fitnessapp.domain.VolumeTale
import com.odyssey.fitnessapp.domain.Tale
import kotlinx.datetime.minus
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import com.odyssey.fitnessapp.domain.MuscleLoad
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.odyssey.fitnessapp.core.instantFromEpochMicros
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.core.toEpochMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Workout_session
import com.odyssey.fitnessapp.db.Workout_set
import com.odyssey.fitnessapp.domain.ExerciseProfile
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.SplitCatalog
import com.odyssey.fitnessapp.domain.Rir
import com.odyssey.fitnessapp.domain.SetResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

/** [rir]: reps in reserve (see [com.odyssey.fitnessapp.domain.Rir]); null = not given. */
data class LoggedSet(
    val id: String,
    val setNumber: Int,
    val weightMilli: Long,
    val reps: Int,
    val warmup: Boolean,
    val rir: Int? = null,
)

/**
 * The routine's plan for an exercise; null for exercises added freely during a workout.
 * [repsMin]..[targetReps] is the rep range (equal for a single target); [restSeconds] null = automatic.
 */
data class ExerciseTarget(
    val targetSets: Int,
    val targetReps: Int,
    val restSeconds: Int?,
    val supersetGroup: Int?,
    val repsMin: Int = targetReps,
)

data class WorkoutExercise(
    val exerciseId: String,
    val name: String,
    val target: ExerciseTarget?,
    val sets: List<LoggedSet>,
    /** How the exercise is trained (automatic rest, recommended range). */
    val profile: ExerciseProfile = ExerciseProfile(),
    /** Path of its small picture on the server; null for custom exercises. */
    val thumbnail: String? = null,
)

data class Workout(
    val id: String,
    val routineId: String?,
    val routineName: String?,
    val startedAt: Instant,
    val endedAt: Instant?,
    val exercises: List<WorkoutExercise>,
)

/** One earlier workout's sets for a single exercise. */
data class Performance(val sessionId: String, val startedAt: Instant, val sets: List<LoggedSet>) {
    val workingSets: List<SetResult> get() = sets.filter { !it.warmup }.map { SetResult(it.weightMilli, it.reps, it.rir) }
}

data class HistoryEntry(
    val id: String,
    val routineId: String?,
    val routineName: String?,
    val startedAt: Instant,
    val endedAt: Instant,
    val workingSets: Long,
    val volumeMilli: Long,
    val exerciseNames: List<String>,
)

/** A personal record set in one workout: [estimatedMilli] beat [previousMilli] (Epley 1RM, kg x 1000). */
data class SessionRecord(
    val exerciseId: String,
    val exerciseName: String,
    val weightMilli: Long,
    val reps: Int,
    val estimatedMilli: Long,
    val previousMilli: Long,
)

/** A deleted set, kept only as long as the deletion can be undone. */
class DeletedSet internal constructor(internal val row: Workout_set)

/** An exercise taken out of a workout, with its sets and its place on the screen, for undo. */
class RemovedExercise internal constructor(
    internal val sessionId: String,
    internal val exerciseId: String,
    internal val position: Int?,
    internal val sets: List<Workout_set>,
)

class WorkoutLimitException(message: String) : IllegalArgumentException(message)

/**
 * Workouts are recorded entirely on the device (they must work without signal in a gym); every
 * change bumps the session's modifiedAt and queues it for the next sync.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val db get() = database.db

    /** The local calendar day of every finished workout (one entry per workout), oldest first. */
    fun observeWorkoutDays(): Flow<List<LocalDate>> =
        db.workoutSessionQueries.selectFinishedStarts().asFlow().mapToList(database.io).map { starts ->
            val zone = timeZone()
            starts.map { instantFromEpochMicros(it).toLocalDateTime(zone).date }
        }

    /** What the workouts finished since Monday trained. */
    fun observeWeekMuscles(): Flow<MuscleLoad> = flow {
        val today = today()
        val monday = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
        val from = monday.atStartOfDayIn(timeZone()).toEpochMicros()
        emitAll(
            db.workoutSessionQueries.selectSetsPerExerciseSince(from).asFlow().mapToList(database.io).map { rows ->
                MuscleLoad.of(rows.map {
                    ExerciseProfile(it.category, it.mechanic, it.equipment, it.primary_muscles, it.muscle_group_name,
                        it.secondary_muscles) to it.working_sets.toInt()
                })
            }
        )
    }

    fun today(): LocalDate = clock.todayIn(timeZone())

    /** The local calendar day a workout started on. */
    fun dayOf(instant: Instant): LocalDate = instant.toLocalDateTime(timeZone()).date

    // ------------------------------------------------------------------ reading

    /** Whether a workout proposes weights and reps (on unless turned off; kept on this phone). */
    fun observeSuggestionsEnabled(): Flow<Boolean> =
        db.localStateQueries.selectValue(SUGGESTIONS_KEY).asFlow().mapToOneOrNull(database.io).map { it != "0" }

    suspend fun setSuggestionsEnabled(enabled: Boolean) = withContext(database.io) {
        db.localStateQueries.putValue(SUGGESTIONS_KEY, if (enabled) "1" else "0")
    }

    /** The workout in progress (at most one), live. */
    fun observeActive(): Flow<Workout?> =
        db.workoutSessionQueries.selectActive().asFlow().mapToOneOrNull(database.io)
            .flatMapLatest { session -> if (session == null) flowOf(null) else observeWorkout(session) }

    fun observeWorkout(sessionId: String): Flow<Workout?> =
        db.workoutSessionQueries.selectById(sessionId).asFlow().mapToOneOrNull(database.io)
            .flatMapLatest { session -> if (session == null) flowOf(null) else observeWorkout(session) }

    private fun observeWorkout(session: Workout_session): Flow<Workout> {
        val routineId = session.routine_id
        return combine(
            db.workoutSessionQueries.selectSets(session.id).asFlow().mapToList(database.io),
            db.workoutSessionQueries.selectSessionExercises(session.id).asFlow().mapToList(database.io),
            db.exerciseQueries.selectLibrary().asFlow().mapToList(database.io),
            if (routineId == null) flowOf(emptyList()) else db.routineQueries.selectExercises(routineId).asFlow().mapToList(database.io),
            if (routineId == null) flowOf(null) else db.routineQueries.selectById(routineId).asFlow().mapToOneOrNull(database.io),
        ) { sets, order, library, routineExercises, routine ->
            val names = library.associate { it.id to it.name }
            val thumbnails = library.associate { it.id to it.media_thumbnail }
            val profiles = library.associate {
                it.id to ExerciseProfile(it.category, it.mechanic, it.equipment, it.primary_muscles, it.muscle_group_name,
                    it.secondary_muscles, it.name in SplitCatalog.held)
            }
            val targets = routineExercises.groupBy { it.exercise_id }.mapValues { (_, rows) ->
                rows.first().let {
                    ExerciseTarget(it.target_sets, it.target_reps, it.rest_seconds, it.superset_group,
                        it.target_reps_min ?: it.target_reps)
                }
            }
            val setsByExercise = sets.groupBy { it.exercise_id }

            // Screen order: the device's own order, then the routine's, then anything else with sets
            // (e.g. a workout recorded on another device).
            // Exercises taken out of this workout stay out, although the routine still lists them.
            val (shown, takenOut) = order.partition { it.position >= 0 }
            val takenOutIds = takenOut.map { it.exercise_id }.toSet()
            val ordered = LinkedHashSet<String>()
            shown.forEach { ordered += it.exercise_id }
            routineExercises.forEach { if (it.exercise_id !in takenOutIds) ordered += it.exercise_id }
            setsByExercise.keys.sortedBy { names[it]?.lowercase() ?: it }.forEach { ordered += it }

            Workout(
                id = session.id,
                routineId = routineId,
                routineName = routine?.name,
                startedAt = instantFromEpochMicros(session.started_at),
                endedAt = session.ended_at?.let(::instantFromEpochMicros),
                exercises = ordered.map { exerciseId ->
                    WorkoutExercise(
                        exerciseId = exerciseId,
                        name = names[exerciseId] ?: "?",
                        target = targets[exerciseId],
                        sets = setsByExercise[exerciseId].orEmpty().map { it.toLoggedSet() },
                        profile = profiles[exerciseId] ?: ExerciseProfile(),
                        thumbnail = thumbnails[exerciseId],
                    )
                },
            )
        }
    }

    /**
     * The most recent earlier workouts containing the exercise, newest first. With
     * [requireWorkingSet], workouts where it only had warmup sets are skipped (for suggestions).
     */
    suspend fun recentPerformances(
        exerciseId: String,
        excludeSessionId: String? = null,
        requireWorkingSet: Boolean = false,
        limit: Long = 1,
    ): List<Performance> = withContext(database.io) {
        db.workoutSessionQueries
            .selectRecentWithExercise(excludeSessionId ?: "", exerciseId, if (requireWorkingSet) 1L else 0L, limit)
            .executeAsList()
            .map { session ->
                Performance(
                    sessionId = session.id,
                    startedAt = instantFromEpochMicros(session.started_at),
                    sets = db.workoutSessionQueries.selectSetsForExercise(session.id, exerciseId).executeAsList()
                        .map { it.toLoggedSet() },
                )
            }
    }

    fun observeHistory(): Flow<List<HistoryEntry>> = combine(
        db.workoutSessionQueries.selectFinished().asFlow().mapToList(database.io),
        db.workoutSessionQueries.selectFinishedExerciseNames().asFlow().mapToList(database.io),
    ) { sessions, names ->
        val namesBySession = names.groupBy({ it.session_id }, { it.name })
        sessions.map {
            HistoryEntry(
                id = it.id,
                routineId = it.routine_id,
                routineName = it.routine_name,
                startedAt = instantFromEpochMicros(it.started_at),
                endedAt = instantFromEpochMicros(it.ended_at),
                workingSets = it.working_sets,
                volumeMilli = it.volume_milli,
                exerciseNames = namesBySession[it.id].orEmpty(),
            )
        }
    }

    /**
     * The best estimated 1RM (Epley, kg x 1000) of [exerciseId] in finished workouts started before
     * [before], other than [sessionId]; null if it was never done with weight. A set above it is a
     * personal record — provisional, the server's records are computed from the full history.
     */
    suspend fun bestEstimatedBefore(exerciseId: String, sessionId: String, before: Instant): Long? = withContext(database.io) {
        db.workoutSessionQueries.selectEarlierWorkingSets(exerciseId, sessionId, before.toEpochMicros()).executeAsList()
            .filter { it.weight_grams > 0 }
            .maxOfOrNull { Progression.epleyMilli(it.weight_grams, it.reps) }
    }

    /** The records set in a workout: per exercise, its best set if it beat every earlier workout. */
    suspend fun records(sessionId: String): List<SessionRecord> = withContext(database.io) {
        val session = db.workoutSessionQueries.selectById(sessionId).executeAsOneOrNull() ?: return@withContext emptyList()
        val names = db.exerciseQueries.selectLibrary().executeAsList().associate { it.id to it.name }
        db.workoutSessionQueries.selectSets(sessionId).executeAsList()
            .filter { !it.warmup && it.weight_grams > 0 }
            .groupBy { it.exercise_id }
            .mapNotNull { (exerciseId, sets) ->
                val best = sets.maxBy { Progression.epleyMilli(it.weight_grams, it.reps) }
                val estimate = Progression.epleyMilli(best.weight_grams, best.reps)
                val previous = db.workoutSessionQueries
                    .selectEarlierWorkingSets(exerciseId, sessionId, session.started_at).executeAsList()
                    .filter { it.weight_grams > 0 }
                    .maxOfOrNull { Progression.epleyMilli(it.weight_grams, it.reps) }
                    ?: return@mapNotNull null // first time: nothing to beat
                if (estimate <= previous) return@mapNotNull null
                SessionRecord(exerciseId, names[exerciseId] ?: "?", best.weight_grams, best.reps, estimate, previous)
            }
            .sortedBy { it.exerciseName.lowercase() }
    }

    /**
     * The joke for a finished workout. The latest ones are remembered on this phone, so they don't
     * repeat; asking again for the same workout gives the same one.
     */
    suspend fun tale(sessionId: String, volumeMilli: Long, reps: Int): Tale? = withContext(database.io) {
        db.transactionWithResult {
            val told = db.localStateQueries.selectValue(TALES_KEY).executeAsOneOrNull()
                ?.lines()?.filter { ' ' in it }.orEmpty()
            val before = told.takeWhile { !it.startsWith("$sessionId ") }
            val tale = VolumeTale.pick(volumeMilli / 1000, reps, before.map { it.substringAfter(' ') }, sessionId.hashCode())
            if (tale != null && before.size == told.size) {
                // One more than is compared, so the latest workout still finds the ones before it.
                val kept = (told + "$sessionId ${tale.key}").takeLast(VolumeTale.MEMORY + 1)
                db.localStateQueries.putValue(TALES_KEY, kept.joinToString("\n"))
            }
            tale
        }
    }

    /** How many workouts have been finished: the voyage's distance. */
    fun observeFinishedCount(): Flow<Int> = observeWorkoutDays().map { it.size }

    // ------------------------------------------------------------------ changing

    /** Starts a workout, optionally from a routine. If one is already in progress, returns it instead. */
    suspend fun start(routineId: String?): String = withContext(database.io) {
        db.transactionWithResult {
            db.workoutSessionQueries.selectActive().executeAsOneOrNull()?.let { return@transactionWithResult it.id }
            val id = newId()
            val now = clock.nowMicros()
            val routine = routineId?.let { db.routineQueries.selectById(it).executeAsOneOrNull() }
            db.workoutSessionQueries.upsert(id, routine?.id, now, null, now)
            routine?.let { r ->
                db.routineQueries.selectExercises(r.id).executeAsList()
                    .map { it.exercise_id }.distinct()
                    .forEachIndexed { position, exerciseId ->
                        db.workoutSessionQueries.insertSessionExercise(id, exerciseId, position)
                    }
            }
            db.outboxQueries.enqueue(EntityType.SESSION.wire, id, Operation.UPSERT, null, now)
            id
        }
    }

    /** Adds an exercise to the workout's screen; it is synced once it has sets. */
    suspend fun addExercise(sessionId: String, exerciseId: String) = withContext(database.io) {
        db.transaction { placeLast(sessionId, exerciseId) }
    }

    /** Puts the exercise at the end of the screen, unless it is already on it (one taken out comes back). */
    private fun placeLast(sessionId: String, exerciseId: String) {
        val rows = db.workoutSessionQueries.selectSessionExercises(sessionId).executeAsList()
        if (rows.any { it.exercise_id == exerciseId && it.position >= 0 }) return
        setPosition(sessionId, exerciseId, (rows.maxOfOrNull { it.position } ?: -1) + 1)
    }

    private fun setPosition(sessionId: String, exerciseId: String, position: Int) {
        db.workoutSessionQueries.deleteSessionExercise(sessionId, exerciseId)
        db.workoutSessionQueries.insertSessionExercise(sessionId, exerciseId, position)
    }

    /**
     * Takes the exercise and its sets out of the workout (the routine itself is not changed): its row
     * stays, marked [TAKEN_OUT], so the routine's list doesn't bring it back. Returns what was
     * removed, for [restoreExercise].
     */
    suspend fun removeExercise(sessionId: String, exerciseId: String): RemovedExercise = withContext(database.io) {
        db.transactionWithResult {
            val sets = db.workoutSessionQueries.selectSetsForExercise(sessionId, exerciseId).executeAsList()
            val position = db.workoutSessionQueries.selectSessionExercises(sessionId).executeAsList()
                .firstOrNull { it.exercise_id == exerciseId }?.position?.takeIf { it >= 0 }
            db.workoutSessionQueries.deleteSetsForExercise(sessionId, exerciseId)
            setPosition(sessionId, exerciseId, TAKEN_OUT)
            if (sets.isNotEmpty()) touch(sessionId)
            RemovedExercise(sessionId, exerciseId, position, sets)
        }
    }

    /** Undoes a [removeExercise]: back in its place, with its sets. Sets logged since then follow them. */
    suspend fun restoreExercise(removed: RemovedExercise) = withContext(database.io) {
        val sessionId = removed.sessionId
        db.transaction {
            if (db.workoutSessionQueries.selectById(sessionId).executeAsOneOrNull() == null) return@transaction
            if (removed.position != null) {
                setPosition(sessionId, removed.exerciseId, removed.position)
            } else {
                // It had no row of its own (a workout from another device): the routine places it again.
                db.workoutSessionQueries.deleteSessionExercise(sessionId, removed.exerciseId)
            }
            if (removed.sets.isEmpty()) return@transaction
            db.workoutSessionQueries.selectSetsForExercise(sessionId, removed.exerciseId).executeAsList()
                .forEach { db.workoutSessionQueries.renumberSet(it.set_number + removed.sets.size, it.id) }
            removed.sets.forEach { insert(it, it.set_number) }
            touch(sessionId)
        }
    }

    suspend fun logSet(sessionId: String, exerciseId: String, weightMilli: Long, reps: Int, warmup: Boolean, rir: Int? = null): String =
        withContext(database.io) {
            checkSet(weightMilli, reps, rir)
            db.transactionWithResult {
                val existing = db.workoutSessionQueries.selectSetsForExercise(sessionId, exerciseId).executeAsList()
                if (existing.size >= MAX_SETS_PER_EXERCISE) {
                    throw WorkoutLimitException("At most $MAX_SETS_PER_EXERCISE sets per exercise")
                }
                if (db.workoutSessionQueries.selectSets(sessionId).executeAsList().size >= MAX_SETS_PER_WORKOUT) {
                    throw WorkoutLimitException("At most $MAX_SETS_PER_WORKOUT sets per workout")
                }
                val id = newId()
                placeLast(sessionId, exerciseId)
                db.workoutSessionQueries.insertSet(id, sessionId, exerciseId, existing.size + 1, weightMilli, reps, warmup,
                    rir.takeUnless { warmup })
                touch(sessionId)
                id
            }
        }

    /** Replaces the set's values, [rir] included (null clears it; a warm-up has none). */
    suspend fun updateSet(setId: String, weightMilli: Long, reps: Int, warmup: Boolean, rir: Int?) = withContext(database.io) {
        checkSet(weightMilli, reps, rir)
        db.transaction {
            val set = db.workoutSessionQueries.selectSetById(setId).executeAsOneOrNull() ?: return@transaction
            db.workoutSessionQueries.updateSet(weightMilli, reps, warmup, rir.takeUnless { warmup }, setId)
            touch(set.session_id)
        }
    }

    /**
     * Removes a set and renumbers the exercise's remaining sets (1, 2, 3 ...). Returns what was
     * deleted, for [restoreSet]; null if the set was already gone.
     */
    suspend fun deleteSet(setId: String): DeletedSet? = withContext(database.io) {
        db.transactionWithResult {
            val set = db.workoutSessionQueries.selectSetById(setId).executeAsOneOrNull() ?: return@transactionWithResult null
            db.workoutSessionQueries.deleteSet(setId)
            db.workoutSessionQueries.selectSetsForExercise(set.session_id, set.exercise_id).executeAsList()
                .forEachIndexed { index, remaining ->
                    if (remaining.set_number != index + 1) db.workoutSessionQueries.renumberSet(index + 1, remaining.id)
                }
            touch(set.session_id)
            DeletedSet(set)
        }
    }

    /** Undoes a [deleteSet]: the same set under its number; the ones after it move down again. */
    suspend fun restoreSet(deleted: DeletedSet) = withContext(database.io) {
        val set = deleted.row
        db.transaction {
            if (db.workoutSessionQueries.selectById(set.session_id).executeAsOneOrNull() == null) return@transaction
            if (db.workoutSessionQueries.selectSetById(set.id).executeAsOneOrNull() != null) return@transaction
            val others = db.workoutSessionQueries.selectSetsForExercise(set.session_id, set.exercise_id).executeAsList()
            val number = set.set_number.coerceAtMost(others.size + 1)
            others.filter { it.set_number >= number }
                .forEach { db.workoutSessionQueries.renumberSet(it.set_number + 1, it.id) }
            insert(set, number)
            touch(set.session_id)
        }
    }

    private fun insert(set: Workout_set, number: Int) = db.workoutSessionQueries.insertSet(
        set.id, set.session_id, set.exercise_id, number, set.weight_grams, set.reps, set.warmup, set.rir,
    )

    /** Ends the workout. One without any sets is discarded instead: there is nothing to keep. */
    suspend fun finish(sessionId: String): Boolean = withContext(database.io) {
        val hasSets = db.workoutSessionQueries.selectSets(sessionId).executeAsList().isNotEmpty()
        if (!hasSets) {
            delete(sessionId)
            return@withContext false
        }
        db.transaction {
            val previous = db.workoutSessionQueries.selectById(sessionId).executeAsOneOrNull()?.modified_at
            val stamp = clock.nextStamp(previous)
            db.workoutSessionQueries.finish(stamp, stamp, sessionId)
            db.outboxQueries.enqueue(EntityType.SESSION.wire, sessionId, Operation.UPSERT, null, stamp)
        }
        true
    }

    /** Discards an in-progress workout or deletes a past one, here and (after sync) everywhere. */
    suspend fun delete(sessionId: String) = withContext(database.io) {
        val now = clock.nowMicros()
        db.transaction {
            db.workoutSessionQueries.deleteSessionExercises(sessionId)
            db.workoutSessionQueries.deleteSets(sessionId)
            db.workoutSessionQueries.deleteById(sessionId)
            db.outboxQueries.enqueue(EntityType.SESSION.wire, sessionId, Operation.DELETE, now, now)
        }
    }

    private fun touch(sessionId: String) {
        val previous = db.workoutSessionQueries.selectById(sessionId).executeAsOneOrNull()?.modified_at ?: return
        val stamp = clock.nextStamp(previous)
        db.workoutSessionQueries.touch(stamp, sessionId)
        db.outboxQueries.enqueue(EntityType.SESSION.wire, sessionId, Operation.UPSERT, null, stamp)
    }

    private fun checkSet(weightMilli: Long, reps: Int, rir: Int?) {
        if (weightMilli !in 0..MAX_WEIGHT_MILLI) throw WorkoutLimitException("Weight must be 0-1000 kg")
        if (reps !in 1..MAX_REPS) throw WorkoutLimitException("Reps must be 1-$MAX_REPS")
        if (rir != null && rir !in Rir.VALUES) throw WorkoutLimitException("RIR must be 0-${Rir.MAX}")
    }

    private fun Workout_set.toLoggedSet() = LoggedSet(id, set_number, weight_grams, reps, warmup, rir)

    companion object {
        /** session_exercise.position of an exercise the user took out of the workout. */
        private const val TAKEN_OUT = -1

        /** Server limits (SyncSet / SyncSession): weightKg ≤ 1000, reps 1-1000, setNumber ≤ 100, ≤ 500 sets. */
        const val MAX_WEIGHT_MILLI = 1_000_000L
        const val MAX_REPS = 1000
        const val MAX_SETS_PER_EXERCISE = 100
        const val MAX_SETS_PER_WORKOUT = 500
        private const val SUGGESTIONS_KEY = "workout.suggestions"
        private const val TALES_KEY = "workout.tales"
    }
}
