package com.odyssey.fitnessapp.data.health

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDate
import platform.Foundation.NSSortDescriptor
import platform.Foundation.NSUserDefaults
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKObjectType
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKQuantityTypeIdentifierActiveEnergyBurned
import platform.HealthKit.HKQuantityTypeIdentifierHeartRate
import platform.HealthKit.HKQuantityTypeIdentifierRestingHeartRate
import platform.HealthKit.HKQuery
import platform.HealthKit.HKQueryOptionStrictStartDate
import platform.HealthKit.HKSampleQuery
import platform.HealthKit.HKSampleSortIdentifierEndDate
import platform.HealthKit.HKStatistics
import platform.HealthKit.HKStatisticsOptionCumulativeSum
import platform.HealthKit.HKStatisticsOptionDiscreteAverage
import platform.HealthKit.HKStatisticsOptionDiscreteMax
import platform.HealthKit.HKStatisticsOptionDiscreteMin
import platform.HealthKit.HKStatisticsOptions
import platform.HealthKit.HKStatisticsQuery
import platform.HealthKit.HKUnit
import platform.HealthKit.countUnit
import platform.HealthKit.kilocalorieUnit
import platform.HealthKit.minuteUnit
import platform.HealthKit.predicateForSamplesWithStartDate
import platform.HealthKit.unitDividedByUnit
import kotlin.coroutines.resume
import kotlin.math.roundToLong
import kotlin.time.Instant

/**
 * Apple Health, read-only. Needs the HealthKit capability and NSHealthShareUsageDescription in the
 * iOS app (iosApp, not created yet). HealthKit doesn't reveal whether reading was allowed, so
 * "connected" means access was asked for; denied reads just come back empty.
 */
class HealthKitData : HealthData {
    override val storeName = "Apple Health"
    override val installUrl: String? = null

    override fun availability(): HealthAvailability =
        if (HKHealthStore.isHealthDataAvailable()) HealthAvailability.AVAILABLE else HealthAvailability.NOT_SUPPORTED

    override suspend fun isConnected(): Boolean = NSUserDefaults.standardUserDefaults.boolForKey(REQUESTED_KEY)

    override suspend fun activeCaloriesKcal(start: Instant, end: Instant): Double? =
        statistics(HKQuantityTypeIdentifierActiveEnergyBurned, HKStatisticsOptionCumulativeSum, start, end) {
            it.sumQuantity()?.doubleValueForUnit(HKUnit.kilocalorieUnit())
        }

    override suspend fun heartRate(start: Instant, end: Instant): HeartRateSummary? = statistics(
        HKQuantityTypeIdentifierHeartRate,
        HKStatisticsOptionDiscreteMin or HKStatisticsOptionDiscreteAverage or HKStatisticsOptionDiscreteMax,
        start, end,
    ) {
        val min = it.minimumQuantity()?.doubleValueForUnit(BPM)
        val avg = it.averageQuantity()?.doubleValueForUnit(BPM)
        val max = it.maximumQuantity()?.doubleValueForUnit(BPM)
        if (min == null || avg == null || max == null) null
        else HeartRateSummary(min.roundToLong(), avg.roundToLong(), max.roundToLong())
    }

    override suspend fun latestRestingHeartRate(start: Instant, end: Instant): Pair<Instant, Long>? {
        val type = HKQuantityType.quantityTypeForIdentifier(HKQuantityTypeIdentifierRestingHeartRate) ?: return null
        return suspendCancellableCoroutine { cont ->
            val query = HKSampleQuery(
                sampleType = type,
                predicate = predicate(start, end),
                limit = 1u,
                sortDescriptors = listOf(NSSortDescriptor.sortDescriptorWithKey(HKSampleSortIdentifierEndDate, ascending = false)),
            ) { _, results, _ ->
                val sample = results?.firstOrNull() as? HKQuantitySample
                cont.resume(sample?.let { it.endDate.toInstant() to it.quantity.doubleValueForUnit(BPM).roundToLong() })
            }
            store.executeQuery(query)
            cont.invokeOnCancellation { store.stopQuery(query) }
        }
    }

    private suspend fun <T> statistics(
        identifier: String?,
        options: HKStatisticsOptions,
        start: Instant,
        end: Instant,
        read: (HKStatistics) -> T?,
    ): T? {
        val type = identifier?.let { HKQuantityType.quantityTypeForIdentifier(it) } ?: return null
        return suspendCancellableCoroutine { cont ->
            val query = HKStatisticsQuery(type, predicate(start, end), options) { _, result, _ ->
                cont.resume(result?.let(read))
            }
            store.executeQuery(query)
            cont.invokeOnCancellation { store.stopQuery(query) }
        }
    }

    private fun predicate(start: Instant, end: Instant) =
        HKQuery.predicateForSamplesWithStartDate(start.toNSDate(), end.toNSDate(), HKQueryOptionStrictStartDate)

    companion object {
        internal val store = HKHealthStore()
        private const val REQUESTED_KEY = "health.accessRequested"
        private val BPM = HKUnit.countUnit().unitDividedByUnit(HKUnit.minuteUnit())

        internal fun readTypes(): Set<HKObjectType> = listOf(
            HKQuantityTypeIdentifierActiveEnergyBurned,
            HKQuantityTypeIdentifierHeartRate,
            HKQuantityTypeIdentifierRestingHeartRate,
        ).mapNotNull { HKQuantityType.quantityTypeForIdentifier(it) }.toSet()

        internal fun markRequested() = NSUserDefaults.standardUserDefaults.setBool(true, REQUESTED_KEY)
    }
}

private fun Instant.toNSDate(): NSDate =
    NSDate.dateWithTimeIntervalSince1970(epochSeconds.toDouble() + nanosecondsOfSecond / 1_000_000_000.0)

private fun NSDate.toInstant(): Instant = Instant.fromEpochMilliseconds((timeIntervalSince1970 * 1000).roundToLong())
