package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.ui.components.MuscleGroupChip
import com.odyssey.fitnessapp.ui.components.exerciseSubtitle
import com.odyssey.fitnessapp.ui.components.filterByEquipment
import com.odyssey.fitnessapp.ui.components.filterByMuscleGroup
import com.odyssey.fitnessapp.ui.components.muscleGroupChips
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The filters of the Exercises tab and the picker: muscle-group chips, combined with equipment. */
class LibraryFilterTest {
    private fun ex(id: String, equipment: String? = null) = LibraryExercise(id, id, custom = false, equipment = equipment)

    private val library = listOf(
        MuscleGroupSection("chest", "chest", listOf(ex("bench", "barbell"), ex("fly", "dumbbell"))),
        MuscleGroupSection("neck", "neck", emptyList()),
        MuscleGroupSection("legs", "legs", listOf(ex("squat", "barbell"), ex("lunge", "dumbbell"))),
    )

    @Test
    fun chipsFollowTheListOrderAndSkipEmptyGroups() {
        assertEquals(listOf(MuscleGroupChip("chest", "chest"), MuscleGroupChip("legs", "legs")), library.muscleGroupChips())
    }

    @Test
    fun aMuscleGroupKeepsOnlyItsSectionAndNullKeepsAll() {
        assertEquals(listOf("legs"), library.filterByMuscleGroup("legs").map { it.muscleGroupId })
        assertSame(library, library.filterByMuscleGroup(null))
        assertTrue(library.filterByMuscleGroup("back").isEmpty(), "a group that isn't there: no results, not everything")
    }

    @Test
    fun groupAndEquipmentNarrowTogether() {
        val result = library.filterByMuscleGroup("legs").filterByEquipment("dumbbell")
        assertEquals(listOf("lunge"), result.flatMap { s -> s.exercises.map { it.id } })
        assertTrue(library.filterByMuscleGroup("chest").filterByEquipment("kettlebell").isEmpty())
    }

    @Test
    fun theSubtitleNamesTheMusclesOnceTheEquipmentIsFiltered() {
        val legs = library[2]
        val squat = LibraryExercise("squat", "Squat", custom = false, equipment = "barbell", primaryMuscles = listOf("quadriceps"))
        assertEquals(Strings.equipment("barbell"), exerciseSubtitle(squat, legs, equipmentFiltered = false))
        assertEquals(Strings.muscle("quadriceps"), exerciseSubtitle(squat, legs, equipmentFiltered = true), "every row would say Bară")
        assertEquals(Strings.muscleGroup("legs"), exerciseSubtitle(squat.copy(primaryMuscles = emptyList()), legs, equipmentFiltered = true))
        assertEquals(Strings.custom, exerciseSubtitle(squat.copy(custom = true), legs, equipmentFiltered = true))
    }

    @Test
    fun theResultCountIsPlural() {
        assertEquals("1 exercițiu", Strings.exerciseCount(1))
        assertEquals("12 exerciții", Strings.exerciseCount(12))
        assertEquals("880 de exerciții", Strings.exerciseCount(880))
    }
}
