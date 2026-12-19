package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Split as SplitRow
import com.odyssey.fitnessapp.domain.PlanExercise
import com.odyssey.fitnessapp.domain.PlannedSplit
import com.odyssey.fitnessapp.domain.RoutineRules
import com.odyssey.fitnessapp.domain.SplitPlanner
import com.odyssey.fitnessapp.domain.SplitTemplate
import com.odyssey.fitnessapp.domain.TrainingProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** One of the user's splits, with the routines that still exist, in order. */
data class Split(val id: String, val name: String, val templateKey: String?, val active: Boolean, val days: List<RoutineSummary>)

/**
 * The user's splits: ordered rotations of their own routines. A ready-made one is copied whole
 * (its days become ordinary routines), so it can be edited freely and the original stays as it was.
 */
class SplitRepository(
    private val database: LocalDatabase,
    private val routines: RoutineRepository,
    private val trainingProfiles: TrainingProfileRepository,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    /** The active one first, then by name. */
    fun observeSplits(): Flow<List<Split>> = combine(
        db.splitQueries.selectAll().asFlow().mapToList(database.io),
        routines.observeRoutines(),
    ) { rows, all ->
        val byId = all.associateBy { it.id }
        val activeId = activeOf(rows)?.id
        rows.map { row -> Split(row.id, row.name, row.template_key, row.id == activeId, row.routine_ids.mapNotNull(byId::get)) }
            .sortedByDescending { it.active }
    }

    private val library: Flow<Map<String, PlanExercise>> =
        db.exerciseQueries.selectForPlanning().asFlow().mapToList(database.io).distinctUntilChanged().map { rows ->
            rows.associate { it.name to PlanExercise(it.id, it.name, it.equipment, it.category, it.primary_muscles, it.secondary_muscles) }
        }

    /** The split proposed for the user's answers; null without answers, or if they build their own plan. */
    fun observeRecommended(): Flow<PlannedSplit?> = combine(library, trainingProfiles.observe()) { exercises, profile ->
        profile?.takeIf { it.guided != false }?.let { SplitPlanner.recommend(exercises, it) }
    }.flowOn(database.io)

    /** Any ready-made split, fitted to the user's answers. */
    fun observePlan(template: SplitTemplate): Flow<PlannedSplit> = combine(library, trainingProfiles.observe()) { exercises, profile ->
        SplitPlanner.plan(template, exercises, profile ?: TrainingProfile())
    }.flowOn(database.io)

    /** Copies the plan into the user's routines and makes it the active split. Returns its id. */
    suspend fun adopt(plan: PlannedSplit, name: String): String = withContext(database.io) {
        require(plan.days.isNotEmpty()) { "Nothing to train in this split" }
        val id = newId()
        db.transaction {
            val days = plan.days.map { day ->
                routines.saveInTransaction(
                    RoutineDraft(null, day.name, day.exercises.map {
                        RoutineExerciseDraft(exerciseId = it.exercise.id, exerciseName = it.exercise.name, targetSets = it.sets,
                            targetReps = it.repsMax, targetRepsMin = it.repsMin)
                    })
                )
            }
            put(SplitRow(id, name, plan.template.key, days, clock.nowMicros(), 0), previous = null)
        }
        id
    }

    /** An empty split of the user's own; not active until chosen. */
    suspend fun create(name: String): String = withContext(database.io) {
        val id = newId()
        db.transaction { put(SplitRow(id, checkedName(name), null, emptyList(), null, 0), previous = null) }
        id
    }

    suspend fun rename(id: String, name: String) = checkedName(name).let { checked -> edit(id) { it.copy(name = checked) } }

    suspend fun activate(id: String) = withContext(database.io) {
        db.transaction {
            // Past every other activation, so this one wins even if the clock went back meanwhile.
            val latest = db.splitQueries.selectAll().executeAsList().mapNotNull { it.activated_at }.maxOrNull()
            editInTransaction(id) { it.copy(activated_at = clock.nextStamp(latest)) }
        }
    }

    /** No split is active afterwards: an older activation must not come back in its place. */
    suspend fun deactivate() = withContext(database.io) {
        db.transaction {
            db.splitQueries.selectAll().executeAsList().filter { it.activated_at != null }
                .forEach { row -> editInTransaction(row.id) { it.copy(activated_at = null) } }
        }
    }

    /** Adds existing routines at the end; those already in it, or past [MAX_DAYS], are ignored. */
    suspend fun addDays(id: String, routineIds: List<String>) =
        edit(id) { it.copy(routine_ids = (existing(it.routine_ids) + routineIds).distinct().take(MAX_DAYS)) }

    suspend fun removeDay(id: String, routineId: String) = edit(id) { it.copy(routine_ids = it.routine_ids - routineId) }

    /** Moves a day by [by] places; past either end it stays. */
    suspend fun moveDay(id: String, routineId: String, by: Int) = edit(id) { row ->
        val days = existing(row.routine_ids).toMutableList()
        val from = days.indexOf(routineId)
        val to = from + by
        if (from < 0 || to !in days.indices) return@edit row
        days.add(to, days.removeAt(from))
        row.copy(routine_ids = days)
    }

    /** With [withRoutines] its days go too, except those another split also uses. Workouts done stay. */
    suspend fun delete(id: String, withRoutines: Boolean) = withContext(database.io) {
        db.transaction {
            val rows = db.splitQueries.selectAll().executeAsList()
            val row = rows.firstOrNull { it.id == id } ?: return@transaction
            if (withRoutines) {
                val shared = rows.filter { it.id != id }.flatMap { it.routine_ids }.toSet()
                existing(row.routine_ids).filter { it !in shared }.forEach(routines::deleteInTransaction)
            }
            val now = clock.nextStamp(row.modified_at)
            db.splitQueries.deleteById(id)
            db.outboxQueries.enqueue(EntityType.SPLIT.wire, id, Operation.DELETE, now, now)
        }
    }

    private suspend fun edit(id: String, change: (SplitRow) -> SplitRow) = withContext(database.io) {
        db.transaction { editInTransaction(id, change) }
    }

    private fun editInTransaction(id: String, change: (SplitRow) -> SplitRow) {
        val row = db.splitQueries.selectById(id).executeAsOneOrNull() ?: return
        val next = change(row)
        if (next != row) put(next, row.modified_at)
    }

    private fun put(row: SplitRow, previous: Long?) {
        val stamp = clock.nextStamp(previous)
        db.splitQueries.upsert(row.copy(modified_at = stamp))
        db.outboxQueries.enqueue(EntityType.SPLIT.wire, row.id, Operation.UPSERT, null, stamp)
    }

    private fun existing(ids: List<String>) = ids.filter { db.routineQueries.selectById(it).executeAsOneOrNull() != null }

    private fun checkedName(name: String): String =
        name.trim().also { require(it.isNotEmpty() && it.length <= RoutineRules.MAX_NAME_LENGTH) { "Split name missing or too long" } }

    private fun activeOf(rows: List<SplitRow>): SplitRow? = rows.filter { it.activated_at != null }.maxByOrNull { it.activated_at!! }

    companion object {
        /** Same limit as the server (SyncSplit). */
        const val MAX_DAYS = 14
    }
}
