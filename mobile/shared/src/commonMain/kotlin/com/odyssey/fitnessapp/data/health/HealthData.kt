package com.odyssey.fitnessapp.data.health

import kotlin.time.Instant

enum class HealthAvailability {
    AVAILABLE,
    /** Android: the Health Connect app must be installed or updated first ([HealthData.installUrl]). */
    NEEDS_INSTALL,
    NOT_SUPPORTED,
}

data class HeartRateSummary(val minBpm: Long, val avgBpm: Long, val maxBpm: Long)

/**
 * Read-only access to the phone's health store (Health Connect on Android, Apple Health on iOS):
 * active calories burned and heart rate, as recorded by watches and other apps. Nothing is
 * written there, and nothing read is stored by this app or sent to the server.
 *
 * Every read returns null when there's no data, no access, or the store fails.
 */
interface HealthData {
    /** "Health Connect" or "Apple Health", for the UI. */
    val storeName: String

    /** Where to get the store when [availability] is [HealthAvailability.NEEDS_INSTALL]. */
    val installUrl: String?

    fun availability(): HealthAvailability

    /**
     * Android: all read permissions are granted. iOS: access was requested (HealthKit never tells
     * an app whether reading was allowed; denied reads simply return no data).
     */
    suspend fun isConnected(): Boolean

    suspend fun activeCaloriesKcal(start: Instant, end: Instant): Double?

    suspend fun heartRate(start: Instant, end: Instant): HeartRateSummary?

    /** The latest resting heart rate measured in the range, with when it was measured. */
    suspend fun latestRestingHeartRate(start: Instant, end: Instant): Pair<Instant, Long>?
}

/** For platforms or tests without a health store. */
object NoHealthData : HealthData {
    override val storeName = ""
    override val installUrl: String? = null
    override fun availability() = HealthAvailability.NOT_SUPPORTED
    override suspend fun isConnected() = false
    override suspend fun activeCaloriesKcal(start: Instant, end: Instant): Double? = null
    override suspend fun heartRate(start: Instant, end: Instant): HeartRateSummary? = null
    override suspend fun latestRestingHeartRate(start: Instant, end: Instant): Pair<Instant, Long>? = null
}
