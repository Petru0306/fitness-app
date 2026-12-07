package com.odyssey.fitnessapp.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeasurementDisplayTest {

    @Test
    fun everyValueTypedInInchesOrCmRoundTripsExactly() {
        for (hundredths in 100L..20_000L) {
            assertEquals(hundredths, MeasurementDisplay.INCH.fromE4(MeasurementDisplay.INCH.toE4(hundredths)))
            assertEquals(hundredths, MeasurementDisplay.CM.fromE4(MeasurementDisplay.CM.toE4(hundredths)))
        }
    }

    @Test
    fun conversionAndFormatting() {
        // 33.27 in = 84.5058 cm (the server stores exactly this)
        assertEquals(84_5058L, MeasurementDisplay.INCH.toE4(33_27))
        assertEquals("84.51 cm", MeasurementDisplay.CM.format(84_5058))
        assertEquals("33.27 in", MeasurementDisplay.INCH.format(84_5058))
        assertEquals("18.5 %", MeasurementDisplay.PERCENT.format(18_5000))
        assertEquals("+1.2", MeasurementDisplay.CM.formatChange(1_2000))
        assertEquals("−0.5", MeasurementDisplay.CM.formatChange(-5000))
        assertEquals("0", MeasurementDisplay.CM.formatChange(10))
    }

    @Test
    fun lengthsFollowTheWeightUnitAndPercentagesNever() {
        assertEquals(MeasurementDisplay.CM, MeasurementDisplay.of(MeasurementUnit.LENGTH, WeightUnit.KG))
        assertEquals(MeasurementDisplay.INCH, MeasurementDisplay.of(MeasurementUnit.LENGTH, WeightUnit.LBS))
        assertEquals(MeasurementDisplay.PERCENT, MeasurementDisplay.of(MeasurementUnit.PERCENT, WeightUnit.LBS))
    }

    @Test
    fun limitsMatchTheServer() {
        assertTrue(MeasurementUnit.LENGTH.accepts(500_0000))
        assertFalse(MeasurementUnit.LENGTH.accepts(500_0001))
        assertFalse(MeasurementUnit.LENGTH.accepts(9999))
        assertTrue(MeasurementUnit.PERCENT.accepts(75_0000))
        assertFalse(MeasurementUnit.PERCENT.accepts(80_0000))
    }
}

class TrainingCalendarTest {
    // 2026-12-09 is a Wednesday
    private val today = LocalDate(2026, 12, 9)

    private fun d(day: String) = LocalDate.parse(day)

    @Test
    fun streaksCountConsecutiveWeeksWithAWorkout() {
        val calendar = TrainingCalendar(
            listOf(
                d("2026-10-05"), d("2026-10-13"), // 2 weeks
                d("2026-11-02"), d("2026-11-04"), d("2026-11-11"), d("2026-11-17"), d("2026-11-26"), // 4 weeks
                d("2026-12-01"), d("2026-12-08"), d("2026-12-08"), // this week and last
            ),
            today,
        )
        assertEquals(6, calendar.currentWeekStreak)
        assertEquals(6, calendar.longestWeekStreak)
        assertEquals(2, calendar.countByDay[d("2026-12-08")])
    }

    @Test
    fun anOpenWeekWithoutWorkoutsDoesNotBreakTheStreakYet() {
        val lastWeek = TrainingCalendar(listOf(d("2026-11-25"), d("2026-12-03")), today)
        assertEquals(2, lastWeek.currentWeekStreak)

        val gap = TrainingCalendar(listOf(d("2026-11-20")), today)
        assertEquals(0, gap.currentWeekStreak)
        assertEquals(1, gap.longestWeekStreak)
    }

    @Test
    fun activeDaysCountDistinctDaysInTheWindow() {
        val calendar = TrainingCalendar(listOf(d("2026-11-09"), d("2026-11-10"), d("2026-12-09"), d("2026-12-09")), today)
        assertEquals(2, calendar.activeDaysInLast(30)) // 11-10 .. 12-09
    }

    @Test
    fun theGridEndsWithTheCurrentWeekAndHidesTheFuture() {
        val grid = TrainingCalendar(emptyList(), today).grid(weeks = 3)
        assertEquals(d("2026-11-23"), grid.first().first())
        assertEquals(d("2026-12-07"), grid.last().first())
        assertEquals(today, grid.last()[2])
        assertNull(grid.last()[3])
        assertEquals(0, TrainingCalendar(emptyList(), today).currentWeekStreak)
    }
}
