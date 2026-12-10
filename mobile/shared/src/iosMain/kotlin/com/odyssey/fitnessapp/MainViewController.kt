package com.odyssey.fitnessapp

import androidx.compose.ui.window.ComposeUIViewController
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.odyssey.fitnessapp.data.auth.KeychainTokenStore
import com.odyssey.fitnessapp.data.health.HealthKitData
import com.odyssey.fitnessapp.data.timer.ForegroundNotificationDelegate
import com.odyssey.fitnessapp.data.timer.IosRestAlarm
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.ui.App
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

private var container: AppContainer? = null

/** Strong reference: `UNUserNotificationCenter.delegate` is weak. */
private val notificationDelegate = ForegroundNotificationDelegate()

/** Application Support: private to the app and not shown in the Files app. */
@OptIn(ExperimentalForeignApi::class)
private fun photoDirectory(): String {
    val base = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(base?.path) { "Application Support directory unavailable" } + "/progress-photos"
}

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
        photoDirectory = photoDirectory(),
        healthData = HealthKitData(),
    ).also {
        container = it
        UNUserNotificationCenter.currentNotificationCenter().delegate = notificationDelegate
    }
    return ComposeUIViewController { App(appContainer) }
}
