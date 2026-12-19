package com.odyssey.fitnessapp

import app.cash.sqldelight.db.SqlDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.health.HealthData
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.data.health.NoHealthData
import com.odyssey.fitnessapp.data.local.FileKitImageProcessor
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.local.DeviceSettings
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.local.ioDispatcher
import com.odyssey.fitnessapp.data.remote.ExerciseMedia
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.GoalPlanRepository
import com.odyssey.fitnessapp.data.repository.MealScanRepository
import com.odyssey.fitnessapp.data.repository.MeasurementRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.PhotoRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.data.timer.RestAlarm
import com.odyssey.fitnessapp.data.timer.RestTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application-wide object graph, built once per process by the platform entry point
 * (Android `Application`, iOS `MainViewController`).
 */
class AppContainer(
    apiBaseUrl: String,
    driver: SqlDriver,
    tokenStore: TokenStore,
    restAlarm: RestAlarm,
    /** Private app storage for progress photos. */
    photoDirectory: String,
    imageProcessor: ImageProcessor = FileKitImageProcessor(),
    /** The phone's health store (Health Connect / Apple Health), read-only. */
    healthData: HealthData = NoHealthData,
) {
    /** Outlives screens: syncs keep running when the user navigates away. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database = LocalDatabase(driver, ioDispatcher, photoDirectory)
    val deviceSettings = DeviceSettings(database)
    val auth = AuthRepository(tokenStore, database, appScope)
    val api = FitnessApi(
        apiBaseUrl,
        tokenProvider = { auth.currentToken() },
        tokenRefresher = { auth.refreshAfterRejection(it) },
    ).also { auth.api = it }
    val syncEngine = SyncEngine(database, api)
    val sync = SyncCoordinator(appScope, syncEngine, auth)
    val exerciseMedia = ExerciseMedia(apiBaseUrl)
    val exercises = ExerciseRepository(database, exerciseMedia)
    val routines = RoutineRepository(database)
    val workouts = WorkoutRepository(database)
    val profile = ProfileRepository(database, api)
    val foods = FoodRepository(database, api)
    val nutrition = NutritionRepository(database, api)
    val trainingProfiles = TrainingProfileRepository(database)
    val splits = SplitRepository(database, routines, trainingProfiles)
    val goalPlan = GoalPlanRepository(database, api)
    val bodyWeight = BodyWeightRepository(database)
    val measurements = MeasurementRepository(database)
    val photos = PhotoRepository(database, database.photos, imageProcessor, api)
    val mealScans = MealScanRepository(api, imageProcessor)
    val health = HealthRepository(healthData)
    val restTimer = RestTimer(database, restAlarm, appScope)
}
