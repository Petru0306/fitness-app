package com.odyssey.fitnessapp.domain

import kotlinx.datetime.LocalDate

/**
 * Nutrition values are fixed-point "x100" longs (2 decimals, the server's precision): grams eaten,
 * and kcal / protein / carbs / fat per 100 g. Totals are summed exactly and rounded once.
 */
enum class Meal(val wire: String) {
    BREAKFAST("breakfast"),
    LUNCH("lunch"),
    DINNER("dinner"),
    SNACK("snack");

    companion object {
        fun fromWire(value: String): Meal = entries.firstOrNull { it.wire == value } ?: SNACK

        /**
         * The meal someone is most likely logging at this time of day (local hour and minute), so a
         * quick scan lands in the right place without asking: breakfast until 10:59, lunch until 15:59,
         * an afternoon snack until 17:59, dinner until 21:59, then (and before 4:00) a snack.
         */
        fun suggestedAt(hour: Int, minute: Int = 0): Meal {
            val minutes = hour * 60 + minute
            return when {
                minutes < 4 * 60 -> SNACK
                minutes < 11 * 60 -> BREAKFAST
                minutes < 16 * 60 -> LUNCH
                minutes < 18 * 60 -> SNACK
                minutes < 22 * 60 -> DINNER
                else -> SNACK
            }
        }
    }
}

/** Per 100 g, x100. */
data class Nutrients(val kcalX100: Long, val proteinX100: Long, val carbsX100: Long, val fatX100: Long)

/** Totals of a meal or day, x100. */
data class NutritionTotals(val kcalX100: Long, val proteinX100: Long, val carbsX100: Long, val fatX100: Long) {
    companion object {
        val ZERO = NutritionTotals(0, 0, 0, 0)
    }
}

data class NutritionGoal(val effectiveFrom: LocalDate, val kcal: Int, val proteinG: Int, val carbsG: Int, val fatG: Int)

/** Limits shared with the backend (V14 / SyncFood / SyncFoodEntry / NutritionGoalRequest). */
object NutritionRules {
    const val MAX_NAME_LENGTH = 255
    const val MAX_SERVING_LABEL_LENGTH = 100
    const val MAX_KCAL_X100 = 1000_00L
    const val MAX_MACRO_X100 = 100_00L
    const val MAX_GRAMS_X100 = 5000_00L
    val GOAL_KCAL = 500..10000
    val GOAL_MACRO_GRAMS = 0..1000

    /** Body weight bounds, kg x 1000 (V14). */
    const val MIN_BODY_WEIGHT_MILLI = 20_000L
    const val MAX_BODY_WEIGHT_MILLI = 500_000L

    fun validNutrients(n: Nutrients): Boolean =
        n.kcalX100 in 0..MAX_KCAL_X100 && listOf(n.proteinX100, n.carbsX100, n.fatX100).all { it in 0..MAX_MACRO_X100 }

    /** What [grams] (x100) of a food with [per100g] contains, x100. */
    fun portion(gramsX100: Long, per100g: Nutrients): NutritionTotals = NutritionTotals(
        kcalX100 = scale(gramsX100, per100g.kcalX100),
        proteinX100 = scale(gramsX100, per100g.proteinX100),
        carbsX100 = scale(gramsX100, per100g.carbsX100),
        fatX100 = scale(gramsX100, per100g.fatX100),
    )

    /** Sums exactly (no per-entry rounding), then rounds once. */
    fun total(portions: List<Pair<Long, Nutrients>>): NutritionTotals {
        var kcal = 0L
        var protein = 0L
        var carbs = 0L
        var fat = 0L
        for ((grams, n) in portions) {
            kcal += grams * n.kcalX100
            protein += grams * n.proteinX100
            carbs += grams * n.carbsX100
            fat += grams * n.fatX100
        }
        return NutritionTotals(round(kcal), round(protein), round(carbs), round(fat))
    }

    /** Totals from exact sums of grams x per-100g products (x10^4), rounded once, like [total]. */
    fun fromProductSums(kcalE4: Long, proteinE4: Long, carbsE4: Long, fatE4: Long): NutritionTotals =
        NutritionTotals(round(kcalE4), round(proteinE4), round(carbsE4), round(fatE4))

    /** The goal in force on [day]: the latest one starting on or before it. */
    fun goalFor(day: LocalDate, goals: List<NutritionGoal>): NutritionGoal? =
        goals.filter { it.effectiveFrom <= day }.maxByOrNull { it.effectiveFrom }

    // grams x100 * per-100g x100 = value x 10^4 per 100 g -> / 100 g -> value x100: divide by 10^4
    private fun scale(gramsX100: Long, per100X100: Long): Long = round(gramsX100 * per100X100)

    private fun round(productE4: Long): Long = (productE4 * 2 + DIVISOR) / (DIVISOR * 2)

    private const val DIVISOR = 10_000L
}

/** 19350 -> "194" (kcal and grams are shown whole). */
fun formatWhole(x100: Long): String = ((x100 * 2 + 100) / 200).toString()
