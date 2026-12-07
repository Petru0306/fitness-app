package com.odyssey.fitnessapp

import android.content.Context
import java.io.File
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.odyssey.fitnessapp.data.auth.KeystoreTokenStore
import com.odyssey.fitnessapp.data.health.HealthConnectData
import com.odyssey.fitnessapp.data.timer.AndroidRestAlarm
import com.odyssey.fitnessapp.db.FitnessDatabase

fun createAppContainer(context: Context, apiBaseUrl: String): AppContainer = AppContainer(
    apiBaseUrl = apiBaseUrl,
    driver = AndroidSqliteDriver(FitnessDatabase.Schema, context.applicationContext, DATABASE_NAME),
    tokenStore = KeystoreTokenStore(context),
    restAlarm = AndroidRestAlarm(context),
    // Private storage: not visible in the gallery, removed with the app.
    photoDirectory = File(context.filesDir, "progress-photos").path,
    healthData = HealthConnectData(context),
)

private const val DATABASE_NAME = "fitness.db"
