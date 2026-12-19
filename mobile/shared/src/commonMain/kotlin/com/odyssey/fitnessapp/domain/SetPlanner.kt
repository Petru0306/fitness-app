package com.odyssey.fitnessapp.domain

/**
 * What one coming set aims for. [weightHundredths] (the user's unit) null: nothing to go by yet.
 * [rir]: reps to leave in reserve; null when none is proposed. [last]: the same set last time.
 */
data class SetTarget(val weightHundredths: Long?, val reps: Int, val rir: Int?, val last: SetResult?)

/**
 * Turns the suggestion for an exercise ([Progression], per workout) into a target per set, and keeps
 * it in step with what is lifted today. Phone only.
 *
 * - Muscle and general training: the same weight on every set. Holding a weight means matching last
 *   time set by set, with one more rep on the weakest.
 * - Strength, on the big barbell lifts: one top set, then lighter sets sized by how it went.
 * - A weight chosen today wins over the plan. One bad set changes nothing; two in a row under the
 *   range take about 10% off the rest.
 */
object SetPlanner {
    /**
     * [suggestion] null: suggestions are off, rows repeat last time. [held]: reps are seconds.
     * [last] and [done]: working sets of the last workout and of this one, in order.
     */
    data class Request(
        val profile: ExerciseProfile,
        val training: TrainingProfile?,
        val unit: WeightUnit,
        val plannedSets: Int,
        val repsMin: Int,
        val repsMax: Int,
        val held: Boolean,
        val suggestion: Suggestion?,
        val last: List<SetResult>,
        val done: List<SetResult>,
    )

    private const val HOLD_STEP = 5
    private const val WARMUP_REPS = 10

    /** Targets of the sets still to do, the next one first; one extra set once the plan is done. */
    fun plan(r: Request): List<SetTarget> {
        val count = maxOf(1, r.plannedSets - r.done.size)
        return List(count) { target(r, r.done.size + it) }
    }

    /** A warm-up before [workingHundredths]: half of it, on the increment grid. */
    fun warmup(workingHundredths: Long?, unit: WeightUnit): Pair<Long?, Int> {
        val step = unit.progressionIncrement
        return workingHundredths?.let { it / 2 / step * step } to WARMUP_REPS
    }

    private fun target(r: Request, index: Int): SetTarget {
        val last = r.last.getOrNull(index)
        val suggestion = r.suggestion
        if (suggestion == null) {
            val like = last ?: r.last.lastOrNull()
            val weight = r.done.lastOrNull() ?: like
            val hundredths = weight?.let { r.unit.fromMilli(it.weightMilli) } ?: if (r.profile.equipment == "body_only") 0L else null
            return SetTarget(hundredths, like?.reps ?: r.repsMin, null, last)
        }
        if (r.held) {
            val before = (last ?: r.last.lastOrNull())?.reps
            val seconds = if (before == null) r.repsMin else (before + HOLD_STEP) / HOLD_STEP * HOLD_STEP
            return SetTarget(weight(r, index, false), seconds, null, last)
        }
        val topSet = hasTopSet(r)
        val weight = weight(r, index, topSet)
        return SetTarget(weight, reps(r, suggestion, index, weight, topSet, last), rir(r, suggestion, index, topSet), last)
    }

    fun hasTopSet(r: Request): Boolean =
        r.training?.focus == TrainingFocus.STRENGTH && r.plannedSets >= 3 &&
            TrainingGuidance.kind(r.profile) in setOf(ExerciseKind.HEAVY_COMPOUND, ExerciseKind.POWER)

    private fun weight(r: Request, index: Int, topSet: Boolean): Long? {
        val step = r.unit.progressionIncrement
        val done = r.done.map { r.unit.fromMilli(it.weightMilli) }
        // Done with the body alone: nothing to choose the first time.
        val start = r.suggestion?.weightHundredths ?: if (r.profile.equipment == "body_only") 0L else null
        if (topSet && index > 0 && done.size < 2) {
            val top = done.firstOrNull() ?: start ?: return null
            return if (top == 0L) 0 else backOff(top, r.done.firstOrNull(), r, step)
        }
        val current = done.lastOrNull() ?: return start
        val lastTwo = r.done.takeLast(2)
        val struggling = lastTwo.size == 2 && current > 0 && lastTwo.all { it.reps < r.repsMin } &&
            lastTwo[0].weightMilli == lastTwo[1].weightMilli
        return if (struggling) Progression.deload(current, step) else current
    }

    /**
     * The sets after a top set: what its estimated 1RM (Epley, with the reps left) allows for the top
     * of the range with some reserve, between 80% and 95% of it; 90% if its effort isn't known.
     */
    private fun backOff(top: Long, set: SetResult?, r: Request, step: Long): Long {
        if (set?.rir == null) return Progression.deload(top, step)
        val allowed = top * (30 + set.reps + Progression.countedRir(set.rir)) / (30 + r.repsMax + Progression.RESERVE)
        val bounded = allowed.coerceIn(top * 80 / 100, top * 95 / 100)
        return (bounded / step * step).coerceAtMost(top - step).coerceAtLeast(0)
    }

    private fun reps(r: Request, s: Suggestion, index: Int, weight: Long?, topSet: Boolean, last: SetResult?): Int {
        if (topSet && index > 0) return r.repsMax
        val planned = s.weightHundredths
        return when {
            planned == null -> r.done.lastOrNull()?.reps?.coerceIn(r.repsMin, r.repsMax) ?: r.repsMin
            weight != null && weight > planned -> r.repsMin
            weight != null && weight < planned -> r.repsMax
            s.type == SuggestionType.HOLD_WEIGHT || s.type == SuggestionType.PLATEAU ->
                maxOf(s.reps, minOf(last?.reps ?: 0, r.repsMax))
            else -> s.reps
        }
    }

    /** How close to failure: closer for muscle and small lifts, further for beginners and lighter sets. */
    private fun rir(r: Request, s: Suggestion, index: Int, topSet: Boolean): Int {
        if (s.type == SuggestionType.DELOAD) return 4
        val bigLift = TrainingGuidance.kind(r.profile) in
            setOf(ExerciseKind.POWER, ExerciseKind.HEAVY_COMPOUND, ExerciseKind.COMPOUND, ExerciseKind.PLYOMETRIC)
        val base = when (r.training?.focus) {
            TrainingFocus.HYPERTROPHY -> (if (bigLift) 2 else 1) - (if (index >= r.plannedSets - 1) 1 else 0)
            TrainingFocus.STRENGTH -> if (topSet && index > 0) 3 else 2
            TrainingFocus.HYBRID -> 3
            TrainingFocus.GENERAL, null -> 2
        }
        return base + if (r.training?.experience == Experience.BEGINNER) 1 else 0
    }
}
