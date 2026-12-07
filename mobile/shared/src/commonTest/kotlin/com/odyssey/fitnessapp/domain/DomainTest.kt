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

class NutritionRulesTest {
    private val n = Nutrients(kcalX100 = 129_00, proteinX100 = 6_30, carbsX100 = 3_40, fatX100 = 10_00)

    @Test
    fun portionsScaleFromPer100Grams() {
        val p = NutritionRules.portion(150_00, n)
        kotlin.test.assertEquals(NutritionTotals(193_50, 9_45, 5_10, 15_00), p)
        // 33.33 g x 6.30 = 2.09979 g -> 2.10
        kotlin.test.assertEquals(2_10, NutritionRules.portion(33_33, n).proteinX100)
    }

    @Test
    fun totalsRoundOnceNotPerEntry() {
        // Three portions of 0.505 hundredths each: rounding each would give 3, the exact sum 1.515 gives 2.
        val tiny = Nutrients(0, 1_01, 0, 0)
        val total = NutritionRules.total(List(3) { 50L to tiny })
        kotlin.test.assertEquals(2, total.proteinX100) // 0.01515 -> 0.02
    }

    @Test
    fun theGoalInForceIsTheLatestStartedOnOrBeforeTheDay() {
        val goals = listOf(
            NutritionGoal(kotlinx.datetime.LocalDate(2026, 12, 5), 2000, 1, 1, 1),
            NutritionGoal(kotlinx.datetime.LocalDate(2026, 11, 1), 2500, 1, 1, 1),
        )
        kotlin.test.assertEquals(null, NutritionRules.goalFor(kotlinx.datetime.LocalDate(2026, 10, 31), goals))
        kotlin.test.assertEquals(2500, NutritionRules.goalFor(kotlinx.datetime.LocalDate(2026, 12, 4), goals)?.kcal)
        kotlin.test.assertEquals(2000, NutritionRules.goalFor(kotlinx.datetime.LocalDate(2026, 12, 5), goals)?.kcal)
    }

    @Test
    fun wholeNumbersRoundHalfUp() {
        kotlin.test.assertEquals("194", formatWhole(193_50))
        kotlin.test.assertEquals("193", formatWhole(193_49))
        kotlin.test.assertEquals("0", formatWhole(0))
    }
}
