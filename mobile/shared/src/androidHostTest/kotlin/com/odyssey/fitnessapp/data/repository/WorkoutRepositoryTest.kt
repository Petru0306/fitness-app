package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.core.toEpochMicros
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.seedLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class WorkoutRepositoryTest {
    private var driver: JdbcSqliteDriver? = null
    private val clock = MutableClock()

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun TestScope.setUp(): Triple<LocalDatabase, WorkoutRepository, RoutineRepository> {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        database.seedLibrary()
        return Triple(database, WorkoutRepository(database, clock), RoutineRepository(database, clock))
    }

    private suspend fun RoutineRepository.pushDay(): String = save(
        RoutineDraft(
            id = null,
            name = "Push",
            exercises = listOf(
                RoutineExerciseDraft(exerciseId = "ex-bench", exerciseName = "Bench Press", targetSets = 3, targetReps = 5, restSeconds = 180),
                RoutineExerciseDraft(exerciseId = "ex-fly", exerciseName = "Cable Fly", targetReps = 15, targetRepsMin = 10,
                    linkedToNext = true),
                RoutineExerciseDraft(exerciseId = "ex-dip", exerciseName = "Dip"),
            ),
        )
    )

    @Test
    fun aWorkoutFromARoutineShowsItsExercisesAndTargetsInOrder() = runTest {
        val (_, workouts, routines) = setUp()
        val routineId = routines.pushDay()

        workouts.start(routineId)

        val workout = workouts.observeActive().first()!!
        assertEquals("Push", workout.routineName)
        assertEquals(listOf("ex-bench", "ex-fly", "ex-dip"), workout.exercises.map { it.exerciseId })
        assertEquals(ExerciseTarget(3, 5, 180, null), workout.exercises[0].target)
        // A rep range, and no rest typed = automatic.
        assertEquals(10, workout.exercises[1].target?.repsMin)
        assertEquals(15, workout.exercises[1].target?.targetReps)
        assertNull(workout.exercises[1].target?.restSeconds)
        assertEquals(10, workout.exercises[2].target?.repsMin) // single target: min = max
        // Fly + Dip are a superset: same group.
        assertEquals(workout.exercises[1].target?.supersetGroup, workout.exercises[2].target?.supersetGroup)
        assertNotNull(workout.exercises[1].target?.supersetGroup)
    }

    @Test
    fun startingWhileAWorkoutIsInProgressResumesIt() = runTest {
        val (_, workouts) = setUp()
        val first = workouts.start(null)
        assertEquals(first, workouts.start(null))
    }

    @Test
    fun setsAreNumberedPerExerciseAndRenumberedAfterADelete() = runTest {
        val (_, workouts) = setUp()
        val id = workouts.start(null)
        val s1 = workouts.logSet(id, "ex-bench", 100_000, 5, false)
        workouts.logSet(id, "ex-bench", 100_000, 5, false)
        workouts.logSet(id, "ex-bench", 100_000, 4, false)
        workouts.logSet(id, "ex-fly", 20_000, 12, false)

        workouts.deleteSet(s1)

        val bench = workouts.observeActive().first()!!.exercises.first { it.exerciseId == "ex-bench" }
        assertEquals(listOf(1 to 5, 2 to 4), bench.sets.map { it.setNumber to it.reps })
    }

    @Test
    fun undoingASetDeletionPutsItBackUnderItsNumber() = runTest {
        val (database, workouts) = setUp()
        val id = workouts.start(null)
        workouts.logSet(id, "ex-bench", 60_000, 10, true)
        val middle = workouts.logSet(id, "ex-bench", 100_000, 5, false)
        workouts.logSet(id, "ex-bench", 100_000, 4, false)
        suspend fun bench() = workouts.observeActive().first()!!.exercises.first { it.exerciseId == "ex-bench" }.sets
        fun stamp() = database.db.workoutSessionQueries.selectById(id).executeAsOne().modified_at
        val before = bench()

        val deleted = workouts.deleteSet(middle)!!
        val deletedStamp = stamp()
        assertNull(workouts.deleteSet(middle))
        workouts.restoreSet(deleted)
        assertEquals(before, bench())
        assertTrue(stamp() > deletedStamp)

        workouts.restoreSet(deleted) // twice changes nothing
        assertEquals(before, bench())

        // A set logged before the undo stays after the restored one.
        val again = workouts.deleteSet(middle)!!
        val extra = workouts.logSet(id, "ex-bench", 90_000, 8, false)
        workouts.restoreSet(again)
        assertEquals(before.map { it.id } + extra, bench().map { it.id })
        assertEquals(listOf(1, 2, 3, 4), bench().map { it.setNumber })
    }

    @Test
    fun repsInReserveAreKeptThroughEditsAndUndoButNotOnWarmups() = runTest {
        val (_, workouts, _) = setUp()
        val id = workouts.start(null)
        suspend fun sets() = workouts.observeActive().first()!!.exercises.single().sets
        workouts.logSet(id, "ex-bench", 100_000, 5, warmup = false, rir = 2)
        val unrated = workouts.logSet(id, "ex-bench", 100_000, 5, warmup = false)
        workouts.logSet(id, "ex-bench", 40_000, 5, warmup = true, rir = 6)
        assertEquals(listOf(2, null, null), sets().map { it.rir })

        workouts.updateSet(unrated, 100_000, 5, warmup = false, rir = 0)
        workouts.restoreSet(workouts.deleteSet(unrated)!!)
        assertEquals(listOf(2, 0, null), sets().map { it.rir })

        workouts.updateSet(unrated, 100_000, 5, warmup = true, rir = 0)
        assertEquals(null, sets()[1].rir)
        assertFailsWith<WorkoutLimitException> { workouts.logSet(id, "ex-bench", 100_000, 5, warmup = false, rir = 7) }
    }

    @Test
    fun undoingAnExerciseRemovalPutsItBackInItsPlaceWithItsSets() = runTest {
        val (_, workouts) = setUp()
        val id = workouts.start(null)
        workouts.logSet(id, "ex-bench", 100_000, 5, false)
        workouts.logSet(id, "ex-fly", 20_000, 12, false)
        workouts.logSet(id, "ex-fly", 20_000, 10, false)
        workouts.addExercise(id, "ex-dip") // no sets yet
        val before = workouts.observeActive().first()!!.exercises

        for (exercise in listOf("ex-fly", "ex-dip")) {
            val removed = workouts.removeExercise(id, exercise)
            assertFalse(workouts.observeActive().first()!!.exercises.any { it.exerciseId == exercise })
            workouts.restoreExercise(removed)
            assertEquals(before, workouts.observeActive().first()!!.exercises)
        }
    }

    @Test
    fun anExerciseTakenOutOfARoutineWorkoutStaysOut() = runTest {
        val (_, workouts, routines) = setUp()
        val routineId = routines.pushDay()
        val id = workouts.start(routineId)
        workouts.logSet(id, "ex-fly", 20_000, 12, false)
        suspend fun shown() = workouts.observeActive().first()!!.exercises
        val before = shown()

        val removed = workouts.removeExercise(id, "ex-fly")
        assertEquals(listOf("ex-bench", "ex-dip"), shown().map { it.exerciseId }, "not back, empty, at the end")
        workouts.restoreExercise(removed)
        assertEquals(before, shown(), "undo: in its place, with its sets and target")

        // Added again by hand: at the end, with no sets, still following the routine's target.
        workouts.removeExercise(id, "ex-fly")
        workouts.addExercise(id, "ex-fly")
        assertEquals(listOf("ex-bench", "ex-dip", "ex-fly"), shown().map { it.exerciseId })
        assertTrue(shown().last().sets.isEmpty())
        assertEquals(before[1].target, shown().last().target)

        // Even the last one: the routine's list doesn't come back once the workout is empty.
        listOf("ex-bench", "ex-dip", "ex-fly").forEach { workouts.removeExercise(id, it) }
        assertEquals(emptyList(), shown())
        assertEquals(3, routines.load(routineId)!!.exercises.size, "the routine itself is untouched")
    }

    @Test
    fun anUndoAfterTheWorkoutIsGoneDoesNothing() = runTest {
        val (database, workouts) = setUp()
        val id = workouts.start(null)
        val set = workouts.logSet(id, "ex-bench", 100_000, 5, false)
        val deleted = workouts.deleteSet(set)!!
        workouts.delete(id)

        workouts.restoreSet(deleted)

        assertNull(database.db.workoutSessionQueries.selectSetById(set).executeAsOneOrNull())
        assertEquals("delete", database.db.outboxQueries.selectOne("session", id).executeAsOne().operation)
    }

    @Test
    fun everyChangeQueuesTheSessionWithAStrictlyLaterStamp() = runTest {
        val (database, workouts) = setUp()
        val id = workouts.start(null)
        val stamps = mutableListOf<Long>()
        fun stamp() = database.db.workoutSessionQueries.selectById(id).executeAsOne().modified_at

        stamps += stamp()
        // Same instant on the clock: stamps must still move forward, or the server would drop the edit.
        workouts.logSet(id, "ex-bench", 100_000, 5, false).also { stamps += stamp() }
        workouts.logSet(id, "ex-bench", 100_000, 5, false).also { stamps += stamp() }

        assertEquals(stamps.sorted().distinct(), stamps)
        val queued = database.db.outboxQueries.selectOne("session", id).executeAsOne()
        assertEquals("upsert", queued.operation)
    }

    @Test
    fun finishingAnEmptyWorkoutDiscardsIt() = runTest {
        val (database, workouts) = setUp()
        val id = workouts.start(null)

        assertFalse(workouts.finish(id))

        assertNull(workouts.observeActive().first())
        assertNull(database.db.workoutSessionQueries.selectById(id).executeAsOneOrNull())
        assertEquals("delete", database.db.outboxQueries.selectOne("session", id).executeAsOne().operation)
    }

    @Test
    fun lastTimeSkipsTheCurrentWorkoutAndWarmupOnlySessionsWhenAsked() = runTest {
        val (_, workouts) = setUp()
        val old = workouts.start(null)
        workouts.logSet(old, "ex-bench", 90_000, 5, false)
        assertTrue(workouts.finish(old))
        clock.advance(10.minutes)
        val warmupOnly = workouts.start(null)
        workouts.logSet(warmupOnly, "ex-bench", 40_000, 10, true)
        workouts.finish(warmupOnly)
        clock.advance(10.minutes)
        val current = workouts.start(null)
        workouts.logSet(current, "ex-bench", 100_000, 5, false)

        assertEquals(warmupOnly, workouts.recentPerformances("ex-bench", excludeSessionId = current).single().sessionId)
        val forSuggestion = workouts.recentPerformances("ex-bench", excludeSessionId = current, requireWorkingSet = true).single()
        assertEquals(old, forSuggestion.sessionId)
        assertEquals(90_000, forSuggestion.workingSets.single().weightMilli)
    }

    @Test
    fun historyListsFinishedWorkoutsWithTheirTotals() = runTest {
        val (_, workouts) = setUp()
        val id = workouts.start(null)
        workouts.logSet(id, "ex-bench", 40_000, 10, true)
        workouts.logSet(id, "ex-bench", 100_000, 5, false)
        workouts.logSet(id, "ex-fly", 20_000, 10, false)
        clock.advance(45.minutes)
        workouts.finish(id)

        val entry = workouts.observeHistory().first().single()
        assertEquals(2, entry.workingSets)
        assertEquals(100_000L * 5 + 20_000L * 10, entry.volumeMilli) // warmup excluded
        assertEquals(listOf("Bench Press", "Cable Fly"), entry.exerciseNames)
        assertEquals(45.minutes, entry.endedAt - entry.startedAt)
    }

    @Test
    fun limitsMatchTheServer() = runTest {
        val (_, workouts) = setUp()
        val id = workouts.start(null)
        assertFailsWith<WorkoutLimitException> { workouts.logSet(id, "ex-bench", 1_000_001, 5, false) }
        assertFailsWith<WorkoutLimitException> { workouts.logSet(id, "ex-bench", 100_000, 0, false) }
        repeat(WorkoutRepository.MAX_SETS_PER_EXERCISE) { workouts.logSet(id, "ex-bench", 100_000, 5, false) }
        assertFailsWith<WorkoutLimitException> { workouts.logSet(id, "ex-bench", 100_000, 5, false) }
    }

    @Test
    fun deletingARoutineKeepsItsWorkoutsButDetachesThem() = runTest {
        val (database, workouts, routines) = setUp()
        val routineId = routines.pushDay()
        val id = workouts.start(routineId)
        workouts.logSet(id, "ex-bench", 100_000, 5, false)
        clock.advance(1.seconds)

        routines.delete(routineId)

        assertNull(database.db.workoutSessionQueries.selectById(id).executeAsOne().routine_id)
        assertEquals("delete", database.db.outboxQueries.selectOne("routine", routineId).executeAsOne().operation)
        assertEquals(clock.now().toEpochMicros(), database.db.outboxQueries.selectOne("routine", routineId).executeAsOne().deleted_at)
    }

    @Test
    fun routinesRoundTripWithStableChildIdsAndSupersets() = runTest {
        val (_, _, routines) = setUp()
        val id = routines.pushDay()

        val loaded = routines.load(id)!!
        assertEquals(listOf(false, true, false), loaded.exercises.map { it.linkedToNext })
        routines.save(loaded.copy(name = "Push A"))
        val reloaded = routines.load(id)!!

        assertEquals(loaded.exercises.map { it.id }, reloaded.exercises.map { it.id })
        assertEquals("Push A", reloaded.name)
    }

    @Test
    fun invalidRoutinesAreRefused() = runTest {
        val (_, _, routines) = setUp()
        assertEquals(RoutineProblem.NameMissing, routines.validate(RoutineDraft(null, " ", emptyList())))
        assertEquals(RoutineProblem.NoExercises, routines.validate(RoutineDraft(null, "Push", emptyList())))
        val badRest = RoutineExerciseDraft(exerciseId = "ex-bench", exerciseName = "Bench", restSeconds = 3601)
        assertEquals(RoutineProblem.InvalidTarget(0), routines.validate(RoutineDraft(null, "Push", listOf(badRest))))
        assertFailsWith<RoutineValidationException> { routines.save(RoutineDraft(null, "Push", listOf(badRest))) }
        val badRange = RoutineExerciseDraft(exerciseId = "ex-bench", exerciseName = "Bench", targetRepsMin = 12, targetReps = 8)
        assertEquals(RoutineProblem.InvalidTarget(0), routines.validate(RoutineDraft(null, "Push", listOf(badRange))))
    }

    @Test
    fun theWeeksMusclesComeFromWorkoutsFinishedSinceMonday() = runTest {
        val (_, workouts, _) = setUp()
        suspend fun workout(exercise: String, sets: Int, finish: Boolean = true) {
            val id = workouts.start(null)
            workouts.logSet(id, exercise, 40_000, 10, warmup = true, rir = null)
            repeat(sets) { workouts.logSet(id, exercise, 60_000, 8, warmup = false, rir = null) }
            if (finish) workouts.finish(id)
        }
        // 2026-12-01 is a Tuesday: Sunday belongs to the week before, Monday to this one.
        clock.instant = kotlin.time.Instant.parse("2026-11-29T12:00:00Z")
        workout("ex-bench", 5)
        clock.instant = kotlin.time.Instant.parse("2026-11-30T12:00:00Z")
        workout("ex-bench", 3)
        clock.instant = kotlin.time.Instant.parse("2026-12-01T12:00:00Z")
        workout("ex-fly", 2)
        workout("ex-dip", 4, finish = false)

        // Custom-like rows without muscles count for their group; warm-ups and the open workout don't.
        assertEquals(mapOf("chest" to 10), workouts.observeWeekMuscles().first().halfSets)
    }

    @Test
    fun theJokeOfAWorkoutStaysTheSameAndIsNotToldAgainSoon() = runTest {
        val (_, workouts, _) = setUp()
        val told = (1..11).map { workouts.tale("session-$it", 6_000_000, 100)!!.key }
        assertEquals(11, told.toSet().size)
        assertEquals(told.last(), workouts.tale("session-11", 6_000_000, 100)!!.key)
    }
}
