package com.odyssey.fitnessapp.ui.workout

import com.odyssey.fitnessapp.data.repository.LoggedSet
import com.odyssey.fitnessapp.domain.WeightUnit

/** "80 × 8" (weight in the user's unit, no unit label); warmups marked. */
fun formatSet(set: LoggedSet, unit: WeightUnit): String =
    "${unit.format(set.weightMilli, withUnit = false)} × ${set.reps}" + if (set.warmup) " (Î)" else ""

/** "80 × 8, 80 × 8, 80 × 7 kg" */
fun formatSets(sets: List<LoggedSet>, unit: WeightUnit): String =
    sets.joinToString(", ") { formatSet(it, unit) } + " ${unit.label}"
