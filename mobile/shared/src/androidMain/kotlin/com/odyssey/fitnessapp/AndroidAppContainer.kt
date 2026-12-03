package com.odyssey.fitnessapp

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.odyssey.fitnessapp.data.auth.KeystoreTokenStore
import com.odyssey.fitnessapp.data.timer.AndroidRestAlarm
import com.odyssey.fitnessapp.db.FitnessDatabase

fun createAppContainer(context: Context, apiBaseUrl: String): AppContainer = AppContainer(
    apiBaseUrl = apiBaseUrl,
    driver = AndroidSqliteDriver(FitnessDatabase.Schema, context.applicationContext, DATABASE_NAME),
    tokenStore = KeystoreTokenStore(context),
    restAlarm = AndroidRestAlarm(context),
)

private const val DATABASE_NAME = "fitness.db"
