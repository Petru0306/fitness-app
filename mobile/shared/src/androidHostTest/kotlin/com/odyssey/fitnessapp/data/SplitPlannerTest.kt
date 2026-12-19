package com.odyssey.fitnessapp.data

import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.GymType
import com.odyssey.fitnessapp.domain.PlannedSplit
import com.odyssey.fitnessapp.domain.SplitCatalog
import com.odyssey.fitnessapp.domain.SplitPlanner
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The ready-made splits against the real library (read from the server's migration). */
class SplitPlannerTest {
    private val library = ServerLibrary.byName
    private val gym = TrainingProfile(
        focus = TrainingFocus.HYPERTROPHY, experience = Experience.INTERMEDIATE, daysPerWeek = 4, sessionMinutes = 60,
        gymType = GymType.COMMERCIAL, equipment = TrainingProfileRules.usualEquipment(GymType.COMMERCIAL), guided = true,
    )

    private fun names(plan: PlannedSplit) = plan.days.map { day -> day.exercises.map { it.exercise.name } }

    @Test
    fun everyExerciseOfTheCatalogueExistsInTheLibrary() {
        val used = SplitCatalog.all.flatMap { it.days }.flatMap { it.slots }.map { it.exercise } +
            SplitCatalog.alternatives.keys + SplitCatalog.alternatives.values.flatten().map { it.exercise } +
            SplitCatalog.hanging + SplitCatalog.INVERTED_ROW + SplitCatalog.held
        assertEquals(emptySet(), used.toSet() - library.keys)
        // Every slot has somewhere to go without its equipment, the plank aside.
        assertEquals(setOf("Plank"), SplitCatalog.all.flatMap { it.days }.flatMap { it.slots }.map { it.exercise }.toSet() - SplitCatalog.alternatives.keys)
        assertEquals(SplitCatalog.all.size, SplitCatalog.all.map { it.key }.toSet().size)
    }

    @Test
    fun aGymGoerWithAnHourGetsTheSplitsExactlyAsWritten() {
        for (template in SplitCatalog.all) {
            val plan = SplitPlanner.plan(template, library, gym)
            assertEquals(template.days.map { d -> d.slots.map { it.exercise } }, names(plan))
            assertEquals(template.days.map { d -> d.slots.map { it.sets } }, plan.days.map { d -> d.exercises.map { it.sets } })
            assertTrue(plan.fits)
        }
    }

    @Test
    fun theRecommendationFollowsDaysAndFocus() {
        fun key(days: Int, focus: TrainingFocus = TrainingFocus.HYPERTROPHY) =
            SplitPlanner.recommend(library, gym.copy(daysPerWeek = days, focus = focus))?.template?.key
        assertEquals(listOf("full_body_2", "full_body_3", "upper_lower", "upper_lower_ppl", "push_pull_legs"), (2..6).map { key(it) })
        assertEquals(listOf("full_body_2", "strength_3", "strength_4", "upper_lower_ppl"), (2..5).map { key(it, TrainingFocus.STRENGTH) })
        assertNull(SplitPlanner.recommend(library, gym.copy(daysPerWeek = null)))
    }

    @Test
    fun withDumbbellsOnlyEveryExerciseIsDoableAndStrengthIsNotPretended() {
        val home = gym.copy(gymType = GymType.HOME, equipment = setOf("dumbbell", "body_only"))
        val plan = SplitPlanner.plan(SplitCatalog.upperLower, library, home)
        assertEquals("Dumbbell Bench Press", plan.days[0].exercises[0].exercise.name)
        assertEquals("Dumbbell Squat", plan.days[1].exercises[0].exercise.name)
        assertTrue(plan.days.flatMap { it.exercises }.all { it.exercise.equipment in setOf(null, "dumbbell", "body_only") })
        // No bar to hang from: no pull-ups, though the library calls them "bodyweight".
        assertTrue(names(plan).flatten().none { it in SplitCatalog.hanging })

        assertFalse(SplitPlanner.plan(SplitCatalog.strength4, library, home).fits)
        assertEquals("upper_lower", SplitPlanner.recommend(library, home.copy(focus = TrainingFocus.STRENGTH))?.template?.key)
    }

    @Test
    fun withNothingAtAllFullBodyStillWorks() {
        val none = gym.copy(gymType = GymType.BODYWEIGHT, equipment = setOf("body_only"), daysPerWeek = 6)
        val plan = assertNotNull(SplitPlanner.recommend(library, none))
        assertEquals("full_body_3", plan.template.key)
        assertTrue(plan.days.all { it.exercises.size >= SplitPlanner.MIN_EXERCISES })
        assertTrue(names(plan).flatten().none { it in SplitCatalog.hanging || it == SplitCatalog.INVERTED_ROW })
        // Skipped slots are told, not silently dropped.
        assertTrue(plan.days.any { it.skipped > 0 })

        val withBar = none.copy(equipment = setOf("body_only", TrainingProfileRules.PULL_UP_BAR))
        assertTrue("Pull-Up" in names(SplitPlanner.plan(SplitCatalog.fullBody3, library, withBar)).flatten())
    }

    @Test
    fun noDayRepeatsAnExerciseAndEveryPlanIsAValidRoutine() {
        val kits = listOf(setOf("dumbbell"), setOf("barbell"), setOf("bands"), setOf("kettlebells", "pull_up_bar"), setOf("machine"), setOf("cable"),
            setOf("body_only"), gym.equipment)
        for (kit in kits) for (level in Experience.entries) for (minutes in TrainingProfileRules.MINUTE_CHOICES) for (template in SplitCatalog.all) {
            val plan = SplitPlanner.plan(template, library, gym.copy(equipment = kit, experience = level, sessionMinutes = minutes))
            for (day in plan.days) {
                assertEquals(day.exercises.size, day.exercises.map { it.exercise.id }.toSet().size, "${template.key} ${day.name} with $kit")
                day.exercises.forEach {
                    assertTrue(it.sets >= 2 && it.repsMin in 1..it.repsMax && it.repsMax <= 1000)
                }
            }
        }
    }

    @Test
    fun timeExperienceAndAnotherSportChangeTheAmountOfWork() {
        fun first(profile: TrainingProfile) = SplitPlanner.plan(SplitCatalog.upperLower, library, profile).days[0].exercises
        assertEquals(5, first(gym.copy(sessionMinutes = 45)).size)
        assertEquals(listOf(5, 5, 3, 3, 3, 3, 3), first(gym.copy(sessionMinutes = 90)).map { it.sets })
        assertEquals(listOf(3, 3, 2, 2, 2, 2, 2), first(gym.copy(experience = Experience.BEGINNER)).map { it.sets })
        assertEquals(listOf(3, 3, 2, 2, 2, 2, 2), first(gym.copy(focus = TrainingFocus.HYBRID)).map { it.sets })
        // Never under two sets.
        assertTrue(SplitPlanner.plan(SplitCatalog.fullBody2, library, gym.copy(experience = Experience.BEGINNER)).days.flatMap { it.exercises }.all { it.sets >= 2 })
    }

    @Test
    fun aPriorityMuscleGetsTwoOrThreeMoreSetsSpreadOverTheWeek() {
        val base = SplitPlanner.plan(SplitCatalog.upperLower, library, gym)
        val chest = SplitPlanner.plan(SplitCatalog.upperLower, library, gym.copy(priorityMuscles = setOf("chest")))
        fun sets(plan: PlannedSplit, day: Int? = null) = plan.days.filterIndexed { i, _ -> day == null || i == day }
            .flatMap { it.exercises }.filter { "chest" in it.exercise.primaryMuscles }.sumOf { it.sets }
        assertEquals(sets(base) + 3, sets(chest))
        assertTrue(sets(chest, 0) > sets(base, 0) && sets(chest, 2) > sets(base, 2))
        // Other muscles stay as they were.
        assertEquals(base.days.flatMap { it.exercises }.sumOf { it.sets } + 3, chest.days.flatMap { it.exercises }.sumOf { it.sets })
    }

    @Test
    fun beginnersStartWithThePulldownInsteadOfPullUps() {
        assertEquals("Wide-Grip Lat Pulldown",
            SplitPlanner.plan(SplitCatalog.upperLower, library, gym.copy(experience = Experience.BEGINNER)).days[2].exercises[1].exercise.name)
    }
}
