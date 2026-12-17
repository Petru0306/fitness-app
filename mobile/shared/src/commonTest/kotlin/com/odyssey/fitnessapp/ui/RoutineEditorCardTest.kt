package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.domain.Recommendation
import com.odyssey.fitnessapp.ui.routine.EditorExercise
import com.odyssey.fitnessapp.ui.routine.withSupersetToggled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The routine editor card: "Aplică" (shown only when it would change something) and the superset link. */
class RoutineEditorCardTest {
    /** 3–5 sets × 5–8 reps, ~3:00 rest: a heavy compound lift. */
    private val heavy = Recommendation(setsMin = 3, setsMax = 5, repsMin = 5, repsMax = 8, restSeconds = 180)

    private fun card(sets: String, repsMin: String, reps: String, rest: String = "", r: Recommendation? = heavy, id: String = "a") =
        EditorExercise(id, "ex-$id", "Squat", sets, repsMin, reps, rest, linkedToNext = false, recommendation = r)

    @Test
    fun followsTheRecommendationOnlyWithItsRangeAndAutomaticRest() {
        assertTrue(card("3", "5", "8").followsRecommendation)
        assertTrue(card("5", "5", "8").followsRecommendation, "any number of sets inside the range")
        assertFalse(card("2", "5", "8").followsRecommendation, "too few sets")
        assertFalse(card("3", "6", "8").followsRecommendation, "another rep range")
        assertFalse(card("3", "5", "8", rest = "120").followsRecommendation, "a fixed rest")
        assertFalse(card("", "5", "8").followsRecommendation, "a field being edited")
        assertTrue(card("1", "", "1", r = null).followsRecommendation, "nothing to apply without a recommendation")
    }

    @Test
    fun anEmptyMinimumIsASingleTarget() {
        val single = heavy.copy(repsMin = 10, repsMax = 10)
        assertTrue(card("3", "", "10", r = single).followsRecommendation)
        assertTrue(card("3", "10", "10", r = single).followsRecommendation)
        assertFalse(card("3", "", "8").followsRecommendation, "8 alone isn't 5–8")
    }

    @Test
    fun applyingTakesTheRangeAndAutoRestAndKeepsSetsAlreadyInRange() {
        val applied = card("4", "6", "10", rest = "90").withRecommendation()
        assertEquals(listOf("4", "5", "8", ""), listOf(applied.sets, applied.repsMin, applied.reps, applied.rest))
        assertTrue(applied.followsRecommendation)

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
}
