package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.data.repository.ExerciseGuide
import com.odyssey.fitnessapp.ui.components.exerciseFacts
import com.odyssey.fitnessapp.ui.components.exerciseOverline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The exercise page's header line and its table of named facts. */
class ExerciseGuideTest {
    private fun guide(
        equipment: String? = null,
        level: String? = null,
        category: String? = null,
        mechanic: String? = null,
        force: String? = null,
    ) = ExerciseGuide(equipment, level, category, mechanic, force, emptyList(), emptyList(), emptyList(), emptyList())

    @Test
    fun theOverlineIsTheMuscleGroupAndTheKindOfTraining() {
        assertEquals("Spate · Strongman", exerciseOverline("back", "strongman"))
        assertEquals("Spate", exerciseOverline("back", null))
        assertEquals("Strongman", exerciseOverline(null, "strongman"))
        assertNull(exerciseOverline(null, null))
    }

    @Test
    fun everyFactIsNamedAndTheCategoryStaysInTheOverline() {
        assertEquals(
            listOf(
                Strings.guideEquipment to "Altele",
                Strings.guideLevel to "Intermediar",
                Strings.guideMechanic to "Multiarticular",
                Strings.guideForce to "Tracțiune",
            ),
            exerciseFacts(guide("other", "intermediate", "strongman", "compound", "pull")),
        )
    }

    @Test
    fun unknownFactsAreLeftOut() {
        assertEquals(listOf(Strings.guideEquipment to "Gantere"), exerciseFacts(guide(equipment = "dumbbell")))
        assertEquals(emptyList(), exerciseFacts(guide(category = "strength")))
    }
}
