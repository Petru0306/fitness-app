package com.odyssey.fitnessapp.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Gym days derived from finished workouts (local calendar days). Streaks count weeks
 * (Monday–Sunday) with at least one workout: training every day isn't the goal, so a day-based
 * streak would break on every rest day. The current week doesn't break a streak until it ends.
 */
class TrainingCalendar(workoutDays: List<LocalDate>, private val today: LocalDate) {

    /** Number of workouts per day. */
    val countByDay: Map<LocalDate, Int> = workoutDays.groupingBy { it }.eachCount()

    private val activeWeeks: Set<LocalDate> = countByDay.keys.map(::weekStart).toSet()

    /** Consecutive active weeks ending this week (or last week, while this one is still open). */
    val currentWeekStreak: Int
        get() {
            var week = weekStart(today)
            if (week !in activeWeeks) week = week.minus(DatePeriod(days = 7))
            var streak = 0
            while (week in activeWeeks) {
                streak++
                week = week.minus(DatePeriod(days = 7))
            }
            return streak
        }

    val longestWeekStreak: Int
        get() {
            var longest = 0
            var run = 0
            var previous: LocalDate? = null
            for (week in activeWeeks.sorted()) {
                run = if (previous != null && previous.plus(DatePeriod(days = 7)) == week) run + 1 else 1
                longest = maxOf(longest, run)
                previous = week
            }
            return longest
        }

    /** Distinct gym days in the last [days] days, today included. */
    fun activeDaysInLast(days: Int): Int {
        val from = today.minus(DatePeriod(days = days - 1))
        return countByDay.keys.count { it in from..today }
    }

    /**
     * The heatmap grid: [weeks] columns of 7 days (Monday first), the last column being the
     * current week. Days after today are null.
     */
    fun grid(weeks: Int): List<List<LocalDate?>> {
        val firstWeek = weekStart(today).minus(DatePeriod(days = 7 * (weeks - 1)))
        return List(weeks) { w ->
            List(7) { d -> firstWeek.plus(DatePeriod(days = w * 7 + d)).takeIf { it <= today } }
        }
    }

    companion object {
        fun weekStart(day: LocalDate): LocalDate =
            day.minus(DatePeriod(days = day.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal))
    }
}
