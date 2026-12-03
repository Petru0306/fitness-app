package com.odyssey.fitnessapp.domain

import kotlin.math.min

/**
 * Port of the backend's ProgressionService.suggest, so suggestions work offline during a workout.
 * Keep the two in step: the rules are part of the product, not of either implementation.
 */
enum class SuggestionType {
    /** Never performed: no weight suggestion, aim for the target reps. */
    NO_HISTORY,

    /** Target achieved on every set: add one increment, keep target reps. */
    INCREASE_WEIGHT,

    /** Target achieved on a bodyweight exercise: one more rep than the weakest set. */
    INCREASE_REPS,

    /** Target missed: same weight, one more rep than the weakest set (capped at target). */
    HOLD_WEIGHT,
}

/** A completed working set (warmups excluded). */
data class SetResult(val weightMilli: Long, val reps: Int)

/** [weightHundredths] is in the user's unit; null for [SuggestionType.NO_HISTORY]. */
data class Suggestion(val type: SuggestionType, val weightHundredths: Long?, val reps: Int)

object Progression {
    fun suggest(lastWorkingSets: List<SetResult>, targetSets: Int, targetReps: Int, unit: WeightUnit): Suggestion {
        if (lastWorkingSets.isEmpty()) return Suggestion(SuggestionType.NO_HISTORY, null, targetReps)

        val topWeightMilli = lastWorkingSets.maxOf { it.weightMilli }
        val weakestReps = lastWorkingSets.minOf { it.reps }
        val targetAchieved = lastWorkingSets.size >= targetSets && weakestReps >= targetReps
        val topWeight = unit.fromMilli(topWeightMilli)

        return when {
            !targetAchieved -> Suggestion(SuggestionType.HOLD_WEIGHT, topWeight, min(targetReps, weakestReps + 1))
            topWeightMilli == 0L -> Suggestion(SuggestionType.INCREASE_REPS, topWeight, weakestReps + 1)
            else -> Suggestion(SuggestionType.INCREASE_WEIGHT, topWeight + unit.progressionIncrement, targetReps)
        }
    }

    /**
     * Provisional estimated 1RM (Epley: weight x (1 + reps / 30)), kg x 1000. The server's value
     * (synced personal records) replaces it; this one is shown only until then.
     */
    fun epleyMilli(weightMilli: Long, reps: Int): Long =
        if (reps == 1) weightMilli else (weightMilli * (30 + reps) * 2 + 30) / 60
}
