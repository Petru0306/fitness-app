package com.odyssey.fitnessapp.domain

/**
 * Port of the backend's ProgressionRules, so suggestions work offline during a workout.
 * Keep the two in step (same rules, same test cases in DomainTest / ProgressionRulesTest): the
 * rules are part of the product, not of either implementation.
 *
 * Double progression over a rep range, looking at the last [LOOKBACK] workouts:
 * 1. No history: no weight, aim for the bottom of the range.
 * 2. Bodyweight (logged at 0): progress by reps.
 * 3. Every target set reached the top of the range: if the previous workout tried a heavier weight
 *    and fell short, the jump was too big → [SuggestionType.BUILD_REPS]; otherwise add weight and
 *    restart at the bottom of the range. The jump follows how far past the range the sets went (the
 *    weight the best set's Epley 1RM allows at the bottom of the range), in whole increments, at
 *    least one, at most +10% — one only if a heavier attempt recently failed.
 * 4. Not reached but stuck at this weight without a new best (total reps): for 4 workouts →
 *    [SuggestionType.DELOAD] (~ -10%, top of the range); for 2 → [SuggestionType.PLATEAU].
 * 5. Reps in reserve, where given, correct the above (without them nothing changes): every set
 *    inside the range with [EASY_RIR]+ left → add weight without waiting for the top; every set
 *    under the range with at most [HARD_RIR] left → [SuggestionType.LOWER_WEIGHT]; and a rated
 *    set's jump counts the reps it had left, minus [RESERVE] to keep.
 * 6. Otherwise same weight, one more rep than the weakest set (up to the top of the range).
 *
 * Weights are hundredths of the user's unit, so both sides compute with the same integers.
 */
enum class SuggestionType {
    /** Never performed: no weight suggestion, aim for the bottom of the range. */
    NO_HISTORY,

    /** Every set reached the top of the range: more weight, back to the bottom of the range. */
    INCREASE_WEIGHT,

    /** Bodyweight exercise at the top of the range: one more rep than the weakest set. */
    INCREASE_REPS,

    /** A heavier attempt just fell short: more reps at this weight before trying again. */
    BUILD_REPS,

    /** Inside the range: same weight, one more rep than the weakest set. */
    HOLD_WEIGHT,

    /** Several workouts at this weight without a new best: one more rep, explicitly. */
    PLATEAU,

    /** Stuck for long: about 10% less, aiming for the top of the range, to build back up. */
    DELOAD,

    /** Every set under the range, close to failure: less weight, back inside the range. */
    LOWER_WEIGHT,
}

/** A completed working set (warmups excluded); [rir] null = not given. */
data class SetResult(val weightMilli: Long, val reps: Int, val rir: Int? = null)

/**
 * [weightHundredths] is in the user's unit; null for [SuggestionType.NO_HISTORY].
 * [sessionsAtWeight]: consecutive latest workouts at the current weight.
 */
data class Suggestion(
    val type: SuggestionType,
    val weightHundredths: Long?,
    val reps: Int,
    val sessionsAtWeight: Int = 0,
)

object Progression {
    const val LOOKBACK = 6
    private const val PLATEAU_AFTER = 2
    private const val DELOAD_AFTER = 4

    /** This many reps left on every set: too light. */
    private const val EASY_RIR = 4

    /** At most this many left on every set, all under the range: too heavy. */
    private const val HARD_RIR = 1

    /** Reps to keep in reserve after a jump measured by RIR. */
    internal const val RESERVE = 2

    /** Estimates further from failure are guesses: more than this counts as this. */
    private const val MAX_COUNTED_RIR = 4

    /**
     * [sessions]: working sets of the latest workouts, newest first. [repsMin]..[repsMax] is the
     * rep range (equal for a single target).
     */
    fun suggest(sessions: List<List<SetResult>>, targetSets: Int, repsMin: Int, repsMax: Int, unit: WeightUnit): Suggestion {
        require(repsMin in 1..repsMax) { "Invalid rep range $repsMin-$repsMax" }
        val history = sessions.filter { it.isNotEmpty() }.take(LOOKBACK)
            .map { sets -> sets.map { Set(unit.fromMilli(it.weightMilli), it.reps, it.rir) } }
        return suggestHundredths(history, targetSets, repsMin, repsMax, unit.progressionIncrement)
    }

    private data class Set(val weight: Long, val reps: Int, val rir: Int?) {
        val countedRir: Int get() = countedRir(rir)
    }

    internal fun countedRir(rir: Int?): Int = minOf(rir ?: 0, MAX_COUNTED_RIR)

