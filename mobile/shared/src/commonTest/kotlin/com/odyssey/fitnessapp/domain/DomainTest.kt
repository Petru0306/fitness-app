package com.odyssey.fitnessapp.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Same cases as the backend's WeightUnitTest / ProgressionRulesTest: both sides must agree. */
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

    @Test
    fun derivedWeightsHaveOneDecimal() {
        assertEquals("20.3", WeightUnit.KG.formatDerived(20_270, withUnit = false)) // 20.27 → 20.3
        assertEquals("85.5 kg", WeightUnit.KG.formatDerived(85_500))
        assertEquals("100", WeightUnit.KG.formatDerived(99_960, withUnit = false)) // 99.96 → 100.0 → "100"
        assertEquals("20.2", WeightUnit.KG.formatDerived(20_240, withUnit = false)) // 20.24 → 20.2
        assertEquals("225 lbs", WeightUnit.LBS.formatDerived(102_058))
    }
}

class ProgressionTest {
    /** One workout, every set at [kg] (kg with up to 3 decimals, as stored). */
    private fun workout(kg: String, vararg reps: Int): List<SetResult> {
        val whole = kg.substringBefore('.').toLong()
        val fraction = kg.substringAfter('.', "").padEnd(3, '0').toLong()
        return reps.map { SetResult(whole * 1000 + fraction, it) }
    }

    private fun suggest(vararg newestFirst: List<SetResult>, sets: Int = 3, min: Int, max: Int, unit: WeightUnit = WeightUnit.KG) =
        Progression.suggest(newestFirst.toList(), sets, min, max, unit)

    private fun assertSuggestion(s: Suggestion, type: SuggestionType, weight: Long?, reps: Int) {
        assertEquals(type, s.type)
        assertEquals(weight, s.weightHundredths)
        assertEquals(reps, s.reps)
    }

    @Test
    fun noHistoryAimsForTheBottomOfTheRangeWithoutWeight() =
        assertSuggestion(suggest(min = 8, max = 12), SuggestionType.NO_HISTORY, null, 8)

    @Test
    fun topOfASingleTargetAddsOneIncrement() =
        assertSuggestion(suggest(workout("100", 5, 5, 6), min = 5, max = 5), SuggestionType.INCREASE_WEIGHT, 10_250, 5)

    @Test
    fun lbsUseTheLbsIncrement() =
        // 225 lbs as stored in kg (3 decimals)
        assertSuggestion(suggest(workout("102.058", 5, 5, 5), min = 5, max = 5, unit = WeightUnit.LBS),
            SuggestionType.INCREASE_WEIGHT, 23_000, 5)

    @Test
    fun repsWellPastTheRangeMakeABiggerJumpBackToTheBottomOfTheRange() =
        assertSuggestion(suggest(workout("100", 9, 9, 9), min = 6, max = 8), SuggestionType.INCREASE_WEIGHT, 10_750, 6)

    @Test
    fun theJumpIsCappedAtTenPercent() =
        assertSuggestion(suggest(workout("100", 12, 12, 11), min = 6, max = 8), SuggestionType.INCREASE_WEIGHT, 11_000, 6)

    @Test
    fun insideTheRangeKeepsTheWeightAndAddsARepToTheWeakestSet() =
        assertSuggestion(suggest(workout("100", 10, 9, 8), min = 8, max = 12), SuggestionType.HOLD_WEIGHT, 10_000, 9)

    @Test
    fun theNextRepIsCappedAtTheTopOfTheRange() =
        assertSuggestion(suggest(workout("100", 12, 12, 11), min = 8, max = 12), SuggestionType.HOLD_WEIGHT, 10_000, 12)

    @Test
    fun fewerSetsThanTargetedIsNotTheTopOfTheRange() =
        assertSuggestion(suggest(workout("100", 5, 5), min = 5, max = 5), SuggestionType.HOLD_WEIGHT, 10_000, 5)

    @Test
    fun bodyweightProgressesByReps() =
        assertSuggestion(suggest(workout("0", 10, 9, 10), min = 8, max = 8), SuggestionType.INCREASE_REPS, 0, 10)

