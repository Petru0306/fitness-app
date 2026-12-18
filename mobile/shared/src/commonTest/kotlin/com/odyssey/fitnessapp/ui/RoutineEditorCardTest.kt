package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.domain.Recommendation
import com.odyssey.fitnessapp.ui.routine.EditorExercise
import com.odyssey.fitnessapp.ui.routine.withRestored
import com.odyssey.fitnessapp.ui.routine.withSupersetToggled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The routine editor card: "Aplică" (shown only when a value is outside the recommendation) and the superset link. */
class RoutineEditorCardTest {
    /** 3–5 sets × 5–8 reps, ~3:00 rest: a heavy compound lift. */
    private val heavy = Recommendation(setsMin = 3, setsMax = 5, repsMin = 5, repsMax = 8, restSeconds = 180)

    private fun card(sets: String, repsMin: String, reps: String, rest: String = "", r: Recommendation? = heavy, id: String = "a") =
        EditorExercise(id, "ex-$id", "Squat", sets, repsMin, reps, rest, linkedToNext = false, recommendation = r)

    @Test
    fun valuesInsideTheRecommendationDontOfferToApplyIt() {
        assertFalse(card("3", "5", "8").departsFromRecommendation, "exactly the recommendation")
        assertFalse(card("3", "6", "8").departsFromRecommendation, "Squat 3 × 6–8 against 3–5 × 5–8: inside")
        assertFalse(card("5", "5", "7").departsFromRecommendation, "any sets and a narrower range inside")
        assertFalse(card("3", "6", "6").departsFromRecommendation, "a single target inside the range")
        assertFalse(card("3", "5", "8", rest = "150").departsFromRecommendation, "a fixed rest 30 s off ~3:00")
        assertFalse(card("3", "5", "8", rest = "210").departsFromRecommendation)
    }

    @Test
    fun anyValueOutsideTheRecommendationOffersToApplyIt() {
        assertTrue(card("2", "5", "8").departsFromRecommendation, "too few sets")
        assertTrue(card("6", "5", "8").departsFromRecommendation, "too many sets")
        assertTrue(card("3", "8", "10").departsFromRecommendation, "RDL 3 × 8–10 against 5–8: the top is above")
        assertTrue(card("3", "4", "8").departsFromRecommendation, "the bottom is below")
        assertTrue(card("3", "5", "8", rest = "120").departsFromRecommendation, "a fixed rest a minute short")
        assertTrue(card("3", "5", "8", rest = "211").departsFromRecommendation, "just past the tolerance")
    }

    @Test
    fun fieldsBeingTypedAndCardsWithoutARecommendationDontOfferIt() {
        assertFalse(card("", "5", "8").departsFromRecommendation, "sets being typed")
        assertFalse(card("3", "5", "").departsFromRecommendation, "the top being typed")
        assertFalse(card("1", "", "1", r = null).departsFromRecommendation, "nothing to apply without a recommendation")
    }

    @Test
    fun anEmptyMinimumIsASingleTarget() {
        val single = heavy.copy(repsMin = 10, repsMax = 10)
        assertFalse(card("3", "", "10", r = single).departsFromRecommendation)
        assertFalse(card("3", "10", "10", r = single).departsFromRecommendation)
        assertFalse(card("3", "", "8").departsFromRecommendation, "8 alone is inside 5–8")
        assertTrue(card("3", "", "12").departsFromRecommendation, "12 alone isn't")
        assertTrue(card("3", "", "12", r = single).departsFromRecommendation, "nor is it 10")
    }

    @Test
    fun applyingTakesTheRangeAndAutoRestAndKeepsSetsAlreadyInRange() {
        val applied = card("4", "6", "10", rest = "90").withRecommendation()
        assertEquals(listOf("4", "5", "8", ""), listOf(applied.sets, applied.repsMin, applied.reps, applied.rest))
        assertFalse(applied.departsFromRecommendation)

        assertEquals("4", card("2", "6", "10").withRecommendation().sets, "out of range: the routine default, the middle")
        assertEquals("", card("3", "6", "8", r = heavy.copy(repsMin = 12, repsMax = 12)).withRecommendation().repsMin, "single target")

        val free = card("2", "", "12", r = null)
        assertSame(free, free.withRecommendation())
    }

    @Test
    fun theSupersetLinkTogglesAndNeverHangsOffTheLastCard() {
        val list = listOf(card("3", "5", "8", id = "a"), card("3", "5", "8", id = "b"))
        val joined = list.withSupersetToggled(0)
        assertTrue(joined[0].linkedToNext)
        assertFalse(joined.withSupersetToggled(0)[0].linkedToNext, "toggling again separates them")
        assertSame(list, list.withSupersetToggled(1), "the last card has no next one")
        assertSame(list, list.withSupersetToggled(5))
    }

    @Test
    fun aRemovedCardComesBackInItsPlaceWithItsValuesAndSupersetLink() {
        val list = listOf(card("3", "5", "8", id = "a"), card("4", "6", "7", rest = "90", id = "b"), card("3", "5", "8", id = "c"))
            .withSupersetToggled(0)
        list.forEachIndexed { index, removed ->
            assertEquals(list, (list - removed).withRestored(removed, index))
        }
        assertEquals(listOf("a", "c"), list.take(1).withRestored(list[2], 2).map { it.id }, "the list got shorter meanwhile")
        assertSame(list, list.withRestored(list[1], 1), "already there")
    }
}
