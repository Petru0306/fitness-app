package com.odyssey.fitnessapp.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrainingProfileTest {
    private val today = LocalDate(2026, 12, 18)

    @Test
    fun choosingAPlaceFillsTheEquipmentAndBodyweightAlwaysStays() {
        val home = TrainingProfileRules.withGym(TrainingProfile(), GymType.HOME)
        assertEquals(setOf("dumbbell", "bands", "body_only"), home.equipment)
        val withBar = TrainingProfileRules.toggleEquipment(home, "barbell")
        assertTrue("barbell" in withBar.equipment)
        assertTrue("body_only" in TrainingProfileRules.toggleEquipment(withBar, "body_only").equipment)
        // Another place starts from what it usually has.
        assertEquals(setOf("body_only"), TrainingProfileRules.withGym(withBar, GymType.BODYWEIGHT).equipment)
    }

    @Test
    fun atMostThreeMusclesArePriorities() {
        val three = listOf("chest", "lats", "glutes").fold(TrainingProfile(), TrainingProfileRules::togglePriority)
        assertEquals(three, TrainingProfileRules.togglePriority(three, "calves"))
        assertEquals(setOf("lats", "glutes"), TrainingProfileRules.togglePriority(three, "chest").priorityMuscles)
    }

    @Test
    fun everyQuestionNeedsItsAnswer() {
        var p = TrainingProfile()
        SetupStep.entries.forEach { assertFalse(TrainingProfileRules.canContinue(it, p), it.name) }
        p = p.copy(daysPerWeek = 4)
        assertFalse(TrainingProfileRules.canContinue(SetupStep.SCHEDULE, p))
        p = TrainingProfileRules.withGym(
            p.copy(focus = TrainingFocus.STRENGTH, experience = Experience.BEGINNER, sessionMinutes = 60, guided = false), GymType.COMMERCIAL,
        )
        assertTrue(TrainingProfileRules.complete(p))
    }

    @Test
    fun aBirthDateIsReadDayFirstAndMustBePossible() {
        fun parse(digits: String) = TrainingProfileRules.parseBirthDate(digits, today)
        assertEquals(LocalDate(1995, 4, 12), parse("12041995"))
        assertEquals("12041995", TrainingProfileRules.birthDateDigits(LocalDate(1995, 4, 12)))
        assertNull(parse("1204199"))
        assertNull(parse("31021995"))
        assertNull(parse("12132000"))
        assertNull(parse("01012030"))
        // 14 today is accepted, 14 tomorrow isn't.
        assertEquals(LocalDate(2012, 12, 18), parse("18122012"))
        assertNull(parse("19122012"))
        assertEquals(31, TrainingProfileRules.ageOn(LocalDate(1995, 4, 12), today))
        assertEquals(30, TrainingProfileRules.ageOn(LocalDate(1995, 12, 19), today))
    }

    @Test
    fun anExerciseIsMatchedToTheAreasItLoads() {
        val squat = AreaLoad.of(listOf("quadriceps"), listOf("glutes", "lower_back"), "strength")
        assertEquals(setOf(BodyArea.KNEE, BodyArea.LOWER_BACK), squat)
        assertTrue(BodyArea.SHOULDER in AreaLoad.of(listOf("chest"), listOf("triceps"), "strength"))
        assertEquals(setOf(BodyArea.HIP, BodyArea.KNEE, BodyArea.ANKLE), AreaLoad.of(listOf("hamstrings"), emptyList(), "plyometrics"))
        // Stretching is not a load; a custom exercise has no data to judge by.
        assertEquals(emptySet(), AreaLoad.of(listOf("quadriceps"), emptyList(), "stretching"))
        assertEquals(emptySet(), AreaLoad.of(emptyList(), emptyList(), null))
    }

    @Test
    fun theTargetsQuestionnaireStartsFromTheProfile() {
        val profile = TrainingProfile(daysPerWeek = 4, sessionMinutes = 75, sex = Sex.FEMALE, birthDate = LocalDate(1995, 4, 12), heightCm = 168.0)
        val fresh = GoalQuestionnaireRules.prefill(null, 64.0, training = null, profile = profile, today = today)
        assertEquals(listOf<Any?>(Sex.FEMALE, 31, 168.0, 4, 75), listOf(fresh.sex, fresh.age, fresh.heightCm, fresh.sessionsPerWeek, fresh.minutesPerSession))
        // What was really done in the last weeks says more than the plan.
        assertEquals(2, GoalQuestionnaireRules.prefill(null, 64.0, 2 to 60, profile, today).sessionsPerWeek)
        // An age from an old questionnaire, without a birth date, is asked again.
        assertNull(GoalQuestionnaireRules.prefill(GoalAnswers(age = 30), null, null, null, today).age)
        // Asked moments ago in the setup: not twice.
        assertFalse(GoalStep.TRAINING in GoalQuestionnaireRules.steps(fresh, trainingKnown = true))
        assertTrue(GoalStep.TRAINING in GoalQuestionnaireRules.steps(fresh))
    }

    @Test
    fun sixMeansSixOrMore() {
        assertEquals(listOf("0", "1", "2", "3", "4", "5", "6+"), Rir.VALUES.map(Rir::label))
    }
}
