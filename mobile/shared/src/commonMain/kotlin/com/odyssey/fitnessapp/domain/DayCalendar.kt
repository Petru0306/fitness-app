package com.odyssey.fitnessapp.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlin.math.abs

/** A calendar month ([month] 1–12). */
data class CalendarMonth(val year: Int, val month: Int) : Comparable<CalendarMonth> {
    init {
        require(month in 1..12)
    }

    val firstDay: LocalDate get() = LocalDate(year, month, 1)
    val lastDay: LocalDate get() = next().firstDay.minus(DatePeriod(days = 1))

    fun next(): CalendarMonth = if (month == 12) CalendarMonth(year + 1, 1) else CalendarMonth(year, month + 1)
    fun previous(): CalendarMonth = if (month == 1) CalendarMonth(year - 1, 12) else CalendarMonth(year, month - 1)

    operator fun contains(day: LocalDate): Boolean = day.year == year && day.month.number == month

    override fun compareTo(other: CalendarMonth): Int = compareValuesBy(this, other, { it.year }, { it.month })

    /**
     * The month as calendar rows, Monday first (as in Romania): days outside the month are null.
     * [minRows] pads with empty weeks (6 keeps a swiped month from changing height).
     */
    fun weeks(minRows: Int = 0): List<List<LocalDate?>> {
        val leading = firstDay.dayOfWeek.isoDayNumber - 1
        val days = lastDay.day
        val cells = List(leading) { null } + (1..days).map { LocalDate(year, month, it) }
        val rows = cells.chunked(7).map { it + List(7 - it.size) { null } }
        return rows + List((minRows - rows.size).coerceAtLeast(0)) { List(7) { null } }
    }

    companion object {
        fun of(day: LocalDate) = CalendarMonth(day.year, day.month.number)

        /** Every month from [from] to [to], both included, oldest first. */
        fun range(from: CalendarMonth, to: CalendarMonth): List<CalendarMonth> =
            generateSequence(from) { it.next() }.takeWhile { it <= to }.toList()
    }
}

/**
 * How a day's eating went against the goal in force that day — the calendar's traffic light.
 *
 * Calories decide first (within 10 % of the target is on target, within 20 % close), protein
 * second (at least 90 % / 70 % of its target): protein is what keeps the training paying off, and
 * it's the macro people miss. A day logged at under half the target is almost certainly a day
 * not fully logged, so it says that instead of a red light.
 */
enum class DayVerdict { ON_TARGET, CLOSE, OFF, INCOMPLETE }

object NutritionVerdict {
    const val ON_TARGET_KCAL = 0.10
    const val CLOSE_KCAL = 0.20
    const val ON_TARGET_PROTEIN = 0.90
    const val CLOSE_PROTEIN = 0.70
    const val INCOMPLETE_BELOW = 0.50

    /** Null when there is nothing to judge: no goal set, or nothing logged. */
    fun of(total: NutritionTotals, goal: NutritionGoal?): DayVerdict? {
        if (goal == null || total.kcalX100 <= 0) return null
        val kcalRatio = total.kcalX100 / 100.0 / goal.kcal
        if (kcalRatio < INCOMPLETE_BELOW) return DayVerdict.INCOMPLETE
        val kcalOff = abs(kcalRatio - 1)
        val protein = if (goal.proteinG > 0) total.proteinX100 / 100.0 / goal.proteinG else 1.0
        return when {
            kcalOff <= ON_TARGET_KCAL && protein >= ON_TARGET_PROTEIN -> DayVerdict.ON_TARGET
            kcalOff <= CLOSE_KCAL && protein >= CLOSE_PROTEIN -> DayVerdict.CLOSE
            else -> DayVerdict.OFF
        }
    }

    /** Calories against the target, in whole percent: -8 = 8 % under. */
    fun kcalDeltaPercent(total: NutritionTotals, goal: NutritionGoal): Int =
        kotlin.math.round((total.kcalX100 / 100.0 / goal.kcal - 1) * 100).toInt()
}

/** Everything the calendar shows for one day. */
data class CalendarDay(
    val day: LocalDate,
    /** Routine names of the workouts finished that day (null = free workout), in order. */
    val workouts: List<String?>,
    val nutrition: NutritionTotals?,
    val goal: NutritionGoal?,
) {
    val verdict: DayVerdict? get() = nutrition?.let { NutritionVerdict.of(it, goal) }
}

/** First month the calendar scrolls back to: the oldest data, but at least [minMonths] back. */
fun calendarStart(oldest: LocalDate?, today: LocalDate, minMonths: Int = 6): CalendarMonth {
    val floor = CalendarMonth.of(today.minus(DatePeriod(months = minMonths - 1)))
    val data = oldest?.let(CalendarMonth::of) ?: floor
    return minOf(data, floor)
}

