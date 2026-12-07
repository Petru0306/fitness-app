package com.odyssey.fitnessapp.data.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

/** Health Connect (built into Android 14+, an app from the Play Store before that). */
class HealthConnectData(context: Context) : HealthData {
    private val appContext = context.applicationContext
    private val client by lazy { HealthConnectClient.getOrCreate(appContext) }

    override val storeName = "Health Connect"

    override val installUrl =
        "market://details?id=$PROVIDER_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"

    override fun availability(): HealthAvailability = when (HealthConnectClient.getSdkStatus(appContext, PROVIDER_PACKAGE)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.NEEDS_INSTALL
        else -> HealthAvailability.NOT_SUPPORTED
    }

    override suspend fun isConnected(): Boolean =
        read { client.permissionController.getGrantedPermissions().containsAll(PERMISSIONS) } ?: false

    override suspend fun activeCaloriesKcal(start: Instant, end: Instant): Double? = read {
        client.aggregate(
            AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range(start, end))
        )[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
    }

    override suspend fun heartRate(start: Instant, end: Instant): HeartRateSummary? = read {
        val result = client.aggregate(
            AggregateRequest(setOf(HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX), range(start, end))
        )
        val min = result[HeartRateRecord.BPM_MIN]
        val avg = result[HeartRateRecord.BPM_AVG]
        val max = result[HeartRateRecord.BPM_MAX]
        if (min == null || avg == null || max == null) null else HeartRateSummary(min, avg, max)
    }

    override suspend fun latestRestingHeartRate(start: Instant, end: Instant): Pair<Instant, Long>? = read {
        client.readRecords(
            ReadRecordsRequest(RestingHeartRateRecord::class, range(start, end), ascendingOrder = false, pageSize = 1)
        ).records.firstOrNull()?.let { it.time.toKotlinInstant() to it.beatsPerMinute }
    }

    private fun range(start: Instant, end: Instant) = TimeRangeFilter.between(start.toJavaInstant(), end.toJavaInstant())

    /** Revoked permissions (SecurityException), a busy or missing provider: no data rather than a crash. */
    private suspend fun <T> read(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Health Connect read failed", e)
        null
    }

    companion object {
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"
        private const val TAG = "HealthConnect"

        /** Declared in the app manifest too. */
        val PERMISSIONS = setOf(
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        )
    }
}