    @Test
    fun threeWorkoutsAtTheSameWeightWithoutANewBestIsAPlateau() {
        val s = suggest(workout("100", 8, 8, 8), workout("100", 8, 8, 8), workout("100", 8, 8, 8), min = 8, max = 10)
        assertSuggestion(s, SuggestionType.PLATEAU, 10_000, 9)
        assertEquals(3, s.sessionsAtWeight)
    }

    @Test
    fun stillAddingRepsAtTheSameWeightIsNotAPlateau() = assertSuggestion(
        suggest(workout("100", 9, 9, 8), workout("100", 8, 8, 8), workout("100", 8, 8, 7), min = 8, max = 10),
        SuggestionType.HOLD_WEIGHT, 10_000, 9,
    )

    @Test
    fun aWeightChangeStartsCountingAgain() {
        val s = suggest(workout("100", 8, 8, 8), workout("97.5", 8, 8, 8), workout("97.5", 8, 8, 8), min = 8, max = 10)
        assertSuggestion(s, SuggestionType.HOLD_WEIGHT, 10_000, 9)
        assertEquals(1, s.sessionsAtWeight)
    }

    @Test
    fun fiveWorkoutsStuckDeloadAboutTenPercentAimingForTheTop() = assertSuggestion(
        suggest(*Array(5) { workout("100", 8, 8, 8) }, min = 8, max = 10),
        SuggestionType.DELOAD, 9_000, 10,
    )

    @Test
    fun aDeloadOfALightWeightIsStillOneIncrementLower() = assertSuggestion(
        suggest(*Array(5) { workout("5", 8, 8) }, sets = 2, min = 8, max = 12),
        SuggestionType.DELOAD, 250, 12,
    )

    @Test
    fun afterAJumpThatWasTooBigBuildRepsAtTheLighterWeight() = assertSuggestion(
        suggest(workout("100", 10, 10, 10), workout("102.5", 7, 6, 6), min = 8, max = 10),
        SuggestionType.BUILD_REPS, 10_000, 11,
    )

    @Test
    fun aRecentFailedHeavierAttemptLimitsTheNextJumpToOneIncrement() = assertSuggestion(
        suggest(workout("100", 12, 12, 12), workout("100", 9, 9, 9), workout("102.5", 5, 5, 4), min = 6, max = 8),
        SuggestionType.INCREASE_WEIGHT, 10_250, 6,
    )

    @Test
    fun onlyTheLastSixWorkoutsCount() = assertSuggestion(
        suggest(
            workout("100", 9, 9, 9), workout("100", 8, 8, 8), workout("100", 8, 8, 8), workout("100", 8, 8, 8),
            workout("100", 8, 8, 8), workout("100", 8, 8, 8), workout("100", 10, 10, 10),
            min = 8, max = 12,
        ),
        SuggestionType.HOLD_WEIGHT, 10_000, 10,
    )

    @Test
    fun anInvalidRangeIsRefused() {
        assertFailsWith<IllegalArgumentException> { suggest(min = 10, max = 8) }
    }

    @Test
    fun epley() {
        assertEquals(116_667, Progression.epleyMilli(100_000, 5)) // matches the server's 116.667
        assertEquals(100_000, Progression.epleyMilli(100_000, 1))
    }
}

/** The RIR cases of ProgressionRulesTest. */
class ProgressionWithRirTest {
    private fun rated(vararg sets: Pair<Int, Int?>) = sets.map { (reps, rir) -> SetResult(100_000, reps, rir) }

    private fun check(last: List<SetResult>, min: Int, max: Int, type: SuggestionType, weight: Long, reps: Int) {
        val s = Progression.suggest(listOf(last), 3, min, max, WeightUnit.KG)
        assertEquals(Triple(type, weight, reps), Triple(s.type, s.weightHundredths, s.reps))
    }

    @Test
    fun setsFarFromFailureAddWeightBeforeTheTopOfTheRange() =
        check(rated(8 to 5, 8 to 4, 8 to 4), 8, 12, SuggestionType.INCREASE_WEIGHT, 10_500, 8)

    @Test
    fun oneHardOrUnratedSetIsNotTooEasy() {
        check(rated(8 to 5, 8 to 4, 8 to 3), 8, 12, SuggestionType.HOLD_WEIGHT, 10_000, 9)
        check(rated(8 to 5, 8 to 5, 8 to null), 8, 12, SuggestionType.HOLD_WEIGHT, 10_000, 9)
    }

