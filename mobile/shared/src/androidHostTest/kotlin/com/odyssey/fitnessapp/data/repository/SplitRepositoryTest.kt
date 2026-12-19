package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.ServerLibrary
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.SplitCatalog
import com.odyssey.fitnessapp.domain.TrainingFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

class SplitRepositoryTest {
    private val clock = MutableClock()

    private inner class Fixture(val database: LocalDatabase) {
        val routines = RoutineRepository(database, clock)
        val profiles = TrainingProfileRepository(database, clock)
        val splits = SplitRepository(database, routines, profiles, clock)

        suspend fun all() = splits.observeSplits().first()
        suspend fun active() = all().singleOrNull { it.active }
        fun queued() = database.db.outboxQueries.selectAll().executeAsList().map { Triple(it.entity_type, it.entity_id, it.operation) }
    }

    private suspend fun TestScope.fixture(): Fixture {
        val (_, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        database.saveProfile("u-1", "a@b.c", "kg")
        ServerLibrary.seed(database)
        return Fixture(database)
    }

    private suspend fun Fixture.adopt(template: com.odyssey.fitnessapp.domain.SplitTemplate) =
        splits.adopt(splits.observePlan(template).first(), template.key)

    private suspend fun Fixture.routine(name: String) = routines.save(
        RoutineDraft(null, name, listOf(RoutineExerciseDraft(exerciseId = ServerLibrary.byName.getValue("Squat").id, exerciseName = "Squat",
            targetSets = 3, targetReps = 5)))
    )

    @Test
    fun takingASplitCopiesItsDaysAsRoutinesAndLeavesTheOthersAlone() = runTest {
        val f = fixture()
        val mine = f.routine("A mea")
        val id = f.adopt(SplitCatalog.upperLower)

        val split = assertNotNull(f.active())
        assertEquals(id, split.id)
        assertEquals(listOf("Upper A", "Lower A", "Upper B", "Lower B"), split.days.map { it.name })
        val bench = f.routines.load(split.days[0].id)!!.exercises.first()
        assertEquals(listOf("Bench Press", 4, 6, 8), listOf(bench.exerciseName, bench.targetSets, bench.targetRepsMin, bench.targetReps))
        assertNull(bench.restSeconds)
        assertEquals(5, f.routines.observeRoutines().first().size)
        assertTrue(mine !in split.days.map { it.id })
        // Routines reach the server before the split that names them.
        assertEquals(listOf("routine", "routine", "routine", "routine", "routine", "split"), f.queued().map { it.first })
    }

    @Test
    fun onlyOneSplitIsActiveAndStoppingItBringsNoOlderOneBack() = runTest {
        val f = fixture()
        val first = f.adopt(SplitCatalog.fullBody2)
        clock.advance(1.hours)
        val second = f.adopt(SplitCatalog.upperLower)
        assertEquals(second, f.active()?.id)

        // The clock went back: the choice just made still wins.
        clock.advance((-5).hours)
        f.splits.activate(first)
        assertEquals(first, f.active()?.id)

        f.splits.deactivate()
        assertNull(f.active())
        assertEquals(2, f.all().size)
    }

    @Test
    fun daysMoveAreAddedOnceAndADeletedRoutineLeavesTheSplit() = runTest {
        val f = fixture()
        val (a, b, c) = listOf(f.routine("A"), f.routine("B"), f.routine("C"))
        val id = f.splits.create("  Al meu  ")
        assertEquals("Al meu", f.all().single().name)
        f.splits.addDays(id, listOf(a, b, c))
        f.splits.addDays(id, listOf(b))
        f.splits.moveDay(id, c, -1)
        f.splits.moveDay(id, a, -1)
        assertEquals(listOf(a, c, b), f.all().single().days.map { it.id })

        f.routines.delete(c)
        assertEquals(listOf(a, b), f.all().single().days.map { it.id })
        // The neighbour is what is seen, not the deleted one still named in between.
        f.splits.moveDay(id, b, -1)
        assertEquals(listOf(b, a), f.all().single().days.map { it.id })
        f.splits.removeDay(id, b)
        assertEquals(listOf(a), f.all().single().days.map { it.id })
    }

    @Test
    fun deletingASplitKeepsItsRoutinesUnlessAskedAndNeverTakesSharedOnes() = runTest {
        val f = fixture()
        val (a, b) = listOf(f.routine("A"), f.routine("B"))
        val one = f.splits.create("1").also { f.splits.addDays(it, listOf(a, b)) }
        val two = f.splits.create("2").also { f.splits.addDays(it, listOf(b)) }

        f.splits.delete(one, withRoutines = true)
        assertEquals(listOf("B"), f.routines.observeRoutines().first().map { it.name })
        assertTrue(Triple("split", one, "delete") in f.queued())
        f.splits.delete(two, withRoutines = false)
        assertEquals(listOf("B"), f.routines.observeRoutines().first().map { it.name })
        assertEquals(emptyList(), f.all())
    }

    @Test
    fun theRecommendationNeedsAnswersAndRespectsPlanningAlone() = runTest {
        val f = fixture()
        assertNull(f.splits.observeRecommended().first())
        f.profiles.update { it.copy(focus = TrainingFocus.STRENGTH, experience = Experience.INTERMEDIATE, daysPerWeek = 3, guided = true) }
        assertEquals("strength_3", f.splits.observeRecommended().first()?.template?.key)
        f.profiles.update { it.copy(guided = false) }
        assertNull(f.splits.observeRecommended().first())
    }

    /** v7 -> v8 on a phone with data: nothing lost, splits usable, one full pull. */
    @Test
    fun upgradingFromV7AddsSplitsAndForcesAFullPull() = runTest {
        val file = Files.createTempFile("fitness-v7", ".db").toFile().also { it.deleteOnExit() }
        File("src/commonMain/sqldelight/databases/7.db").copyTo(file, overwrite = true)
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        try {
            driver.execute(null, "INSERT INTO routine (id, name, modified_at) VALUES ('r1', 'Push', 5)", 0)
            driver.execute(null, "INSERT INTO sync_state (key, value) VALUES ('pull_cursor', '2026-12-18T00:00:00Z')", 0)
            FitnessDatabase.Schema.migrate(driver, 7, FitnessDatabase.Schema.version)
            val f = Fixture(LocalDatabase(driver, Dispatchers.Unconfined, tempPhotoDirectory()))
            val id = f.splits.create("S")
            f.splits.addDays(id, listOf("r1"))
            assertEquals(listOf("Push"), f.all().single().days.map { it.name })
            assertNull(f.database.db.localStateQueries.selectValue("pull_cursor").executeAsOneOrNull())
        } finally {
            driver.close()
        }
    }
}
