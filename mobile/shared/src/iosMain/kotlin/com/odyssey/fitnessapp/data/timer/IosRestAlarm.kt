package com.odyssey.fitnessapp.data.timer

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.time.Instant

/** Local notification at the end of the rest period; iOS delivers it on time without extra permission. */
class IosRestAlarm : RestAlarm {

    private val center = UNUserNotificationCenter.currentNotificationCenter()

    override val canAlertOnTime: Boolean = true

    override fun requestOnTimePermission() = Unit

    override fun schedule(endsAt: Instant, exerciseName: String) {
        cancel()
        val seconds = endsAt.toEpochMilliseconds() / 1000.0 - NSDate().timeIntervalSince1970
        if (seconds <= 0) return
        val content = UNMutableNotificationContent().apply {
            setTitle(TITLE)
            setBody(if (exerciseName.isBlank()) TEXT else "$TEXT — $exerciseName")
            setSound(UNNotificationSound.defaultSound)
        }
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(ID, content, trigger), null)
    }

    override fun cancel() {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(ID))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(ID))
    }

    private companion object {
        const val ID = "rest-timer"
        const val TITLE = "Pauza s-a terminat"
        const val TEXT = "Următoarea serie"
    }
}