    @Test
    fun theTopReachedAtFailureStillAddsOnlyOneIncrement() =
        check(rated(9 to 0, 9 to 0, 9 to 0), 6, 8, SuggestionType.INCREASE_WEIGHT, 10_250, 6)

    @Test
    fun theTopReachedWithRepsLeftJumpsFurther() =
        check(rated(8 to 3, 8 to 3, 8 to 3), 6, 8, SuggestionType.INCREASE_WEIGHT, 10_750, 6)

    @Test
    fun everySetUnderTheRangeNearFailureLowersTheWeight() {
        check(rated(7 to 1, 6 to 0, 5 to 0), 8, 12, SuggestionType.LOWER_WEIGHT, 9_500, 8)
        check(rated(3 to 0, 2 to 0), 8, 12, SuggestionType.LOWER_WEIGHT, 9_000, 8)
    }

    @Test
    fun underTheRangeWithoutRirOrAfterASingleSetKeepsTheWeight() {
        check(rated(7 to null, 6 to null, 5 to null), 8, 12, SuggestionType.HOLD_WEIGHT, 10_000, 6)
        check(rated(6 to 0), 8, 12, SuggestionType.HOLD_WEIGHT, 10_000, 7)
    }
}

class SetPlannerTest {
    private val bench = ExerciseProfile("strength", "compound", "barbell", listOf("chest"), "chest")
    private val curl = ExerciseProfile("strength", "isolation", "dumbbell", listOf("biceps"), "biceps")
    private val bulk = TrainingProfile(focus = TrainingFocus.HYPERTROPHY, experience = Experience.INTERMEDIATE)
    private val strong = bulk.copy(focus = TrainingFocus.STRENGTH)

    private fun set(kg: Int, reps: Int, rir: Int? = null) = SetResult(kg * 1000L, reps, rir)
    private fun plan(
        last: List<SetResult>, done: List<SetResult> = emptyList(), min: Int = 6, max: Int = 8, sets: Int = 3,
        profile: ExerciseProfile = bench, training: TrainingProfile? = bulk, suggest: Boolean = true, held: Boolean = false,
    ) = SetPlanner.plan(
        SetPlanner.Request(profile, training, WeightUnit.KG, sets, min, max, held,
            if (suggest) Progression.suggest(listOf(last), sets, min, max, WeightUnit.KG) else null, last, done)
    )
    private fun List<SetTarget>.weights() = map { it.weightHundredths }
    private fun List<SetTarget>.reps() = map { it.reps }
    private fun List<SetTarget>.rir() = map { it.rir }

    @Test
    fun aHeldWeightMatchesLastTimeAndRaisesOnlyTheWeakestSet() {
        val plan = plan(listOf(set(60, 8), set(60, 7), set(60, 6)))
        assertEquals(listOf<Long?>(6_000, 6_000, 6_000), plan.weights())
        assertEquals(listOf(8, 7, 7), plan.reps())
        assertEquals(listOf<Int?>(2, 2, 1), plan.rir())
        assertEquals(set(60, 7), plan[1].last)
    }

    @Test
    fun theFirstTimeHasNoWeightAndStartsAtTheBottomOfTheRange() {
        val plan = plan(emptyList())
        assertEquals(listOf<Long?>(null, null, null), plan.weights())
        assertEquals(listOf(6, 6, 6), plan.reps())
        // Then follows what was lifted.
        assertEquals(listOf<Long?>(5_000, 5_000), plan(emptyList(), listOf(set(50, 8))).weights())
    }

    @Test
    fun isolationGoesCloserToFailureAndBeginnersStayFurther() {
        val last = listOf(set(10, 10))
        assertEquals(listOf<Int?>(1, 1, 0), plan(last, profile = curl, min = 8, max = 12).rir())
        assertEquals(listOf<Int?>(3, 3, 2), plan(last, training = bulk.copy(experience = Experience.BEGINNER)).rir())
        assertEquals(listOf<Int?>(2, 2, 2), plan(last, training = null).rir())
    }

