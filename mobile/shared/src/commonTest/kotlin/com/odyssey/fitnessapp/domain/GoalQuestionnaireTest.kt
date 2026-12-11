package com.odyssey.fitnessapp.domain

import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

class GoalQuestionnaireTest {
    private val now = Instant.parse("2026-12-11T18:00:00Z")

    @Test
    fun paceIsAskedOnlyForAGoalThatChangesWeight() {
        val R = GoalQuestionnaireRules
        assertTrue(GoalStep.PACE in R.steps(GoalAnswers(goal = BodyGoal.LOSE_FAT)))
        assertTrue(GoalStep.PACE in R.steps(GoalAnswers(goal = BodyGoal.BUILD_MUSCLE)))
        assertFalse(GoalStep.PACE in R.steps(GoalAnswers(goal = BodyGoal.MAINTAIN)))
        assertFalse(GoalStep.PACE in R.steps(GoalAnswers(goal = BodyGoal.RECOMP)))
        // Left to the coach: it chooses the pace too.
        assertFalse(GoalStep.PACE in R.steps(GoalAnswers(decideForMe = true, description = "x")))
    }

    @Test
    fun theGoalStepNeedsAGoalOrADescriptionForTheCoach() {
        val R = GoalQuestionnaireRules
        assertFalse(R.canContinue(GoalStep.GOAL, GoalAnswers()))
        assertTrue(R.canContinue(GoalStep.GOAL, GoalAnswers(goal = BodyGoal.MAINTAIN)))
        assertFalse(R.canContinue(GoalStep.GOAL, GoalAnswers(decideForMe = true, description = "  ")))
        assertTrue(R.canContinue(GoalStep.GOAL, GoalAnswers(decideForMe = true, description = "definit")))
    }

    @Test
    fun theBodyStepChecksTheServersRanges() {
        val ok = GoalAnswers(sex = Sex.FEMALE, age = 28, heightCm = 168.0, weightKg = 64.5)
        assertTrue(GoalQuestionnaireRules.canContinue(GoalStep.BODY, ok))
        assertFalse(GoalQuestionnaireRules.canContinue(GoalStep.BODY, ok.copy(age = 12)))
        assertFalse(GoalQuestionnaireRules.canContinue(GoalStep.BODY, ok.copy(heightCm = 68.0)))
        assertFalse(GoalQuestionnaireRules.canContinue(GoalStep.BODY, ok.copy(weightKg = null)))
    }

    @Test
    fun trainingComesFromTheLastFourWeeks() {
        fun workout(daysAgo: Int, minutes: Int) = (now - daysAgo.days).let { it to it + minutes.minutes }
        val history = listOf(
            workout(1, 62), workout(3, 55), workout(5, 70), workout(8, 48), workout(10, 66),
            workout(12, 61), workout(15, 59), workout(20, 64), workout(40, 200),
        )
        assertEquals(2 to 60, GoalQuestionnaireRules.trainingFromHistory(history, now))
        assertNull(GoalQuestionnaireRules.trainingFromHistory(listOf(workout(40, 60)), now))
    }

    @Test
    fun aNewQuestionnaireKeepsTheBodyButAsksTheGoalAgain() {
        val previous = GoalAnswers(goal = BodyGoal.LOSE_FAT, description = "x", sex = Sex.MALE, age = 30, heightCm = 180.0,
            weightKg = 82.0, pace = Pace.FAST, targetWeightKg = 75.0, occupation = Occupation.STANDING)
        val next = GoalQuestionnaireRules.prefill(previous, latestWeightKg = 80.4, training = 3 to 75)
        assertNull(next.goal)
        assertEquals("", next.description)
        assertNull(next.pace)
        assertEquals(Sex.MALE, next.sex)
        assertEquals(80.4, next.weightKg)
        assertEquals(Occupation.STANDING, next.occupation)
        assertEquals(3, next.sessionsPerWeek)
        assertEquals(75, next.minutesPerSession)
    }

    @Test
    fun weeklyLossIsAShareOfBodyWeightLikeOnTheServer() {
        assertEquals(0.4, GoalQuestionnaireRules.weeklyLossKg(80.0, Pace.MODERATE), 1e-9)
        assertEquals(0.6, GoalQuestionnaireRules.weeklyLossKg(80.0, Pace.FAST), 1e-9)
    }
}
