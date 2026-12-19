package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.domain.RoutineRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** [totalSets]: the routine's planned sets, all exercises together. */
data class RoutineSummary(val id: String, val name: String, val exerciseNames: List<String>, val totalSets: Int = 0)

data class RoutineExerciseDraft(
    /** Stable across edits, so the server updates the row in place (sync matches children by id). */
    val id: String = newId(),
    val exerciseId: String,
    val exerciseName: String,
    val targetSets: Int = 3,
    /** Top of the rep range (or the single target). */
    val targetReps: Int = 10,
    /** Bottom of the rep range; null = single target. */
    val targetRepsMin: Int? = null,
    /** Null = automatic rest. */
    val restSeconds: Int? = null,
    /** Performed back-to-back with the next exercise (superset), resting only after the last one. */
    val linkedToNext: Boolean = false,
)

data class RoutineDraft(val id: String?, val name: String, val exercises: List<RoutineExerciseDraft>)

/** Why a routine cannot be saved; the editor shows it next to the offending input. */
sealed interface RoutineProblem {
    data object NameMissing : RoutineProblem
    data object NameTooLong : RoutineProblem
    data object NoExercises : RoutineProblem
    data object TooManyExercises : RoutineProblem
    data class InvalidTarget(val index: Int) : RoutineProblem
}

class RoutineValidationException(val problem: RoutineProblem) : IllegalArgumentException(problem.toString())

class RoutineRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    fun observeRoutines(): Flow<List<RoutineSummary>> = combine(
        db.routineQueries.selectAll().asFlow().mapToList(database.io),
        db.routineQueries.selectAllExerciseNames().asFlow().mapToList(database.io),
    ) { routines, names ->
        val byRoutine = names.groupBy { it.routine_id }
        routines.map { r ->
            val rows = byRoutine[r.id].orEmpty()
            RoutineSummary(r.id, r.name, rows.map { it.exercise_name }, rows.sumOf { it.target_sets })
        }
    }

    suspend fun load(id: String): RoutineDraft? = withContext(database.io) {
        val routine = db.routineQueries.selectById(id).executeAsOneOrNull() ?: return@withContext null
        val rows = db.routineQueries.selectExercisesWithNames(id).executeAsList()
        val linked = RoutineRules.linkedToNext(rows.map { it.superset_group })
        RoutineDraft(
            id = routine.id,
            name = routine.name,
            exercises = rows.mapIndexed { i, row ->
                RoutineExerciseDraft(row.id, row.exercise_id, row.exercise_name, row.target_sets, row.target_reps,
                    row.target_reps_min, row.rest_seconds, linked[i])
            },
        )
    }

    fun validate(draft: RoutineDraft): RoutineProblem? {
        val name = draft.name.trim()
        return when {
            name.isEmpty() -> RoutineProblem.NameMissing
            name.length > RoutineRules.MAX_NAME_LENGTH -> RoutineProblem.NameTooLong
            draft.exercises.isEmpty() -> RoutineProblem.NoExercises
            draft.exercises.size > RoutineRules.MAX_EXERCISES -> RoutineProblem.TooManyExercises
            else -> draft.exercises.indexOfFirst {
                it.targetSets !in 1..RoutineRules.MAX_TARGET_SETS ||
                    it.targetReps !in 1..RoutineRules.MAX_TARGET_REPS ||
                    (it.targetRepsMin != null && it.targetRepsMin !in 1..it.targetReps) ||
                    (it.restSeconds != null && it.restSeconds !in 0..RoutineRules.MAX_REST_SECONDS)
            }.takeIf { it >= 0 }?.let { RoutineProblem.InvalidTarget(it) }
        }
    }

    /** Creates or replaces the routine locally and queues it for sync. Returns its id. */
    suspend fun save(draft: RoutineDraft): String = withContext(database.io) {
        db.transactionWithResult { saveInTransaction(draft) }
    }

    /** [save], as part of a larger change; call on the database's dispatcher. */
    internal fun saveInTransaction(draft: RoutineDraft): String {
        validate(draft)?.let { throw RoutineValidationException(it) }
        val id = draft.id ?: newId()
        val groups = RoutineRules.supersetGroups(draft.exercises.map { it.linkedToNext })
        db.transaction {
            val previous = db.routineQueries.selectById(id).executeAsOneOrNull()?.modified_at
            val stamp = clock.nextStamp(previous)
            db.routineQueries.upsert(id, draft.name.trim(), stamp)
            db.routineQueries.deleteExercises(id)
            draft.exercises.forEachIndexed { index, e ->
                // A range whose ends meet is a single target.
                val repsMin = e.targetRepsMin?.takeIf { it != e.targetReps }
                db.routineQueries.insertExercise(e.id, id, e.exerciseId, index, e.targetSets, e.targetReps, repsMin,
                    e.restSeconds, groups[index])
            }
            db.outboxQueries.enqueue(EntityType.ROUTINE.wire, id, Operation.UPSERT, null, stamp)
        }
        return id
    }

    /** Past workouts keep their sets; they just no longer point at the routine (as on the server). */
    suspend fun delete(id: String) = withContext(database.io) { deleteInTransaction(id) }

    /** [delete], as part of a larger change. Splits that had it as a day simply skip it. */
    internal fun deleteInTransaction(id: String) {
        val now = clock.nowMicros()
        db.transaction {
            db.routineQueries.deleteExercises(id)
            db.routineQueries.deleteById(id)
            db.workoutSessionQueries.detachRoutine(id)
            db.outboxQueries.enqueue(EntityType.ROUTINE.wire, id, Operation.DELETE, now, now)
        }
    }
}
