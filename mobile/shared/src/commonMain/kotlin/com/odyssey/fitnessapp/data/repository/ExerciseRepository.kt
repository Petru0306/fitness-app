package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.odyssey.fitnessapp.core.instantFromEpochMicros
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

data class LibraryExercise(val id: String, val name: String, val custom: Boolean)

data class MuscleGroupSection(val muscleGroupId: String, val muscleGroupName: String, val exercises: List<LibraryExercise>)

data class MuscleGroup(val id: String, val name: String)

enum class RecordType(val wire: String) {
    MAX_WEIGHT("max_weight"),
    ESTIMATED_1RM("estimated_1rm"),
    MAX_SET_VOLUME("max_set_volume"),
}

/** A server-computed record. [valueMilli]: kg x 1000 (for volume: kg x reps x 1000). */
data class PersonalRecord(val type: RecordType, val valueMilli: Long, val achievedAt: Instant)

data class ExerciseDetail(
    val id: String,
    val name: String,
    val muscleGroupName: String?,
    val custom: Boolean,
    val records: List<PersonalRecord>,
)

class ExerciseRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    /** The exercise library grouped by muscle group, updated live as local data changes. */
    fun observeLibrary(): Flow<List<MuscleGroupSection>> =
        db.exerciseQueries.selectLibrary().asFlow().mapToList(database.io).map { rows ->
            rows.groupBy { it.muscle_group_id to it.muscle_group_name }
                .map { (group, exercises) ->
                    MuscleGroupSection(group.first, group.second, exercises.map { LibraryExercise(it.id, it.name, it.custom) })
                }
        }

    fun observeMuscleGroups(): Flow<List<MuscleGroup>> =
        db.muscleGroupQueries.selectAll().asFlow().mapToList(database.io).map { rows ->
            rows.map { MuscleGroup(it.id, it.name) }
        }

    fun observeDetail(exerciseId: String): Flow<ExerciseDetail?> = combine(
        db.exerciseQueries.selectWithGroup(exerciseId).asFlow().mapToOneOrNull(database.io),
        db.personalRecordQueries.selectForExercise(exerciseId).asFlow().mapToList(database.io),
    ) { exercise, records ->
        exercise?.let {
            ExerciseDetail(
                id = it.id,
                name = it.name,
                muscleGroupName = it.muscle_group_name,
                custom = it.custom,
                records = records.mapNotNull { r ->
                    RecordType.entries.firstOrNull { type -> type.wire == r.record_type }
                        ?.let { type -> PersonalRecord(type, r.value_milli, instantFromEpochMicros(r.achieved_at)) }
                }.sortedBy { r -> r.type.ordinal },
            )
        }
    }

    suspend fun name(exerciseId: String): String? = withContext(database.io) {
        db.exerciseQueries.selectById(exerciseId).executeAsOneOrNull()?.name
    }

    /** Works offline: the exercise exists locally at once and is queued for the next push. */
    suspend fun createCustomExercise(name: String, muscleGroupId: String): String = withContext(database.io) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 255) { "Exercise name must be 1-255 characters" }
        val id = newId()
        val now = clock.nowMicros()
        db.transaction {
            db.exerciseQueries.upsert(id, trimmed, muscleGroupId, true, now)
            db.outboxQueries.enqueue(EntityType.EXERCISE.wire, id, Operation.UPSERT, null, now)
        }
        id
    }
}
