package com.odyssey.fitnessapp.data.health

import com.odyssey.fitnessapp.data.MutableClock
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class HealthRepositoryTest {
    private val bucharest = TimeZone.of("Europe/Bucharest") // UTC+2 in December

    private class FakeHealth : HealthData {
        var connected = true
        val ranges = mutableListOf<Pair<Instant, Instant>>()
        var resting: Pair<Instant, Long>? = null
        override val storeName = "Fake"
        override val installUrl: String? = null
        override fun availability() = HealthAvailability.AVAILABLE
        override suspend fun isConnected() = connected
        override suspend fun activeCaloriesKcal(start: Instant, end: Instant): Double {
            ranges += start to end
            return 412.345
        }
        override suspend fun heartRate(start: Instant, end: Instant): HeartRateSummary {
            ranges += start to end
            return HeartRateSummary(80, 131, 172)
        }
        override suspend fun latestRestingHeartRate(start: Instant, end: Instant): Pair<Instant, Long>? {
            ranges += start to end
            return resting
        }
    }

    @Test
    fun aDayIsTheLocalCalendarDayAndTodayStopsNow() = runTest {
        val health = FakeHealth()
        val clock = MutableClock(Instant.parse("2026-12-01T10:00:00Z"))
        val repo = HealthRepository(health, clock) { bucharest }

        assertEquals(412_35, repo.activeCaloriesX100(LocalDate(2026, 11, 30)))
        assertEquals(Instant.parse("2026-11-29T22:00:00Z") to Instant.parse("2026-11-30T22:00:00Z"), health.ranges.last())

        repo.activeCaloriesX100(LocalDate(2026, 12, 1))
        assertEquals(Instant.parse("2026-11-30T22:00:00Z") to clock.instant, health.ranges.last())

        // A future day has no range to ask about.
        assertNull(repo.activeCaloriesX100(LocalDate(2026, 12, 2)))
    }

    @Test
    fun theLatestRestingHeartRateIsDatedInTheLocalZone() = runTest {
        val health = FakeHealth()
        val repo = HealthRepository(health, MutableClock(Instant.parse("2026-12-01T10:00:00Z"))) { bucharest }
        health.resting = Instant.parse("2026-11-30T23:30:00Z") to 57 // 01:30 on Dec 1 in Bucharest

        assertEquals(RestingHeartRate(LocalDate(2026, 12, 1), 57), repo.latestRestingHeartRate(days = 30))
        assertEquals(Instant.parse("2026-10-31T22:00:00Z"), health.ranges.last().first)
    }

    @Test
    fun nothingIsReadWithoutAccess() = runTest {
        val health = FakeHealth().apply { connected = false }
        val repo = HealthRepository(health, MutableClock()) { bucharest }
        val start = Instant.parse("2026-12-01T08:00:00Z")

        assertNull(repo.activeCaloriesX100(LocalDate(2026, 11, 30)))
        assertNull(repo.heartRateDuring(start, Instant.parse("2026-12-01T09:00:00Z")))
        assertNull(repo.latestRestingHeartRate())
        assertTrue(health.ranges.isEmpty())

        health.connected = true
        assertEquals(HeartRateSummary(80, 131, 172), repo.heartRateDuring(start, Instant.parse("2026-12-01T09:00:00Z")))
        assertNull(repo.heartRateDuring(start, start))
    }
}
