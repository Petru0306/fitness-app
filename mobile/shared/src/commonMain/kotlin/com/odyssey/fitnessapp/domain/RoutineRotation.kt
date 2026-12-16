package com.odyssey.fitnessapp.domain

import kotlin.time.Instant

/**
 * Which routine comes next, for the "start" card on the home screen: the one after the routine
 * done most recently, in list order (after the last one, back to the first). With nothing done
 * yet, the first routine. With a split (Upper A / Lower A / Upper B / Lower B) this follows the
 * rotation without the user keeping track of it. Free workouts and deleted routines don't count.
 */
object RoutineRotation {
    fun next(routineIds: List<String>, lastDone: Map<String, Instant>): String? {
        if (routineIds.isEmpty()) return null
        val latest = routineIds.indices
            .filter { routineIds[it] in lastDone }
            .maxByOrNull { lastDone.getValue(routineIds[it]) }
            ?: return routineIds.first()
        return routineIds[(latest + 1) % routineIds.size]
    }
}
