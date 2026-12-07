package com.odyssey.fitnessapp

import app.cash.sqldelight.db.SqlDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.local.ioDispatcher
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.RoutineRepository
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
) {
    /** Outlives screens: syncs keep running when the user navigates away. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database = LocalDatabase(driver, ioDispatcher)
    val auth = AuthRepository(tokenStore, database)
    val api = FitnessApi(apiBaseUrl, tokenProvider = { auth.currentToken() }).also { auth.api = it }
    val syncEngine = SyncEngine(database, api)
    val sync = SyncCoordinator(appScope, syncEngine, auth)
    val exercises = ExerciseRepository(database)
    val routines = RoutineRepository(database)
    val workouts = WorkoutRepository(database)
    val profile = ProfileRepository(database, api)
    val foods = FoodRepository(database, api)
    val nutrition = NutritionRepository(database, api)
    val bodyWeight = BodyWeightRepository(database)
    val restTimer = RestTimer(database, restAlarm, appScope)
}
