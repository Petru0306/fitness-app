package com.odyssey.fitnessapp.data.local

import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import com.odyssey.fitnessapp.db.Exercise
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.db.Nutrition_goal
import com.odyssey.fitnessapp.db.Routine_exercise
import com.odyssey.fitnessapp.db.Session_exercise
import com.odyssey.fitnessapp.db.User_profile
import com.odyssey.fitnessapp.db.Split
import com.odyssey.fitnessapp.db.Training_profile
import com.odyssey.fitnessapp.db.Workout_set
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the SQLDelight database and the progress photo files; every blocking query runs on [io].
 * [photoDirectory] is in the app's private storage.
 */
class LocalDatabase(driver: SqlDriver, val io: CoroutineDispatcher, photoDirectory: String) {

    val photos = PhotoFiles(photoDirectory)

    val db = FitnessDatabase(
        driver = driver,
        exerciseAdapter = Exercise.Adapter(
            primary_musclesAdapter = StringListAdapter,
            secondary_musclesAdapter = StringListAdapter,
            instructionsAdapter = StringListAdapter,
            media_framesAdapter = StringListAdapter,
        ),
        routine_exerciseAdapter = Routine_exercise.Adapter(
            order_indexAdapter = IntColumnAdapter,
            target_setsAdapter = IntColumnAdapter,
            target_repsAdapter = IntColumnAdapter,
            rest_secondsAdapter = IntColumnAdapter,
            superset_groupAdapter = IntColumnAdapter,
            target_reps_minAdapter = IntColumnAdapter,
        ),
        session_exerciseAdapter = Session_exercise.Adapter(positionAdapter = IntColumnAdapter),
        nutrition_goalAdapter = Nutrition_goal.Adapter(
            kcalAdapter = IntColumnAdapter,
            protein_gAdapter = IntColumnAdapter,
            carbs_gAdapter = IntColumnAdapter,
            fat_gAdapter = IntColumnAdapter,
        ),
        workout_setAdapter = Workout_set.Adapter(
            set_numberAdapter = IntColumnAdapter,
            repsAdapter = IntColumnAdapter,
            rirAdapter = IntColumnAdapter,
        ),
        splitAdapter = Split.Adapter(routine_idsAdapter = StringListAdapter),
        training_profileAdapter = Training_profile.Adapter(
            days_per_weekAdapter = IntColumnAdapter,
            session_minutesAdapter = IntColumnAdapter,
            equipmentAdapter = StringListAdapter,
            priority_musclesAdapter = StringListAdapter,
        ),
    )

    suspend fun profile(): User_profile? = withContext(io) {
        db.localStateQueries.selectProfile().executeAsOneOrNull()
    }

    suspend fun saveProfile(id: String, email: String, weightUnit: String) = withContext(io) {
        db.localStateQueries.upsertProfile(id, email, weightUnit)
    }

    /**
     * Removes everything this device holds for the signed-in account, including the sync cursor.
     * Settings of the device itself ([DeviceSettings]) stay.
     */
    suspend fun wipe() = withContext(io) {
        db.transaction {
            db.outboxQueries.deleteAll()
            db.foodLogQueries.deleteAll()
            db.foodLogQueries.deleteAllGoals()
            db.foodQueries.deleteAll()
            db.bodyWeightQueries.deleteAll()
            db.progressQueries.deleteAllMeasurements()
            db.progressQueries.deleteAllTypes()
            db.progressQueries.deleteAllPhotos()
            db.personalRecordQueries.deleteAll()
            db.workoutSessionQueries.deleteAllSessionExercises()
            db.workoutSessionQueries.deleteAllSets()
            db.workoutSessionQueries.deleteAll()
            db.splitQueries.deleteAll()
            db.routineQueries.deleteAllExercises()
            db.routineQueries.deleteAll()
            db.exerciseQueries.deleteAll()
            db.muscleGroupQueries.deleteAll()
            db.trainingProfileQueries.deleteAll()
            db.localStateQueries.deleteValuesExcept(DeviceSettings.KEYS)
            db.localStateQueries.deleteProfile()
        }
        photos.lock.withLock { photos.deleteAll() }
    }
}