    @Test
    fun oneBadSetChangesNothingTwoLowerTheRest() {
        val last = listOf(set(100, 7), set(100, 7), set(100, 7))
        assertEquals(listOf<Long?>(10_000, 10_000), plan(last, listOf(set(100, 4, 0))).weights())
        assertEquals(listOf<Long?>(9_000), plan(last, listOf(set(100, 5), set(100, 4))).weights())
    }

    @Test
    fun aWeightChosenTodayIsKeptAndTheRepsFollowIt() {
        val last = listOf(set(60, 7), set(60, 7), set(60, 7))
        val heavier = plan(last, listOf(set(65, 6)))
        assertEquals(listOf<Long?>(6_500, 6_500), heavier.weights())
        assertEquals(listOf(6, 6), heavier.reps())
        assertEquals(listOf(8, 8), plan(last, listOf(set(50, 8))).reps())
    }

    @Test
    fun strengthIsATopSetThenLighterSetsSizedByIt() {
        val last = listOf(set(100, 4), set(90, 5), set(90, 5))
        val before = plan(last, min = 3, max = 5, training = strong)
        assertEquals(listOf<Long?>(10_000, 9_000, 9_000), before.weights())
        assertEquals(listOf(5, 5, 5), before.reps())
        assertEquals(listOf<Int?>(2, 3, 3), before.rir())
        // An easier top set leaves heavier back-offs, a hard one lighter; always under the top set.
        assertEquals(listOf<Long?>(9_500, 9_500), plan(last, listOf(set(100, 5, 4)), min = 3, max = 5, training = strong).weights())
        assertEquals(listOf<Long?>(9_000, 9_000), plan(last, listOf(set(100, 4, 0)), min = 3, max = 5, training = strong).weights())
        // Not for isolation work.
        assertEquals(listOf<Long?>(1_000, 1_000, 1_000), plan(listOf(set(10, 9)), profile = curl, min = 8, max = 12, training = strong).weights())
    }

    @Test
    fun withSuggestionsOffTheRowsSimplyRepeatLastTime() {
        val plan = plan(listOf(set(60, 8), set(55, 7)), suggest = false)
        assertEquals(listOf<Long?>(6_000, 5_500, 5_500), plan.weights())
        assertEquals(listOf(8, 7, 7), plan.reps())
        assertEquals(listOf<Int?>(null, null, null), plan.rir())
    }

    @Test
    fun aHeldExerciseGrowsByFiveSeconds() {
        val plan = plan(listOf(set(0, 40), set(0, 60)), min = 30, max = 60, sets = 2, held = true)
        assertEquals(listOf(45, 65), plan.reps())
        assertEquals(listOf<Int?>(null, null), plan.rir())
    }

    @Test
    fun extraSetsAfterThePlanStillHaveATarget() =
        assertEquals(1, plan(listOf(set(60, 8)), List(3) { set(60, 8) }).size)

    @Test
    fun aWarmupIsHalfTheWeight() {
        assertEquals(3_000L to 10, SetPlanner.warmup(6_000, WeightUnit.KG))
        assertEquals(null to 10, SetPlanner.warmup(null, WeightUnit.KG))
    }
}

class SmartRestTest {
    private val bench = ExerciseProfile("strength", "compound", "barbell", listOf("chest"), "chest")
    private val curl = ExerciseProfile("strength", "isolation", "dumbbell", listOf("biceps"), "biceps")

    @Test
    fun nearFailureStrengthAndFallingRepsRestLonger() {
        assertEquals(150, TrainingGuidance.restAfter(bench, 8, false))
        assertEquals(150, TrainingGuidance.restAfter(bench, 8, false, rir = 3))
        assertEquals(180, TrainingGuidance.restAfter(bench, 8, false, rir = 1))
        assertEquals(105, TrainingGuidance.restAfter(curl, 12, false, rir = 0))
        assertEquals(180, TrainingGuidance.restAfter(bench, 8, false, focus = TrainingFocus.STRENGTH))
        assertEquals(90, TrainingGuidance.restAfter(curl, 12, false, focus = TrainingFocus.STRENGTH))
        assertEquals(180, TrainingGuidance.restAfter(bench, 6, false, previousReps = 9))
        assertEquals(150, TrainingGuidance.restAfter(bench, 7, false, previousReps = 9))
        assertEquals(300, TrainingGuidance.restAfter(bench, 2, false, rir = 0, focus = TrainingFocus.STRENGTH, previousReps = 5))
        assertEquals(60, TrainingGuidance.restAfter(bench, 8, true, rir = 0, focus = TrainingFocus.STRENGTH))
    }
}

