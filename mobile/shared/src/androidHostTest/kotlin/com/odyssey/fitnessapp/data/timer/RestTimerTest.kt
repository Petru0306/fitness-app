package com.odyssey.fitnessapp.data.timer

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class RestTimerTest {
    private var driver: JdbcSqliteDriver? = null
    private val clock = MutableClock()

    private class FakeAlarm : RestAlarm {
        var scheduled: Instant? = null
        var cancels = 0
        override fun schedule(endsAt: Instant, exerciseName: String) {
            scheduled = endsAt
        }
        override fun cancel() {
            scheduled = null
            cancels++
        }
        override val canAlertOnTime = true
        override fun requestOnTimePermission() = Unit
    }

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun TestScope.database(): LocalDatabase {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        return database
    }

    @Test
    fun countdownSchedulesTheAlertAndEndsOnItsOwnWithoutCancellingIt() = runTest {
        val alarm = FakeAlarm()
        val timer = RestTimer(database(), alarm, backgroundScope, clock)

        timer.start(90, "Bench Press")
        assertEquals(clock.now() + 90.seconds, alarm.scheduled)

        clock.advance(90.seconds)
        advanceTimeBy(91.seconds)
        assertNull(timer.state.value)
        assertEquals(0, alarm.cancels) // the alert must still fire when the countdown runs out
    }

    @Test
    fun adjustingAndSkippingReschedulesOrCancelsTheAlert() = runTest {
        val alarm = FakeAlarm()
        val timer = RestTimer(database(), alarm, backgroundScope, clock)
        timer.start(60, "Dip")

        timer.adjust(15)
        assertEquals(clock.now() + 75.seconds, alarm.scheduled)
        assertEquals(75, timer.state.value?.totalSeconds)

        timer.skip()
        assertNull(timer.state.value)
        assertNull(alarm.scheduled)
    }

    @Test
    fun aRunningCountdownSurvivesTheAppBeingRestarted() = runTest {
        val database = database()
        RestTimer(database, FakeAlarm(), backgroundScope, clock).start(120, "Squat")
        clock.advance(30.seconds)

        val restarted = RestTimer(database, FakeAlarm(), backgroundScope, clock)
        restarted.restore()

        val state = assertNotNull(restarted.state.value)
        assertEquals(90.seconds, state.endsAt - clock.now())
        assertEquals("Squat", state.exerciseName)
    }

    @Test
    fun anExpiredCountdownIsNotRestored() = runTest {
        val database = database()
        RestTimer(database, FakeAlarm(), backgroundScope, clock).start(60, "Squat")
        clock.advance(61.seconds)

        val restarted = RestTimer(database, FakeAlarm(), backgroundScope, clock)
        restarted.restore()

        assertNull(restarted.state.value)
    }
}
