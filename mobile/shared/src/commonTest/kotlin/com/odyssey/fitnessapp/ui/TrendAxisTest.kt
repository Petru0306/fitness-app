package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.ui.components.TrendPoint
import com.odyssey.fitnessapp.ui.components.axisFraction
import com.odyssey.fitnessapp.ui.components.nearestPoint
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The time axis of the trend charts: from the first point to the last, whatever the period chosen. */
class TrendAxisTest {
    private fun december(day: Int) = LocalDate(2026, 12, day)
    private fun points(vararg days: Int) = days.map { TrendPoint(december(it), 64_00L) }

    @Test
    fun twoPointsTakeTheTwoEndsOfTheAxis() {
        assertEquals(0f, axisFraction(december(7), december(7), december(10)))
        assertEquals(1f, axisFraction(december(10), december(7), december(10)))
    }

    @Test
    fun pointsInBetweenKeepTheirDistanceInTime() {
        assertEquals(0.25f, axisFraction(december(3), december(1), december(9)))
    }

    @Test
    fun aSinglePointSitsInTheMiddle() {
        assertEquals(0.5f, axisFraction(december(7), december(7), december(7)))
    }

    @Test
    fun aTouchPicksTheClosestPointInTime() {
        val points = points(1, 3, 9)
        assertEquals(0, nearestPoint(points, 0f))
        assertEquals(1, nearestPoint(points, 0.3f))
        assertEquals(2, nearestPoint(points, 0.9f))
    }

    @Test
    fun aTouchAnywherePicksTheOnlyPoint() {
        assertEquals(0, nearestPoint(points(7), 0f))
        assertEquals(0, nearestPoint(points(7), 1f))
    }
}