class TrainingGuidanceTest {
    private val squat = ExerciseProfile("strength", "compound", "barbell", listOf("quadriceps"), "legs")
    private val bench = ExerciseProfile("strength", "compound", "barbell", listOf("chest"), "chest")
    private val dumbbellPress = ExerciseProfile("strength", "compound", "dumbbell", listOf("shoulders"), "shoulders")
    private val curl = ExerciseProfile("strength", "isolation", "dumbbell", listOf("biceps"), "biceps")
    private val calfRaise = ExerciseProfile("strength", "isolation", "machine", listOf("calves"), "calves")
    private val deadlift = ExerciseProfile("powerlifting", "compound", "barbell", listOf("lower_back"), "back")

    @Test
    fun exercisesAreClassifiedFromTheLibraryData() {
        assertEquals(ExerciseKind.HEAVY_COMPOUND, TrainingGuidance.kind(squat))
        assertEquals(ExerciseKind.COMPOUND, TrainingGuidance.kind(dumbbellPress))
        assertEquals(ExerciseKind.ISOLATION, TrainingGuidance.kind(curl))
        assertEquals(ExerciseKind.SMALL_MUSCLE, TrainingGuidance.kind(calfRaise))
        assertEquals(ExerciseKind.POWER, TrainingGuidance.kind(deadlift))
        assertEquals(ExerciseKind.STRETCH, TrainingGuidance.kind(ExerciseProfile(category = "stretching")))
        // Custom exercises only have a muscle group.
        assertEquals(ExerciseKind.COMPOUND, TrainingGuidance.kind(ExerciseProfile(muscleGroup = "legs")))
        assertEquals(ExerciseKind.ISOLATION, TrainingGuidance.kind(ExerciseProfile(muscleGroup = "triceps")))
        assertEquals(ExerciseKind.CORE, TrainingGuidance.kind(ExerciseProfile(muscleGroup = "core")))
    }

    @Test
    fun heavierAndBiggerLiftsRestLonger() {
        // Heavy lower-body barbell lift: base 2:30 + 30 s.
        assertEquals(180, TrainingGuidance.restAfter(squat, reps = 8, warmup = false))
        assertEquals(210, TrainingGuidance.restAfter(squat, reps = 5, warmup = false))
        assertEquals(270, TrainingGuidance.restAfter(squat, reps = 3, warmup = false))
        assertEquals(150, TrainingGuidance.restAfter(bench, reps = 8, warmup = false))
        assertEquals(120, TrainingGuidance.restAfter(dumbbellPress, reps = 10, warmup = false))
        assertEquals(90, TrainingGuidance.restAfter(curl, reps = 12, warmup = false))
        assertEquals(60, TrainingGuidance.restAfter(curl, reps = 15, warmup = false))
        assertEquals(60, TrainingGuidance.restAfter(calfRaise, reps = 12, warmup = false))
        assertEquals(TrainingGuidance.MIN_REST, TrainingGuidance.restAfter(calfRaise, reps = 20, warmup = false))
        // A low-rep isolation set isn't a heavy compound set.
        assertEquals(90, TrainingGuidance.restAfter(curl, reps = 4, warmup = false))
    }

    @Test
    fun warmUpSetsRestBriefly() {
        assertEquals(60, TrainingGuidance.restAfter(squat, reps = 5, warmup = true))
        assertEquals(30, TrainingGuidance.restAfter(ExerciseProfile(category = "stretching"), reps = 1, warmup = true))
    }

