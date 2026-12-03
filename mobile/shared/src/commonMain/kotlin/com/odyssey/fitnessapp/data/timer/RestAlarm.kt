package com.odyssey.fitnessapp.data.timer

import kotlin.time.Instant

/**
 * Alerts the user (notification with sound/vibration) when a rest period ends, also when the app
 * is in the background or the screen is off. Platform-specific.
 */
interface RestAlarm {
    fun schedule(endsAt: Instant, exerciseName: String)

    fun cancel()

    /**
     * False when the platform may deliver the alert late (Android without the "alarms & reminders"
     * permission); the UI then offers [requestOnTimePermission].
     */
    val canAlertOnTime: Boolean

    fun requestOnTimePermission()
}
