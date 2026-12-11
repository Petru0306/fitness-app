package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.ui.components.ExerciseSearchIndex
import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseSearchTest {
    private val index = ExerciseSearchIndex(
        listOf(
            MuscleGroupSection("g-chest", "chest", listOf(
                LibraryExercise("bench", "Barbell Bench Press - Medium Grip", false, "barbell", primaryMuscles = listOf("chest")),
                LibraryExercise("db-bench", "Dumbbell Bench Press", false, "dumbbell", primaryMuscles = listOf("chest")),
                LibraryExercise("incline", "Incline Dumbbell Press", false, "dumbbell", primaryMuscles = listOf("chest")),
                LibraryExercise("pushup", "Pushups", false, "body_only", primaryMuscles = listOf("chest")),
            )),
            MuscleGroupSection("g-legs", "legs", listOf(
                LibraryExercise("squat", "Barbell Squat", false, "barbell", primaryMuscles = listOf("quadriceps")),
                LibraryExercise("rdl", "Romanian Deadlift", false, "barbell", primaryMuscles = listOf("hamstrings")),
                LibraryExercise("lunge", "Dumbbell Lunges", false, "dumbbell", primaryMuscles = listOf("quadriceps")),
            )),
            MuscleGroupSection("g-glutes", "glutes", listOf(
                LibraryExercise("thrust", "Barbell Hip Thrust", false, "barbell", primaryMuscles = listOf("glutes")),
            )),
            MuscleGroupSection("g-back", "back", listOf(
                LibraryExercise("mine", "Ramat la aparat", true),
            )),
        ),
    )

    private fun ids(query: String) = index.filter(query).flatMap { s -> s.exercises.map { it.id } }.toSet()

    @Test
    fun englishNamesStillWork() = assertEquals(setOf("squat"), ids("squat"))

    @Test
    fun romanianMovementNamesFindTheEnglishExercises() {
        assertEquals(setOf("squat"), ids("genuflexiuni"))
        assertEquals(setOf("rdl"), ids("îndreptări românești"))
        assertEquals(setOf("lunge"), ids("fandări"))
        assertEquals(setOf("pushup"), ids("flotări"))
    }

    @Test
    fun everyWordMustMatchAndSmallWordsAreIgnored() {
        assertEquals(setOf("db-bench", "incline"), ids("împins cu gantere"))
        assertEquals(setOf("incline"), ids("impins inclinat gantere"))
        assertEquals(setOf("bench"), ids("împins la piept cu bară"))
    }

    @Test
    fun muscleGroupsMusclesAndEquipmentAreSearchableInRomanian() {
        assertEquals(setOf("thrust"), ids("fesieri"))
        assertEquals(setOf("squat", "lunge"), ids("cvadriceps"))
        assertEquals(setOf("bench", "squat", "rdl", "thrust"), ids("bară"))
        assertEquals(setOf("pushup"), ids("greutatea corpului"))
    }

    @Test
    fun aWordBeingTypedMatchesTheStartOfATerm() = assertEquals(setOf("squat"), ids("genu"))

    @Test
    fun customExercisesAreFoundByTheirOwnName() = assertEquals(setOf("mine"), ids("ramat aparat"))

    @Test
    fun emptyQueryKeepsEverything() = assertEquals(9, ids("  la ").size)
}
