package com.odyssey.fitnessapp

import androidx.compose.ui.window.ComposeUIViewController
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.odyssey.fitnessapp.data.auth.KeychainTokenStore
import com.odyssey.fitnessapp.data.timer.ForegroundNotificationDelegate
import com.odyssey.fitnessapp.data.timer.IosRestAlarm
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.ui.App
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

private var container: AppContainer? = null

/**
 * Entry point for the iOS app (called from Swift). The container is created once per process,
 * like the Android `Application` does.
 */
fun MainViewController(apiBaseUrl: String): UIViewController {
    val appContainer = container ?: AppContainer(
        apiBaseUrl = apiBaseUrl,
        driver = NativeSqliteDriver(FitnessDatabase.Schema, "fitness.db"),
        tokenStore = KeychainTokenStore(),
        restAlarm = IosRestAlarm(),
    ).also {
        container = it
        UNUserNotificationCenter.currentNotificationCenter().delegate = ForegroundNotificationDelegate
    }
    return ComposeUIViewController { App(appContainer) }
}