    private fun suggestHundredths(history: List<List<Set>>, targetSets: Int, repsMin: Int, repsMax: Int, step: Long): Suggestion {
        if (history.isEmpty()) return Suggestion(SuggestionType.NO_HISTORY, null, repsMin)

        val last = history.first()
        val weight = top(last)
        val weakest = weakest(last)
        val reachedTop = last.size >= targetSets && weakest >= repsMax
        val atWeight = history.takeWhile { top(it) == weight }
        val sessionsAtWeight = atWeight.size

        if (weight == 0L) {
            return if (reachedTop) Suggestion(SuggestionType.INCREASE_REPS, 0, weakest + 1, sessionsAtWeight)
            else Suggestion(SuggestionType.HOLD_WEIGHT, 0, minOf(repsMax, weakest + 1), sessionsAtWeight)
        }

        val tooEasy = last.size >= targetSets && weakest >= repsMin && last.all { it.rir != null && it.rir >= EASY_RIR }
        if (reachedTop || tooEasy) {
            if (history.size > 1 && top(history[1]) > weight && fellShort(history[1], targetSets, repsMin)) {
                return Suggestion(SuggestionType.BUILD_REPS, weight, weakest + 1, sessionsAtWeight)
            }
            val heavierFailed = history.any { top(it) > weight && fellShort(it, targetSets, repsMin) }
            val jumps = if (heavierFailed) 1 else jumps(last, weight, repsMin, step)
            return Suggestion(SuggestionType.INCREASE_WEIGHT, weight + jumps * step, repsMin, sessionsAtWeight)
        }

        if (last.size > 1 && last.all { it.reps < repsMin && it.rir != null && it.rir <= HARD_RIR }) {
            return Suggestion(SuggestionType.LOWER_WEIGHT, lower(last, weight, repsMin, step), repsMin, sessionsAtWeight)
        }

        val sinceBest = workoutsSinceBest(atWeight)
        if (sinceBest >= DELOAD_AFTER) {
            return Suggestion(SuggestionType.DELOAD, deload(weight, step), repsMax, sessionsAtWeight)
        }
        val nextReps = minOf(repsMax, weakest + 1)
        val type = if (sinceBest >= PLATEAU_AFTER) SuggestionType.PLATEAU else SuggestionType.HOLD_WEIGHT
        return Suggestion(type, weight, nextReps, sessionsAtWeight)
    }

    /** Epley: the weight for n reps is w (30 + r) / (30 + n). At least one increment, at most 10%. */
    private fun jumps(sets: List<Set>, weight: Long, repsMin: Int, step: Long): Long {
        val byStrength = sets.maxOf {
            val goal = 30L + repsMin + if (it.rir == null) 0 else RESERVE
            val room = it.weight * (30 + it.reps + it.countedRir) - weight * goal
            if (room <= 0) 0 else room / (step * goal)
        }
        val cap = maxOf(1, weight / (10 * step))
        return maxOf(1, minOf(byStrength, cap))
    }

    /** What the best set allows at the bottom of the range with some reserve: 1 increment to about 10% less. */
    private fun lower(sets: List<Set>, weight: Long, repsMin: Int, step: Long): Long {
        val allowed = sets.maxOf { it.weight * (30 + it.reps + it.countedRir) / (30 + repsMin + RESERVE) / step * step }
        return maxOf(deload(weight, step), maxOf(0, minOf(allowed, weight - step)))
    }

    /** About 90%, on the increment grid, at least one increment lower, never negative. */
    internal fun deload(weight: Long, step: Long): Long =
        maxOf(0, minOf((weight * 9 + 5 * step) / (10 * step) * step, weight - step))

    /** Newer workouts (at this weight) after the oldest one with the best total reps. */
    private fun workoutsSinceBest(atWeight: List<List<Set>>): Int {
        var best = -1
        var index = 0
        atWeight.forEachIndexed { i, sets ->
            val total = sets.sumOf { it.reps }
            if (total >= best) {
                best = total
                index = i
            }
        }
        return index
    }

    private fun fellShort(sets: List<Set>, targetSets: Int, repsMin: Int) = sets.size < targetSets || weakest(sets) < repsMin

    private fun top(sets: List<Set>) = sets.maxOf { it.weight }

    private fun weakest(sets: List<Set>) = sets.minOf { it.reps }

    /**
     * Provisional estimated 1RM (Epley: weight x (1 + reps / 30)), kg x 1000. The server's value
     * (synced personal records) replaces it; this one is shown only until then.
     */
    fun epleyMilli(weightMilli: Long, reps: Int): Long =
        if (reps == 1) weightMilli else (weightMilli * (30 + reps) * 2 + 30) / 60
}
