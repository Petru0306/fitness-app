package com.odyssey.fitnessapp.domain

/** What planning needs of a library exercise. [equipment] null: none needed. */
data class PlanExercise(
    val id: String,
    val name: String,
    val equipment: String?,
    val category: String? = null,
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
)

data class PlannedExercise(val exercise: PlanExercise, val sets: Int, val repsMin: Int, val repsMax: Int) {
    val heldSeconds: Boolean get() = exercise.name in SplitCatalog.held
}

/** [skipped]: slots left out because nothing the user can do replaces them. */
data class PlannedDay(val name: String, val exercises: List<PlannedExercise>, val skipped: Int)

data class PlannedSplit(val template: SplitTemplate, val days: List<PlannedDay>) {
    /** Every day is still a workout, and the heavy lifts of a strength split are the real ones. */
    val fits: Boolean
        get() = days.size == template.days.size && days.all { it.exercises.size >= SplitPlanner.MIN_EXERCISES } &&
            (!template.strength || days.zip(template.days).all { (day, from) -> day.exercises.first().exercise.name == from.slots.first().exercise })
}

/**
 * Fits a ready-made split to the user's answers: equipment picks the exercises, the time per
 * workout their number, focus, experience and priority muscles the sets. Pure; the result is only
 * a proposal until the user takes it.
 */
object SplitPlanner {
    const val MIN_EXERCISES = 3
    private const val MIN_SETS = 2
    private const val SHORT_MINUTES = 45
    private const val LONG_MINUTES = 75

    /** Extra weekly sets for a priority muscle, at most one per exercise. */
    private const val PRIORITY_SETS = 3

    fun plan(template: SplitTemplate, library: Map<String, PlanExercise>, profile: TrainingProfile): PlannedSplit {
        val days = template.days.map { day ->
            val used = mutableSetOf<String>()
            val chosen = day.slots.mapNotNull { slot -> choose(slot, library, profile, used)?.also { used += it.exercise.name } }
            PlannedDay(day.name, fitTime(chosen, profile).map { it.copy(sets = baseSets(it.sets, profile)) }, day.slots.size - chosen.size)
        }.filter { it.exercises.isNotEmpty() }
        return PlannedSplit(template, withPriorities(days, profile.priorityMuscles))
    }

    /**
     * The split to propose: by days per week and focus, as long as the equipment can carry it;
     * otherwise full body, which needs the least. Null until the days are known, or if not even
     * that fits.
     */
    fun recommend(library: Map<String, PlanExercise>, profile: TrainingProfile): PlannedSplit? {
        val days = profile.daysPerWeek ?: return null
        val byDays = when {
            days <= 2 -> SplitCatalog.fullBody2
            days == 3 -> SplitCatalog.fullBody3
            days == 4 -> SplitCatalog.upperLower
            days == 5 -> SplitCatalog.upperLowerPpl
            else -> SplitCatalog.pushPullLegs
        }
        val strength = when (days.takeIf { profile.focus == TrainingFocus.STRENGTH }) {
            3 -> SplitCatalog.strength3
            4 -> SplitCatalog.strength4
            else -> null
        }
        val fullBody = if (days <= 2) SplitCatalog.fullBody2 else SplitCatalog.fullBody3
        return listOfNotNull(strength, byDays, fullBody).asSequence()
            .map { plan(it, library, profile) }
            .firstOrNull { it.fits }
    }

    private fun choose(slot: SplitSlot, library: Map<String, PlanExercise>, profile: TrainingProfile, used: Set<String>): PlannedExercise? {
        val experience = profile.experience ?: Experience.INTERMEDIATE
        val first = Alternative(slot.exercise, from = SplitCatalog.firstChoiceFrom[slot.exercise] ?: Experience.BEGINNER)
        return (listOf(first) + SplitCatalog.alternatives[slot.exercise].orEmpty()).firstNotNullOfOrNull { option ->
            val exercise = library[option.exercise] ?: return@firstNotNullOfOrNull null
            if (option.exercise in used || experience < option.from || !available(exercise, profile)) return@firstNotNullOfOrNull null
            PlannedExercise(exercise, slot.sets, option.reps?.first ?: slot.repsMin, option.reps?.last ?: slot.repsMax)
        }
    }

    /** No equipment answered: a usual gym, rather than nothing at all. */
    private fun available(exercise: PlanExercise, profile: TrainingProfile): Boolean {
        val has = profile.equipment.ifEmpty { TrainingProfileRules.usualEquipment(GymType.COMMERCIAL) }
        return when (exercise.name) {
            in SplitCatalog.hanging -> TrainingProfileRules.PULL_UP_BAR in has
            SplitCatalog.INVERTED_ROW -> TrainingProfileRules.PULL_UP_BAR in has || "barbell" in has
            else -> exercise.equipment == null || exercise.equipment == TrainingProfileRules.BODY_ONLY || exercise.equipment in has
        }
    }

    /** Short workouts lose the last exercises (accessories), long ones gain a set on the first two. */
    private fun fitTime(exercises: List<PlannedExercise>, profile: TrainingProfile): List<PlannedExercise> {
        val minutes = profile.sessionMinutes ?: return exercises
        return when {
            minutes < SHORT_MINUTES -> exercises.take(4)
            minutes == SHORT_MINUTES -> exercises.take(5)
            minutes >= LONG_MINUTES -> exercises.mapIndexed { i, e -> if (i < 2) e.copy(sets = e.sets + 1) else e }
            else -> exercises
        }
    }

    /** One set less when starting out, or when another sport takes its share of the recovery. */
    private fun baseSets(sets: Int, profile: TrainingProfile): Int {
        val less = profile.experience == Experience.BEGINNER || profile.focus == TrainingFocus.HYBRID
        return if (less) maxOf(MIN_SETS, sets - 1) else sets
    }

    private fun withPriorities(days: List<PlannedDay>, muscles: Set<String>): List<PlannedDay> {
        if (muscles.isEmpty()) return days
        val left = muscles.associateWithTo(mutableMapOf()) { PRIORITY_SETS }
        // One exercise from each day before a second from the same day: the extra work is spread over the week.
        val extra = mutableSetOf<Pair<Int, Int>>()
        val longest = days.maxOfOrNull { it.exercises.size } ?: 0
        muscles.forEach { muscle ->
            val byDay = days.mapIndexed { d, day -> day.exercises.indices.filter { muscle in day.exercises[it].exercise.primaryMuscles }.map { d to it } }
            for (round in 0 until longest) {
                byDay.mapNotNull { it.getOrNull(round) }.forEach { at ->
                    if (left.getValue(muscle) > 0 && extra.add(at)) left[muscle] = left.getValue(muscle) - 1
                }
            }
        }
        return days.mapIndexed { d, day ->
            day.copy(exercises = day.exercises.mapIndexed { i, e -> if (d to i in extra) e.copy(sets = e.sets + 1) else e })
        }
    }
}
