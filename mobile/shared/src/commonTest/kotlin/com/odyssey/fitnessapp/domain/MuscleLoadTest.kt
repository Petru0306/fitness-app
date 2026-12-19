package com.odyssey.fitnessapp.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MuscleLoadTest {
    private val bench = ExerciseProfile("strength", "compound", "barbell", listOf("chest"), "chest", listOf("shoulders", "triceps"))

    @Test
    fun primaryMusclesCountWholeSetsSecondaryOnesHalf() {
        val pushdown = ExerciseProfile("strength", "isolation", "cable", listOf("triceps"), "triceps")
        val load = MuscleLoad.of(listOf(bench to 3, pushdown to 2))
        assertEquals(mapOf("chest" to 6, "shoulders" to 3, "triceps" to 7), load.halfSets)
        assertEquals(listOf("triceps", "chest", "shoulders"), load.ranked.map { it.first })
    }

    @Test
    fun customExercisesCountForTheirGroup() =
        assertEquals(mapOf("lats" to 4, "middle_back" to 4), MuscleLoad.of(listOf(ExerciseProfile(muscleGroup = "back") to 2)).halfSets)

    @Test
    fun stretchingCardioAndExercisesWithoutSetsDontCount() = assertTrue(
        MuscleLoad.of(listOf(bench to 0, bench.copy(category = "stretching") to 3, bench.copy(category = "cardio") to 1)).isEmpty,
    )

    @Test
    fun levelsFollowTheScale() {
        val load = MuscleLoad(mapOf("a" to 1, "b" to 2, "c" to 9, "d" to 10, "e" to 20, "f" to 40))
        assertEquals(listOf(0, 1, 1, 1, 2, 3, 4), listOf("none", "a", "b", "c", "d", "e", "f").map { load.level(it, MuscleLoad.Scale.WEEK) })
        assertEquals(3, load.level("d", MuscleLoad.Scale.WORKOUT))
    }
}
