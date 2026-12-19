package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.odyssey.fitnessapp.core.instantFromEpochMicros
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ExerciseMedia
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.domain.ExerciseProfile
import com.odyssey.fitnessapp.domain.SplitCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

/** [equipment]: English key (translated in the UI); [thumbnailUrl]: small picture, null for custom exercises. */
data class LibraryExercise(
    val id: String,
    val name: String,
    val custom: Boolean,
    val equipment: String? = null,
    val thumbnailUrl: String? = null,
    /** English keys, for search (translated there). */
    val primaryMuscles: List<String> = emptyList(),
)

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
    /** How to do it; null when there is nothing to show (custom exercises). */
    val guide: ExerciseGuide?,
    /** How it is trained: recommended sets/reps and rest (custom exercises: from the muscle group). */
    val profile: ExerciseProfile,
)

/**
 * How-to content of a library exercise. Keys (equipment, level, category, mechanic, force,
 * muscles) are English identifiers translated in the UI. [frameUrls]: start and end position,
 * shown alternately as an animation; [thumbnailUrl]: the small still picture, shown in their place
 * when they can't load (offline, before they were downloaded) but it is already in the cache.
 */
data class ExerciseGuide(
    val equipment: String?,
    val level: String?,
    val category: String?,
    val mechanic: String?,
    val force: String?,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val instructions: List<String>,
    val frameUrls: List<String>,
    val thumbnailUrl: String? = null,
)

class ExerciseRepository(
    private val database: LocalDatabase,
    private val media: ExerciseMedia,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    /** The exercise library grouped by muscle group, updated live as local data changes. */
    fun observeLibrary(): Flow<List<MuscleGroupSection>> =
        db.exerciseQueries.selectLibrary().asFlow().mapToList(database.io).map { rows ->
            rows.groupBy { it.muscle_group_id to it.muscle_group_name }
                .map { (group, exercises) ->
                    MuscleGroupSection(group.first, group.second, exercises.map {
                        LibraryExercise(it.id, it.name, it.custom, it.equipment, it.media_thumbnail?.let(media::url),
                            it.primary_muscles)
                    })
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
                guide = ExerciseGuide(
                    equipment = it.equipment,
                    level = it.level,
                    category = it.category,
                    mechanic = it.mechanic,
                    force = it.force,
                    primaryMuscles = it.primary_muscles,
                    secondaryMuscles = it.secondary_muscles,
                    instructions = it.instructions,
                    frameUrls = it.media_frames.map(media::url),
                    thumbnailUrl = it.media_thumbnail?.let(media::url),
                ).takeIf { guide -> guide.hasContent() },
                profile = ExerciseProfile(it.category, it.mechanic, it.equipment, it.primary_muscles, it.muscle_group_name,
                    held = it.name in SplitCatalog.held),
            )
        }
    }

    /** Every picture of these exercises, to download while there is a connection (before a workout). */
    suspend fun mediaUrls(exerciseIds: Collection<String>): List<String> = withContext(database.io) {
        if (exerciseIds.isEmpty()) return@withContext emptyList()
        db.exerciseQueries.selectMedia(exerciseIds).executeAsList().flatMap { row ->
            (row.media_frames + listOfNotNull(row.media_thumbnail)).map(media::url)
        }
    }

    /** Name and training profile, e.g. for the defaults of an exercise added to a routine. */
    suspend fun profile(exerciseId: String): Pair<String, ExerciseProfile>? = withContext(database.io) {
        db.exerciseQueries.selectWithGroup(exerciseId).executeAsOneOrNull()?.let {
            it.name to ExerciseProfile(it.category, it.mechanic, it.equipment, it.primary_muscles, it.muscle_group_name,
                    held = it.name in SplitCatalog.held)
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

private fun ExerciseGuide.hasContent(): Boolean =
    frameUrls.isNotEmpty() || instructions.isNotEmpty() || primaryMuscles.isNotEmpty() || equipment != null
