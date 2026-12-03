package com.odyssey.fitnessapp.domain

/** Limits shared with the backend (SyncRoutine / SyncRoutineExercise / Routine.validate). */
object RoutineRules {
    const val MAX_NAME_LENGTH = 255
    const val MAX_EXERCISES = 100
    const val MAX_REST_SECONDS = 3600
    const val MAX_TARGET_SETS = 100
    const val MAX_TARGET_REPS = 1000
    const val DEFAULT_REST_SECONDS = 90

    /**
     * Superset groups from "linked to the next exercise" flags: each run of linked exercises
     * becomes one group (1, 2, ...), which keeps the backend's rules (≥ 2 adjacent members) true
     * by construction.
     */
    fun supersetGroups(linkedToNext: List<Boolean>): List<Int?> {
        val groups = MutableList<Int?>(linkedToNext.size) { null }
        var next = 1
        var i = 0
        while (i < linkedToNext.size) {
            if (linkedToNext[i] && i + 1 < linkedToNext.size) {
                val group = next++
                while (i < linkedToNext.size) {
                    groups[i] = group
                    if (!linkedToNext[i] || i + 1 == linkedToNext.size) break
                    i++
                }
            }
            i++
        }
        return groups
    }

    /** Inverse of [supersetGroups]: whether each exercise is in the same group as the next one. */
    fun linkedToNext(groups: List<Int?>): List<Boolean> =
        groups.mapIndexed { i, group -> group != null && i + 1 < groups.size && groups[i + 1] == group }
}
