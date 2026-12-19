package com.odyssey.fitnessapp.data.sync

import com.odyssey.fitnessapp.core.instantFromEpochMicros
import com.odyssey.fitnessapp.core.kgToMilli
import com.odyssey.fitnessapp.core.milliToKg
import com.odyssey.fitnessapp.core.fromX100
import com.odyssey.fitnessapp.core.toEpochMicros
import com.odyssey.fitnessapp.core.toX100
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.core.fromE4
import com.odyssey.fitnessapp.core.toE4
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.SyncMeasurementDto
import com.odyssey.fitnessapp.data.remote.SyncMeasurementTypeDto
import com.odyssey.fitnessapp.data.remote.SyncPhotoDto
import com.odyssey.fitnessapp.db.Measurement
import com.odyssey.fitnessapp.db.Measurement_type
import com.odyssey.fitnessapp.db.Progress_photo
import kotlinx.coroutines.flow.combine
import com.odyssey.fitnessapp.data.remote.SyncBodyWeightDto
import com.odyssey.fitnessapp.data.remote.SyncDeletionDto
import com.odyssey.fitnessapp.data.remote.SyncFoodDto
import com.odyssey.fitnessapp.data.remote.SyncFoodEntryDto
import com.odyssey.fitnessapp.data.remote.SyncExerciseDto
import com.odyssey.fitnessapp.data.remote.SyncPullResponseDto
import com.odyssey.fitnessapp.data.remote.SyncPushRequestDto
import com.odyssey.fitnessapp.data.remote.SyncPushResponseDto
import com.odyssey.fitnessapp.data.remote.SyncRoutineDto
import com.odyssey.fitnessapp.data.remote.SyncRoutineExerciseDto
import com.odyssey.fitnessapp.data.remote.SyncSessionDto
import com.odyssey.fitnessapp.data.remote.SyncSetDto
import com.odyssey.fitnessapp.data.remote.SyncSplitDto
import com.odyssey.fitnessapp.data.remote.SyncTrainingProfileDto
import com.odyssey.fitnessapp.db.Body_weight
import com.odyssey.fitnessapp.db.Exercise
import com.odyssey.fitnessapp.db.Food
import com.odyssey.fitnessapp.db.Food_entry
import com.odyssey.fitnessapp.db.Nutrition_goal
import com.odyssey.fitnessapp.db.Outbox
import com.odyssey.fitnessapp.db.Split
import com.odyssey.fitnessapp.db.Training_profile
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOne
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/** A local change the server refused (invalid or not allowed); it has been dropped from the outbox. */
data class RejectedChange(val entityType: EntityType, val id: String, val message: String?)

data class SyncReport(val pushed: Int, val rejected: List<RejectedChange>)

/**
 * Offline-first sync, following the backend contract: push the outbox, then pull everything
 * changed since the stored cursor. Conflicts are last-write-wins on `modifiedAt`, on both sides:
 * a pulled entity never overwrites a newer local change that is still waiting in the outbox.
 */
