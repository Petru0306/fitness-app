package com.odyssey.fitnessapp.domain

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * Active calories of a strength workout without a watch: an honest range, never one number. Lifting
 * costs about 3-5.5 MET depending on how packed it is, i.e. 2-4.5 above rest; real people vary more
 * than that within the same workout. It is shown, and never changes the day's target (the calculated
 * targets already contain the weekly workouts).
 */
object WorkoutEnergy {
    /** Sets per hour from which the effort counts as moderate, then as dense. */
    private const val MODERATE = 10
    private const val DENSE = 20

    /** Nobody rests this long between sets: a workout left open doesn't keep burning. */
    private const val MAX_MINUTES_PER_SET = 6.0

    /** kcal, rounded to tens; null when there is too little to say anything about. */
    fun estimate(bodyWeightMilli: Long, duration: Duration, workingSets: Int): IntRange? {
        if (workingSets <= 0 || bodyWeightMilli <= 0) return null
        val hours = minOf(duration.toDouble(DurationUnit.MINUTES), workingSets * MAX_MINUTES_PER_SET) / 60
        if (hours <= 0) return null
        val density = workingSets / hours
        val (low, high) = when {
            density < MODERATE -> 2.0 to 3.0
            density < DENSE -> 2.5 to 3.75
            else -> 3.0 to 4.5
        }
        val kg = bodyWeightMilli / 1000.0
        val from = tens(low * kg * hours)
        val to = tens(high * kg * hours)
        return if (from < 10 || to <= from) null else from..to
    }

    private fun tens(kcal: Double) = (kcal / 10).roundToInt() * 10
}
