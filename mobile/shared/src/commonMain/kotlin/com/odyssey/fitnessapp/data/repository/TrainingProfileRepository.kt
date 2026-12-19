package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.db.Training_profile
import com.odyssey.fitnessapp.domain.BodyArea
import com.odyssey.fitnessapp.domain.TrainingProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * The onboarding answers. They work offline and are synced like everything else (one entity per
 * account, its id is the account's). The areas to avoid stay on this phone only: health data the
 * server has no use for. Both belong to the account and are wiped with its data.
 */
class TrainingProfileRepository(
    private val database: LocalDatabase,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    fun today(): LocalDate = clock.todayIn(TimeZone.currentSystemDefault())

    /** Null until the questionnaire is first answered. */
    fun observe(): Flow<TrainingProfile?> =
        db.trainingProfileQueries.selectOne().asFlow().mapToOneOrNull(database.io).map { it?.toDomain() }

    suspend fun current(): TrainingProfile? = withContext(database.io) {
        db.trainingProfileQueries.selectOne().executeAsOneOrNull()?.toDomain()
    }

    /** Applies [change] to the stored answers (or to none yet); nothing is written if it changes nothing. */
    suspend fun update(change: (TrainingProfile) -> TrainingProfile) = withContext(database.io) {
        db.transaction {
            val account = db.localStateQueries.selectProfile().executeAsOneOrNull()?.id ?: return@transaction
            val row = db.trainingProfileQueries.selectOne().executeAsOneOrNull()
            val next = change(row?.toDomain() ?: TrainingProfile())
            if (row != null && next == row.toDomain()) return@transaction
            val stamp = clock.nextStamp(row?.modified_at)
            db.trainingProfileQueries.upsert(next.toRow(account, stamp))
            db.outboxQueries.enqueue(EntityType.TRAINING_PROFILE.wire, account, Operation.UPSERT, null, stamp)
        }
    }

    fun observeAreasToAvoid(): Flow<Set<BodyArea>> =
        db.localStateQueries.selectValue(AREAS_KEY).asFlow().mapToOneOrNull(database.io).map { stored ->
            stored.orEmpty().split(',').mapNotNullTo(mutableSetOf()) { name -> BodyArea.entries.firstOrNull { it.name == name } }
        }

    suspend fun setAreasToAvoid(areas: Set<BodyArea>) = withContext(database.io) {
        db.localStateQueries.putValue(AREAS_KEY, areas.sorted().joinToString(",") { it.name })
    }

    /** The questionnaire was finished or put off: it doesn't open by itself again on this phone. */
    suspend fun markSetupHandled() = withContext(database.io) { db.localStateQueries.putValue(SETUP_KEY, "1") }

    /**
     * Whether to open the questionnaire after sign-in. An account may already have answered it on
     * another phone, so before the first pull this waits for [awaitFirstPull]; if that fails
     * (offline), the app opens and the question comes back at the next launch. A workout in
     * progress is never interrupted.
     */
    suspend fun needsSetup(awaitFirstPull: suspend () -> Unit): Boolean {
        if (!couldNeedSetup()) return false
        if (!pulledOnce()) {
            awaitFirstPull()
            if (!pulledOnce()) return false
        }
        return couldNeedSetup()
    }

    private suspend fun couldNeedSetup(): Boolean = withContext(database.io) {
        db.localStateQueries.selectValue(SETUP_KEY).executeAsOneOrNull() == null &&
            db.trainingProfileQueries.selectOne().executeAsOneOrNull() == null &&
            db.workoutSessionQueries.selectActive().executeAsOneOrNull() == null
    }

    private suspend fun pulledOnce(): Boolean = withContext(database.io) {
        db.localStateQueries.selectValue(SyncEngine.CURSOR_KEY).executeAsOneOrNull() != null
    }

    private companion object {
        const val AREAS_KEY = "profile.areas_to_avoid"
        const val SETUP_KEY = "profile.setup_handled"
    }
}

/** A choice this version doesn't know (newer app elsewhere) reads as not answered. */
private inline fun <reified E : Enum<E>> known(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }

private fun Training_profile.toDomain() = TrainingProfile(
    focus = known(focus),
    experience = known(experience),
    daysPerWeek = days_per_week,
    sessionMinutes = session_minutes,
    gymType = known(gym_type),
    equipment = equipment.toSet(),
    priorityMuscles = priority_muscles.toSet(),
    guided = guided,
    sex = known(sex),
    birthDate = birth_date?.let(LocalDate::parse),
    heightCm = height_cm,
)

private fun TrainingProfile.toRow(id: String, modifiedAt: Long) = Training_profile(
    id = id,
    focus = focus?.name,
    experience = experience?.name,
    days_per_week = daysPerWeek,
    session_minutes = sessionMinutes,
    gym_type = gymType?.name,
    equipment = equipment.sorted(),
    priority_muscles = priorityMuscles.sorted(),
    guided = guided,
    sex = sex?.name,
    birth_date = birthDate?.toString(),
    height_cm = heightCm,
    modified_at = modifiedAt,
)
