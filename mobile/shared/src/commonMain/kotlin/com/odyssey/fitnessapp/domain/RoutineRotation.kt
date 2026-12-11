package com.odyssey.fitnessapp.domain

import kotlin.time.Instant

/**
 * Which routine comes next, for the "start" card on the home screen: one never done yet (in list
 * order), otherwise the one done longest ago. With a split (Upper A / Lower A / Upper B / Lower B)
 * this follows the rotation without the user keeping track of it.
 */
object RoutineRotation {
    fun next(routineIds: List<String>, lastDone: Map<String, Instant>): String? =
        routineIds.firstOrNull { it !in lastDone } ?: routineIds.minByOrNull { lastDone.getValue(it) }
}