    @Test
    fun recommendationsFollowTheKind() {
        assertEquals(Recommendation(3, 5, 5, 8, 180), TrainingGuidance.recommendation(squat))
        assertEquals(Recommendation(2, 4, 10, 15, 90), TrainingGuidance.recommendation(curl))
        assertEquals(3, TrainingGuidance.recommendation(curl)!!.defaultSets)
        assertEquals(true, TrainingGuidance.recommendation(ExerciseProfile(category = "stretching"))!!.holdSeconds)
        assertNull(TrainingGuidance.recommendation(ExerciseProfile(category = "cardio")))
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

class SuggestedMealTest {
    @Test
    fun theMealOfTheHour() {
        assertEquals(Meal.SNACK, Meal.suggestedAt(0, 30))
        assertEquals(Meal.SNACK, Meal.suggestedAt(3, 59))
        assertEquals(Meal.BREAKFAST, Meal.suggestedAt(4, 0))
        assertEquals(Meal.BREAKFAST, Meal.suggestedAt(10, 59))
        assertEquals(Meal.LUNCH, Meal.suggestedAt(11, 0))
        assertEquals(Meal.LUNCH, Meal.suggestedAt(15, 59))
        assertEquals(Meal.SNACK, Meal.suggestedAt(16, 0))
        assertEquals(Meal.SNACK, Meal.suggestedAt(17, 59))
        assertEquals(Meal.DINNER, Meal.suggestedAt(18, 0))
        assertEquals(Meal.DINNER, Meal.suggestedAt(21, 59))
        assertEquals(Meal.SNACK, Meal.suggestedAt(22, 0))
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

class JourneyTest {
    @Test
    fun beforeTheFirstWorkoutTheVoyageHasNotStarted() {
        val j = Journey(0)
        assertNull(j.current)
        assertEquals(JourneyStage.TROY, j.next)
        assertEquals(1, j.remaining)
        assertEquals(0f, j.progressToNext)
        assertNull(j.justReached)
    }

    @Test
    fun stagesAreReachedOnTheirExactWorkout() {
        assertEquals(JourneyStage.TROY, Journey(1).justReached)
        assertEquals(JourneyStage.CICONES, Journey(5).current)
        assertEquals(JourneyStage.CICONES, Journey(5).justReached)
        assertNull(Journey(6).justReached)
        assertEquals(JourneyStage.CICONES, Journey(9).current)
        assertEquals(JourneyStage.LOTUS_EATERS, Journey(9).next)
        assertEquals(1, Journey(9).remaining)
    }

    @Test
    fun progressIsMeasuredBetweenStages() {
        // Cyclops at 20, Aeolus at 30.
        assertEquals(0.5f, Journey(25).progressToNext)
        assertEquals(0f, Journey(20).progressToNext)
    }

    @Test
    fun homeIsTheEnd() {
        val j = Journey(300)
        assertEquals(JourneyStage.ITHACA, j.current)
        assertNull(j.next)
        assertEquals(true, j.home)
        assertEquals(1f, j.progressToNext)
        assertEquals(1f, j.overall)
        assertEquals(0, j.remaining)
    }

    @Test
    fun stagesGetFurtherApartAlongTheWay() {
        val gaps = JourneyStage.entries.zipWithNext { a, b -> b.workouts - a.workouts }
        assertEquals(gaps.sorted(), gaps)
    }
}

class RoutineRotationTest {
    private fun at(seconds: Long) = kotlin.time.Instant.fromEpochSeconds(seconds)

    @Test
    fun nothingDoneYetStartsWithTheFirst() =
        assertEquals("a", RoutineRotation.next(listOf("a", "b", "c"), emptyMap()))

    @Test
    fun theOneAfterTheLastDone() =
        assertEquals("c", RoutineRotation.next(listOf("a", "b", "c"), mapOf("a" to at(30), "b" to at(40))))

    @Test
    fun aRoutineNeverDoneIsNotJumpedTo() =
        assertEquals("b", RoutineRotation.next(listOf("a", "b", "c"), mapOf("a" to at(10))))

    @Test
    fun afterTheLastRoutineBackToTheFirst() =
        assertEquals("a", RoutineRotation.next(listOf("a", "b", "c"), mapOf("a" to at(10), "b" to at(20), "c" to at(30))))

    @Test
    fun deletedRoutinesAreIgnored() =
        assertEquals("b", RoutineRotation.next(listOf("a", "b"), mapOf("a" to at(10), "gone" to at(99))))

    @Test
    fun noRoutinesNoSuggestion() = assertNull(RoutineRotation.next(emptyList(), emptyMap()))
}
