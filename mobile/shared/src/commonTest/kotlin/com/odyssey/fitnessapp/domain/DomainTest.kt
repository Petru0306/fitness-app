package com.odyssey.fitnessapp.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Same cases as the backend's WeightUnitTest / ProgressionServiceTest: both sides must agree. */
class WeightUnitTest {
    @Test
    fun valuesTypedInLbsComeBackExactly() {
        listOf("0", "2.5", "45", "135", "225", "225.5", "315.25", "1000", "1999.99", "0.01").forEach { typed ->
            val hundredths = parseHundredths(typed)!!
            assertEquals(hundredths, WeightUnit.LBS.fromMilli(WeightUnit.LBS.toMilli(hundredths)), typed)
        }
    }

    @Test
    fun valuesTypedInKgComeBackExactly() {
        listOf("0", "2.5", "102.25", "1999.99").forEach { typed ->
            val hundredths = parseHundredths(typed)!!
            assertEquals(hundredths, WeightUnit.KG.fromMilli(WeightUnit.KG.toMilli(hundredths)), typed)
        }
    }

    @Test
    fun conversionsRoundLikeTheServer() {
        assertEquals(45_359, WeightUnit.LBS.toMilli(10_000)) // 100 lbs -> 45.359 kg
        assertEquals(22_046, WeightUnit.LBS.fromMilli(100_000)) // 100 kg -> 220.46 lbs
        assertEquals(102_058, WeightUnit.LBS.toMilli(22_500)) // 225 lbs -> 102.058 kg
    }

    @Test
    fun parsingAcceptsCommaAndRejectsTooMuchPrecision() {
        assertEquals(8_250, parseHundredths("82,5"))
        assertEquals(50, parseHundredths(".5"))
        assertEquals(500, parseHundredths("5."))
        assertNull(parseHundredths("82.505"))
        assertNull(parseHundredths("-5"))
        assertNull(parseHundredths("abc"))
        assertNull(parseHundredths(""))
        assertNull(parseHundredths("."))
        assertNull(parseHundredths("1.2.3"))
    }

    @Test
    fun formatting() {
        assertEquals("82.5 kg", WeightUnit.KG.format(82_500))
        assertEquals("80", WeightUnit.KG.format(80_000, withUnit = false))
        assertEquals("102.25", formatHundredths(10_225))
        assertEquals("0.05", formatHundredths(5))
        assertEquals("225 lbs", WeightUnit.LBS.format(102_058))
    }
}

class ProgressionTest {
    /** "102.058" -> 102058: kg with up to 3 decimals, as stored. */
    private fun set(kg: String, reps: Int): SetResult {
        val whole = kg.substringBefore('.').toLong()
        val fraction = kg.substringAfter('.', "").padEnd(3, '0').toLong()
        return SetResult(whole * 1000 + fraction, reps)
    }

    @Test
    fun noHistorySuggestsTargetRepsWithoutWeight() {
        assertEquals(Suggestion(SuggestionType.NO_HISTORY, null, 8), Progression.suggest(emptyList(), 3, 8, WeightUnit.KG))
    }

    @Test
    fun allSetsAtTargetAddsKgIncrement() {
        val s = Progression.suggest(listOf(set("100", 5), set("100", 5), set("100", 6)), 3, 5, WeightUnit.KG)
        assertEquals(Suggestion(SuggestionType.INCREASE_WEIGHT, 10_250, 5), s)
    }

    @Test
    fun lbsUserGetsLbsIncrementOnDisplayedWeight() {
        val s = Progression.suggest(List(3) { set("102.058", 5) }, 3, 5, WeightUnit.LBS)
        assertEquals(Suggestion(SuggestionType.INCREASE_WEIGHT, 23_000, 5), s)
    }

    @Test
    fun missedRepsHoldsWeightAndAimsForOneMoreRepThanWeakestSet() {
        val s = Progression.suggest(listOf(set("100", 8), set("100", 6), set("100", 5)), 3, 8, WeightUnit.KG)
        assertEquals(Suggestion(SuggestionType.HOLD_WEIGHT, 10_000, 6), s)
    }

    @Test
    fun oneMoreRepIsCappedAtTarget() {
        val s = Progression.suggest(listOf(set("100", 8), set("100", 8), set("100", 7)), 3, 8, WeightUnit.KG)
        assertEquals(Suggestion(SuggestionType.HOLD_WEIGHT, 10_000, 8), s)
    }

    @Test
    fun fewerSetsThanTargetIsNotAchievedEvenIfRepsWereHit() {
        val s = Progression.suggest(listOf(set("100", 5), set("100", 5)), 3, 5, WeightUnit.KG)
        assertEquals(SuggestionType.HOLD_WEIGHT, s.type)
        assertEquals(10_000, s.weightHundredths)
    }

    @Test
    fun achievedBodyweightExerciseProgressesByReps() {
        val s = Progression.suggest(listOf(set("0", 10), set("0", 9), set("0", 10)), 3, 8, WeightUnit.KG)
        assertEquals(Suggestion(SuggestionType.INCREASE_REPS, 0, 10), s)
    }

    @Test
    fun epley() {
        assertEquals(116_667, Progression.epleyMilli(100_000, 5)) // matches the server's 116.667
        assertEquals(100_000, Progression.epleyMilli(100_000, 1))
    }
}

class RoutineRulesTest {
    @Test
    fun linkedRunsBecomeNumberedGroups() {
        assertEquals(listOf(1, 1, 1, null, 2, 2), RoutineRules.supersetGroups(listOf(true, true, false, false, true, false)))
        // A link on the last exercise has nothing to link to.
        assertEquals(listOf(null, null), RoutineRules.supersetGroups(listOf(false, true)))
        assertEquals(emptyList(), RoutineRules.supersetGroups(emptyList()))
    }

    @Test
    fun groupsTranslateBackToLinks() {
        val links = listOf(true, true, false, false, true, false)
        assertEquals(links, RoutineRules.linkedToNext(RoutineRules.supersetGroups(links)))
        assertEquals(listOf(false, false), RoutineRules.linkedToNext(listOf(1, 2)))
    }
}
