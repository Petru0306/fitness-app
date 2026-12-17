package com.odyssey.fitnessapp.data.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.app.Notification
import kotlin.time.Instant

/**
 * Schedules the end-of-rest notification with AlarmManager. Exact when the user allowed
 * "Alarms & reminders" (granted by default before Android 13); otherwise the best inexact
 * alarm Android offers, which may fire late while the device is idle.
 */
class AndroidRestAlarm(context: Context) : RestAlarm {

    private val context = context.applicationContext
    private val alarmManager = this.context.getSystemService(AlarmManager::class.java)

    override val canAlertOnTime: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun schedule(endsAt: Instant, exerciseName: String) {
        val trigger = endsAt.toEpochMilliseconds()
        val operation = alarmIntent(exerciseName)
        if (canAlertOnTime) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation)
        }
    }

    override fun cancel() {
        alarmManager.cancel(alarmIntent(null))
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    override fun requestOnTimePermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Same request code and component every time, so a new schedule replaces the previous one. */
    private fun alarmIntent(exerciseName: String?): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, RestTimerReceiver::class.java).apply {
            if (exerciseName != null) putExtra(RestTimerReceiver.EXTRA_EXERCISE, exerciseName)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal companion object {
        const val CHANNEL_ID = "rest_timer"
        const val NOTIFICATION_ID = 1001
    }
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !manager.areNotificationsEnabled()) return
        ensureChannel(context, manager)

        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = launch?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val exercise = intent.getStringExtra(EXTRA_EXERCISE)
        val notification = Notification.Builder(context, AndroidRestAlarm.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(TITLE)
            .setContentText(if (exercise.isNullOrBlank()) TEXT else "$TEXT — $exercise")
            .setCategory(Notification.CATEGORY_ALARM)
            .setAutoCancel(true)
            .apply { contentIntent?.let(::setContentIntent) }
            .build()
        manager.notify(AndroidRestAlarm.NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (manager.getNotificationChannel(AndroidRestAlarm.CHANNEL_ID) != null) return
        val channel = NotificationChannel(AndroidRestAlarm.CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = CHANNEL_DESCRIPTION
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build(),
            )
        }
        manager.createNotificationChannel(channel)
    }

    internal companion object {
        const val EXTRA_EXERCISE = "exercise"

        // Shown by the system outside the app's UI; kept with the receiver that posts them.
        const val TITLE = "Pauza s-a terminat"
        const val TEXT = "Următoarea serie"
        const val CHANNEL_NAME = "Timer de odihnă"
        const val CHANNEL_DESCRIPTION = "Alertă la finalul pauzei dintre serii"
    }
}
