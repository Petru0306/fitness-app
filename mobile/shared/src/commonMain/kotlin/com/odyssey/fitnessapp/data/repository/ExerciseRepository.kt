package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock

data class LibraryExercise(val id: String, val name: String, val custom: Boolean)

data class MuscleGroupSection(val muscleGroupId: String, val muscleGroupName: String, val exercises: List<LibraryExercise>)

data class MuscleGroup(val id: String, val name: String)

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
