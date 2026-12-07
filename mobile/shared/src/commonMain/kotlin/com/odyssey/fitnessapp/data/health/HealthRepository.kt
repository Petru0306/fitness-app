package com.odyssey.fitnessapp.data.health

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

data class RestingHeartRate(val day: LocalDate, val bpm: Long)

/**
 * Health data shown next to the app's own: calories burned on a day (nutrition), heart rate
 * during a workout, and the latest resting heart rate (progress). Read live from the phone's
 * health store each time, never stored or synced.
 */
class HealthRepository(
    private val data: HealthData,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    val storeName: String get() = data.storeName
    val installUrl: String? get() = data.installUrl

    private val _accessChanges = MutableStateFlow(0)

    /** Bumped when access may have changed, so screens read again. */
    val accessChanges: StateFlow<Int> = _accessChanges.asStateFlow()

    fun availability(): HealthAvailability = data.availability()

    suspend fun isConnected(): Boolean = data.availability() == HealthAvailability.AVAILABLE && data.isConnected()

    fun onAccessChanged() {
        _accessChanges.value++
    }

    /** Active calories burned on [day] (local day), kcal x100. Null when not connected or no data. */
    suspend fun activeCaloriesX100(day: LocalDate): Long? {
        if (!isConnected()) return null
        val zone = timeZone()
        val start = day.atStartOfDayIn(zone)
        val end = minOf(day.plus(DatePeriod(days = 1)).atStartOfDayIn(zone), clock.now())
        if (end <= start) return null
        return data.activeCaloriesKcal(start, end)?.let { (it * 100).roundToLong() }
    }

    suspend fun heartRateDuring(start: Instant, end: Instant): HeartRateSummary? {
        if (end <= start || !isConnected()) return null
        return data.heartRate(start, end)
    }

    suspend fun activeCaloriesDuringX100(start: Instant, end: Instant): Long? {
        if (end <= start || !isConnected()) return null
        return data.activeCaloriesKcal(start, end)?.let { (it * 100).roundToLong() }
    }

    /** The most recent resting heart rate of the last [days] days. */
    suspend fun latestRestingHeartRate(days: Int = 30): RestingHeartRate? {
        if (!isConnected()) return null
        val now = clock.now()
        val zone = timeZone()
        val start = now.toLocalDateTime(zone).date.minus(DatePeriod(days = days)).atStartOfDayIn(zone)
        val (at, bpm) = data.latestRestingHeartRate(start, now) ?: return null
        return RestingHeartRate(at.toLocalDateTime(zone).date, bpm)
    }
}