class SyncEngine(
    private val database: LocalDatabase,
    private val api: FitnessApi,
) {
    private val mutex = Mutex()
    private val db get() = database.db
    private val photoFiles get() = database.photos

    /** Runs one full sync. Throws [com.odyssey.fitnessapp.data.remote.ApiException] on failure; nothing is lost. */
    suspend fun sync(): SyncReport = mutex.withLock {
        val report = push()
        pull()
        val refusedUploads = uploadPhotos()
        removeOrphanedPhotoFiles()
        report.copy(rejected = report.rejected + refusedUploads)
    }

    /** Changes only this device has: queued edits plus photos not uploaded yet. */
    fun observePendingChanges(): Flow<Long> = combine(
        db.outboxQueries.countPending().asFlow().mapToOne(database.io),
        db.progressQueries.countPendingUploads().asFlow().mapToOne(database.io),
    ) { changes, uploads -> changes + uploads }

    suspend fun pendingChanges(): Long = withContext(database.io) {
        db.outboxQueries.countPending().executeAsOne() + db.progressQueries.countPendingUploads().executeAsOne()
    }

    // ------------------------------------------------------------------ push

    private suspend fun push(): SyncReport {
        val entries = withContext(database.io) { db.outboxQueries.selectAll().executeAsList() }
        val rejected = mutableListOf<RejectedChange>()
        var pushed = 0
        for (batch in entries.chunked(PUSH_BATCH_SIZE)) {
            val payload = withContext(database.io) { buildPayload(batch) }
            if (payload.isEmpty()) continue
            val response = api.push(payload.request)
            withContext(database.io) { db.transaction { applyPushResults(response, payload, rejected) } }
            pushed += payload.sent.size
        }
        return SyncReport(pushed, rejected)
    }

    /** What was sent for one outbox entry; the entry is only cleared if it still matches afterwards. */
    private data class Sent(val operation: String, val stamp: Long)

    private class Payload(val request: SyncPushRequestDto, val sent: Map<Pair<EntityType, String>, Sent>) {
        fun isEmpty() = sent.isEmpty()
    }

    private fun buildPayload(batch: List<Outbox>): Payload {
        val exercises = mutableListOf<SyncExerciseDto>()
        val routines = mutableListOf<SyncRoutineDto>()
        val sessions = mutableListOf<SyncSessionDto>()
        val foods = mutableListOf<SyncFoodDto>()
        val foodEntries = mutableListOf<SyncFoodEntryDto>()
        val bodyWeights = mutableListOf<SyncBodyWeightDto>()
        val measurementTypes = mutableListOf<SyncMeasurementTypeDto>()
        val measurements = mutableListOf<SyncMeasurementDto>()
        val photos = mutableListOf<SyncPhotoDto>()
        val trainingProfiles = mutableListOf<SyncTrainingProfileDto>()
        val splits = mutableListOf<SyncSplitDto>()
        val deletions = mutableListOf<SyncDeletionDto>()
        val sent = mutableMapOf<Pair<EntityType, String>, Sent>()

        for (entry in batch) {
            val type = EntityType.fromWire(entry.entity_type)
            if (type == null) {
                db.outboxQueries.remove(entry.entity_type, entry.entity_id)
                continue
            }
            if (entry.operation == Operation.DELETE) {
                val deletedAt = entry.deleted_at ?: entry.queued_at
                deletions += SyncDeletionDto(type.wire, entry.entity_id, instantFromEpochMicros(deletedAt))
                sent[type to entry.entity_id] = Sent(Operation.DELETE, deletedAt)
                continue
            }
            val modifiedAt = when (type) {
                EntityType.EXERCISE -> exerciseSnapshot(entry.entity_id)?.also { exercises += it }?.modifiedAt
                EntityType.ROUTINE -> routineSnapshot(entry.entity_id)?.also { routines += it }?.modifiedAt
                EntityType.SESSION -> sessionSnapshot(entry.entity_id)?.also { sessions += it }?.modifiedAt
                EntityType.FOOD -> foodSnapshot(entry.entity_id)?.also { foods += it }?.modifiedAt
                EntityType.FOOD_ENTRY -> foodEntrySnapshot(entry.entity_id)?.also { foodEntries += it }?.modifiedAt
                EntityType.BODY_WEIGHT -> bodyWeightSnapshot(entry.entity_id)?.also { bodyWeights += it }?.modifiedAt
                EntityType.MEASUREMENT_TYPE -> measurementTypeSnapshot(entry.entity_id)?.also { measurementTypes += it }?.modifiedAt
                EntityType.MEASUREMENT -> measurementSnapshot(entry.entity_id)?.also { measurements += it }?.modifiedAt
                EntityType.PHOTO -> photoSnapshot(entry.entity_id)?.also { photos += it }?.modifiedAt
                EntityType.TRAINING_PROFILE -> trainingProfileSnapshot(entry.entity_id)?.also { trainingProfiles += it }?.modifiedAt
                EntityType.SPLIT -> splitSnapshot(entry.entity_id)?.also { splits += it }?.modifiedAt
            }
            if (modifiedAt == null) {
                // Nothing to send any more (e.g. a predefined exercise, or data wiped meanwhile).
                db.outboxQueries.remove(entry.entity_type, entry.entity_id)
            } else {
                sent[type to entry.entity_id] = Sent(Operation.UPSERT, modifiedAt.toEpochMicros())
            }
        }
        return Payload(SyncPushRequestDto(exercises, routines, sessions, foods, foodEntries, bodyWeights, measurementTypes,
                measurements, photos, deletions, trainingProfiles, splits), sent)
    }

    private fun applyPushResults(response: SyncPushResponseDto, payload: Payload, rejected: MutableList<RejectedChange>) {
        for (result in response.results) {
            val type = EntityType.fromWire(result.entityType) ?: continue
            val id = result.id ?: continue
            val sent = payload.sent[type to id] ?: continue
            val entry = db.outboxQueries.selectOne(type.wire, id).executeAsOneOrNull() ?: continue

            // APPLIED, STALE and REJECTED all end this change's life in the outbox — STALE because the
            // server's newer version arrives with the pull, REJECTED because resending can't succeed.
            // But if the entity changed again while the push was in flight, that newer change stays queued.
            val unchanged = entry.operation == sent.operation &&
                (if (sent.operation == Operation.DELETE) entry.deleted_at == sent.stamp else localModifiedAt(type, id) == sent.stamp)
            if (unchanged) db.outboxQueries.remove(type.wire, id)

            if (result.status == STATUS_REJECTED) rejected += RejectedChange(type, id, result.message)
        }
    }

    private fun exerciseSnapshot(id: String): SyncExerciseDto? =
        db.exerciseQueries.selectById(id).executeAsOneOrNull()
            ?.takeIf { it.custom }
            ?.let { SyncExerciseDto(it.id, it.name, it.muscle_group_id, true, instantFromEpochMicros(it.modified_at)) }

    private fun routineSnapshot(id: String): SyncRoutineDto? {
        val routine = db.routineQueries.selectById(id).executeAsOneOrNull() ?: return null
        val exercises = db.routineQueries.selectExercises(id).executeAsList().map {
            SyncRoutineExerciseDto(it.id, it.exercise_id, it.order_index, it.target_sets, it.target_reps,
                it.rest_seconds, it.superset_group, it.target_reps_min)
        }
        return SyncRoutineDto(routine.id, routine.name, instantFromEpochMicros(routine.modified_at), exercises)
    }

    private fun sessionSnapshot(id: String): SyncSessionDto? {
        val session = db.workoutSessionQueries.selectById(id).executeAsOneOrNull() ?: return null
        val sets = db.workoutSessionQueries.selectSets(id).executeAsList().map {
            SyncSetDto(it.id, it.exercise_id, it.set_number, milliToKg(it.weight_grams), it.reps, it.warmup, it.rir)
        }
        return SyncSessionDto(
            id = session.id,
            routineId = session.routine_id,
            startedAt = instantFromEpochMicros(session.started_at),
            endedAt = session.ended_at?.let(::instantFromEpochMicros),
            modifiedAt = instantFromEpochMicros(session.modified_at),
            sets = sets,
        )
    }

    private fun foodSnapshot(id: String): SyncFoodDto? =
        db.foodQueries.selectById(id).executeAsOneOrNull()
            ?.takeIf { it.custom }
            ?.let {
                SyncFoodDto(it.id, it.name, it.brand, fromX100(it.kcal_x100), fromX100(it.protein_x100),
                    fromX100(it.carbs_x100), fromX100(it.fat_x100), it.serving_grams_x100?.let(::fromX100),
                    it.serving_label, instantFromEpochMicros(it.modified_at))
            }

    private fun foodEntrySnapshot(id: String): SyncFoodEntryDto? =
        db.foodLogQueries.selectById(id).executeAsOneOrNull()?.let {
            SyncFoodEntryDto(it.id, it.logged_on, it.meal, it.food_id, it.food_name, it.food_brand,
                fromX100(it.quantity_grams_x100), fromX100(it.kcal_x100), fromX100(it.protein_x100),
                fromX100(it.carbs_x100), fromX100(it.fat_x100), instantFromEpochMicros(it.modified_at))
        }

    private fun bodyWeightSnapshot(id: String): SyncBodyWeightDto? =
        db.bodyWeightQueries.selectById(id).executeAsOneOrNull()?.let {
            SyncBodyWeightDto(it.id, it.measured_on, milliToKg(it.weight_grams), instantFromEpochMicros(it.modified_at))
        }

    private fun measurementTypeSnapshot(id: String): SyncMeasurementTypeDto? =
        db.progressQueries.selectTypeById(id).executeAsOneOrNull()
            ?.takeIf { it.custom }
            ?.let { SyncMeasurementTypeDto(it.id, it.name, it.unit, true, instantFromEpochMicros(it.modified_at)) }

    private fun measurementSnapshot(id: String): SyncMeasurementDto? =
        db.progressQueries.selectMeasurementById(id).executeAsOneOrNull()?.let {
            SyncMeasurementDto(it.id, it.type_id, it.measured_on, fromE4(it.value_e4), instantFromEpochMicros(it.modified_at))
        }

    private fun photoSnapshot(id: String): SyncPhotoDto? =
        db.progressQueries.selectPhotoById(id).executeAsOneOrNull()?.let {
            SyncPhotoDto(it.id, it.taken_on, it.pose, instantFromEpochMicros(it.modified_at))
        }

    private fun trainingProfileSnapshot(id: String): SyncTrainingProfileDto? =
        db.trainingProfileQueries.selectById(id).executeAsOneOrNull()?.let {
            SyncTrainingProfileDto(it.id, it.focus, it.experience, it.days_per_week, it.session_minutes, it.gym_type,
                it.equipment, it.priority_muscles, it.guided, it.sex, it.birth_date, it.height_cm,
                instantFromEpochMicros(it.modified_at))
        }

    private fun splitSnapshot(id: String): SyncSplitDto? =
        db.splitQueries.selectById(id).executeAsOneOrNull()?.let {
            SyncSplitDto(it.id, it.name, it.template_key, it.routine_ids, it.activated_at?.let(::instantFromEpochMicros),
                instantFromEpochMicros(it.modified_at))
        }

    private fun localModifiedAt(type: EntityType, id: String): Long? = when (type) {
        EntityType.EXERCISE -> db.exerciseQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.ROUTINE -> db.routineQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.SESSION -> db.workoutSessionQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.FOOD -> db.foodQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.FOOD_ENTRY -> db.foodLogQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.BODY_WEIGHT -> db.bodyWeightQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.MEASUREMENT_TYPE -> db.progressQueries.selectTypeById(id).executeAsOneOrNull()?.modified_at
        EntityType.MEASUREMENT -> db.progressQueries.selectMeasurementById(id).executeAsOneOrNull()?.modified_at
        EntityType.PHOTO -> db.progressQueries.selectPhotoById(id).executeAsOneOrNull()?.modified_at
        EntityType.TRAINING_PROFILE -> db.trainingProfileQueries.selectById(id).executeAsOneOrNull()?.modified_at
        EntityType.SPLIT -> db.splitQueries.selectById(id).executeAsOneOrNull()?.modified_at
    }

    // ------------------------------------------------------------------ photo content

    /**
     * Uploads pictures taken on this device, once their metadata is on the server. A refused
     * upload (metadata rejected, different picture already there, not a JPEG, too large) can't
     * succeed later, so it stops being retried; network and server errors are retried next sync.
     */
    private suspend fun uploadPhotos(): List<RejectedChange> {
        val pending = withContext(database.io) {
            db.progressQueries.selectPendingUploads().executeAsList()
                .filter { db.outboxQueries.selectOne(EntityType.PHOTO.wire, it.id).executeAsOneOrNull() == null }
        }
        val refused = mutableListOf<RejectedChange>()
        for (photo in pending) {
            val bytes = withContext(database.io) { photoFiles.readOriginal(photo.id) }
            if (bytes == null) {
                withContext(database.io) { db.progressQueries.dropPendingUpload(photo.id) }
                continue
            }
            val refusal = try {
                api.uploadPhoto(photo.id, bytes)
                null
            } catch (e: ApiException.Validation) {
                "Not accepted"
            } catch (e: ApiException.Server) {
                if (e.status in 400..499) "Refused (${e.status})" else throw e
            }
            withContext(database.io) {
                if (refusal == null) {
                    db.progressQueries.markUploaded(photo.id)
                } else {
                    db.progressQueries.dropPendingUpload(photo.id)
                    refused += RejectedChange(EntityType.PHOTO, photo.id, refusal)
                }
            }
        }
        return refused
    }

    private suspend fun removeOrphanedPhotoFiles() = photoFiles.lock.withLock {
        withContext(database.io) {
            photoFiles.retainOnly(db.progressQueries.selectPhotoIds().executeAsList().toSet())
        }
    }

    // ------------------------------------------------------------------ pull

    private suspend fun pull() {
        val since = withContext(database.io) {
            db.localStateQueries.selectValue(CURSOR_KEY).executeAsOneOrNull()?.let(Instant::parse)
        }
        val response = api.pull(since)
        withContext(database.io) { db.transaction { applyPull(response) } }
    }

    private fun applyPull(response: SyncPullResponseDto) {
        val profile = db.localStateQueries.selectProfile().executeAsOneOrNull()
        check(profile == null || profile.id == response.user.id) {
            "Pulled data belongs to another account; local data must be wiped first"
        }

        db.muscleGroupQueries.deleteAll()
        response.muscleGroups.forEach { db.muscleGroupQueries.insert(it.id, it.name) }

        for (e in response.exercises) {
            val modifiedAt = e.modifiedAt.toEpochMicros()
            if (acceptRemote(EntityType.EXERCISE, e.id, modifiedAt)) {
                val c = e.content
                db.exerciseQueries.upsertFromServer(
                    Exercise(
                        id = e.id,
                        name = e.name,
                        muscle_group_id = e.muscleGroupId,
                        custom = e.custom,
                        modified_at = modifiedAt,
                        equipment = c?.equipment,
                        level = c?.level,
                        category = c?.category,
                        mechanic = c?.mechanic,
                        force = c?.force,
                        primary_muscles = c?.primaryMuscles.orEmpty(),
                        secondary_muscles = c?.secondaryMuscles.orEmpty(),
                        instructions = c?.instructions.orEmpty(),
                        media_frames = c?.mediaFrames.orEmpty(),
                        media_thumbnail = c?.mediaThumbnail,
                    ),
                )
            }
        }
        for (r in response.routines) {
            val modifiedAt = r.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.ROUTINE, r.id, modifiedAt)) continue
            db.routineQueries.upsert(r.id, r.name, modifiedAt)
            db.routineQueries.deleteExercises(r.id)
            r.exercises.forEach {
                db.routineQueries.insertExercise(it.id, r.id, it.exerciseId, it.orderIndex, it.targetSets,
                    it.targetReps, it.targetRepsMin, it.restSeconds, it.supersetGroup)
            }
        }
        for (s in response.sessions) {
            val modifiedAt = s.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.SESSION, s.id, modifiedAt)) continue
            db.workoutSessionQueries.upsert(s.id, s.routineId, s.startedAt.toEpochMicros(),
                s.endedAt?.toEpochMicros(), modifiedAt)
            db.workoutSessionQueries.deleteSets(s.id)
            s.sets.forEach {
                db.workoutSessionQueries.insertSet(it.id, s.id, it.exerciseId, it.setNumber, kgToMilli(it.weightKg),
                    it.reps, it.warmup, it.rir)
            }
        }

        db.personalRecordQueries.deleteAll()
        response.personalRecords.forEach {
            db.personalRecordQueries.insert(it.exerciseId, it.recordType, kgToMilli(it.valueKg),
                it.achievedAt.toEpochMicros(), it.workoutSetId)
        }

        for (f in response.foods) {
            val modifiedAt = f.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.FOOD, f.id, modifiedAt)) continue
            db.foodQueries.upsert(
                Food(f.id, true, null, f.name, f.brand, toX100(f.kcalPer100g), toX100(f.proteinPer100g),
                    toX100(f.carbsPer100g), toX100(f.fatPer100g), f.servingGrams?.let(::toX100), f.servingLabel, modifiedAt)
            )
        }
        for (e in response.foodEntries) {
            val modifiedAt = e.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.FOOD_ENTRY, e.id, modifiedAt)) continue
            db.foodLogQueries.upsert(
                Food_entry(e.id, e.loggedOn, e.meal, e.foodId, e.foodName, e.foodBrand, toX100(e.quantityGrams),
                    toX100(e.kcalPer100g), toX100(e.proteinPer100g), toX100(e.carbsPer100g), toX100(e.fatPer100g),
                    modifiedAt)
            )
        }
        for (w in response.bodyWeights) {
            val modifiedAt = w.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.BODY_WEIGHT, w.id, modifiedAt)) continue
            db.bodyWeightQueries.upsert(Body_weight(w.id, w.measuredOn, kgToMilli(w.weightKg), modifiedAt))
        }
        for (t in response.measurementTypes) {
            val modifiedAt = t.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.MEASUREMENT_TYPE, t.id, modifiedAt)) continue
            db.progressQueries.upsertType(Measurement_type(t.id, t.name, t.unit, t.custom, modifiedAt))
        }
        for (m in response.measurements) {
            val modifiedAt = m.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.MEASUREMENT, m.id, modifiedAt)) continue
            db.progressQueries.upsertMeasurement(Measurement(m.id, m.typeId, m.measuredOn, toE4(m.value), modifiedAt))
        }
        for (p in response.photos) {
            val modifiedAt = p.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.PHOTO, p.id, modifiedAt)) continue
            // The picture never changes: once known to be on the server, it stays there.
            val local = db.progressQueries.selectPhotoById(p.id).executeAsOneOrNull()
            db.progressQueries.upsertPhoto(
                Progress_photo(p.id, p.takenOn, p.pose, p.hasContent || local?.has_content == true,
                    local?.upload_pending == true && !p.hasContent, modifiedAt)
            )
        }
        db.foodLogQueries.deleteAllGoals()
        response.nutritionGoals.forEach {
            db.foodLogQueries.insertGoal(Nutrition_goal(it.effectiveFrom, it.kcal, it.proteinG, it.carbsG, it.fatG))
        }

        for (s in response.splits) {
            val modifiedAt = s.modifiedAt.toEpochMicros()
            if (!acceptRemote(EntityType.SPLIT, s.id, modifiedAt)) continue
            db.splitQueries.upsert(Split(s.id, s.name, s.templateKey, s.routineIds, s.activatedAt?.toEpochMicros(), modifiedAt))
        }
        response.trainingProfile?.let { p ->
            val modifiedAt = p.modifiedAt.toEpochMicros()
            if (acceptRemote(EntityType.TRAINING_PROFILE, p.id, modifiedAt)) {
                db.trainingProfileQueries.upsert(
                    Training_profile(p.id, p.focus, p.experience, p.daysPerWeek, p.sessionMinutes, p.gymType, p.equipment,
                        p.priorityMuscles, p.guided, p.sex, p.birthDate, p.heightCm, modifiedAt)
                )
            }
        }

        for (d in response.deletions) {
            val type = EntityType.fromWire(d.entityType) ?: continue
            if (acceptRemote(type, d.id, d.deletedAt.toEpochMicros())) deleteLocally(type, d.id)
        }

        db.localStateQueries.upsertProfile(response.user.id, response.user.email, response.user.weightUnit)
        db.localStateQueries.putValue(CURSOR_KEY, response.cursor.toString())
    }

    /**
     * Whether a pulled change (edit or deletion stamped [remoteStamp]) may overwrite local state.
     * A newer local change still in the outbox wins and will be pushed; an older one has already
     * lost on the server, so it is dropped together with its outbox entry.
     */
    private fun acceptRemote(type: EntityType, id: String, remoteStamp: Long): Boolean {
        val pending = db.outboxQueries.selectOne(type.wire, id).executeAsOneOrNull() ?: return true
        val localStamp = if (pending.operation == Operation.DELETE) pending.deleted_at else localModifiedAt(type, id)
        if (localStamp != null && localStamp > remoteStamp) return false
        db.outboxQueries.remove(type.wire, id)
        return true
    }

    private fun deleteLocally(type: EntityType, id: String) {
        when (type) {
            EntityType.SESSION -> {
                db.workoutSessionQueries.deleteSessionExercises(id)
                db.workoutSessionQueries.deleteSets(id)
                db.workoutSessionQueries.deleteById(id)
            }
            EntityType.ROUTINE -> {
                db.routineQueries.deleteExercises(id)
                db.routineQueries.deleteById(id)
                db.workoutSessionQueries.detachRoutine(id)
            }
            EntityType.EXERCISE -> db.exerciseQueries.deleteById(id)
            // Entries keep their copy of the values; only the link goes, as on the server.
            EntityType.FOOD -> {
                db.foodQueries.deleteById(id)
                db.foodLogQueries.unlinkFood(id)
            }
            EntityType.FOOD_ENTRY -> db.foodLogQueries.deleteById(id)
            EntityType.BODY_WEIGHT -> db.bodyWeightQueries.deleteById(id)
            // Its values go too, as on the server (cascade); so do their unsent local changes.
            EntityType.MEASUREMENT_TYPE -> {
                db.progressQueries.selectMeasurementIdsOfType(id).executeAsList()
                    .forEach { db.outboxQueries.remove(EntityType.MEASUREMENT.wire, it) }
                db.progressQueries.deleteMeasurementsOfType(id)
                db.progressQueries.deleteTypeById(id)
            }
            EntityType.MEASUREMENT -> db.progressQueries.deleteMeasurementById(id)
            // Its files are removed after the pull (removeOrphanedPhotoFiles).
            EntityType.PHOTO -> db.progressQueries.deletePhotoById(id)
            // Never deleted on its own (the server refuses it): it goes with the account's data.
            EntityType.TRAINING_PROFILE -> Unit
            EntityType.SPLIT -> db.splitQueries.deleteById(id)
        }
    }

    internal companion object {
        /** Stored with the first successful pull. */
        const val CURSOR_KEY = "pull_cursor"
        private const val STATUS_REJECTED = "REJECTED"

        /** Well under the server's 500-items-per-list limit, and keeps each request small on mobile data. */
        private const val PUSH_BATCH_SIZE = 100
    }
}
