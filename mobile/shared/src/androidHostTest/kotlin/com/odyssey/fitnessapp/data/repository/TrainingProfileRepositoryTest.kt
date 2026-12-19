package com.odyssey.fitnessapp.data.repository

import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.domain.BodyArea
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrainingProfileRepositoryTest {
    private val clock = MutableClock()

    private suspend fun TestScope.fixture(): Pair<LocalDatabase, TrainingProfileRepository> {
        val (_, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        database.saveProfile("u-1", "a@b.c", "kg")
        return database to TrainingProfileRepository(database, clock)
    }

    private fun LocalDatabase.queued() = db.outboxQueries.selectAll().executeAsList().map { it.entity_type to it.entity_id }

    @Test
    fun editsAreQueuedUnderTheAccountsIdAndNoOpsAreNot() = runTest {
        val (database, repo) = fixture()
        repo.update { it.copy(focus = TrainingFocus.STRENGTH, equipment = setOf("dumbbell", "barbell")) }
        assertEquals(listOf("training_profile" to "u-1"), database.queued())
        assertEquals(TrainingProfile(focus = TrainingFocus.STRENGTH, equipment = setOf("barbell", "dumbbell")), repo.current())

        database.db.outboxQueries.deleteAll()
        repo.update { it }
        assertEquals(emptyList(), database.queued())
    }

    @Test
    fun areasToAvoidNeverEnterTheSyncQueueAndGoWithTheAccount() = runTest {
        val (database, repo) = fixture()
        repo.setAreasToAvoid(setOf(BodyArea.KNEE, BodyArea.SHOULDER))
        assertEquals(setOf(BodyArea.SHOULDER, BodyArea.KNEE), repo.observeAreasToAvoid().first())
        assertEquals(emptyList(), database.queued())

        repo.update { it.copy(daysPerWeek = 3) }
        database.wipe()
        assertEquals(emptySet(), repo.observeAreasToAvoid().first())
        assertNull(repo.current())
    }

    @Test
    fun setupWaitsForTheFirstPullThenAsksOnlyAnAccountWithoutAProfile() = runTest {
        val (database, repo) = fixture()
        fun pulled() = database.db.localStateQueries.putValue("pull_cursor", "2026-12-18T00:00:00Z")

        // Offline at the first sign-in: not asked now, and not marked as handled either.
        assertFalse(repo.needsSetup { })
        // The pull brings no profile: ask.
        assertTrue(repo.needsSetup { pulled() })
        // Already pulled on an earlier launch: no waiting.
        assertTrue(repo.needsSetup { error("should not wait") })

        repo.markSetupHandled()
        assertFalse(repo.needsSetup { error("should not wait") })
    }

    @Test
    fun setupIsNotAskedWhenThePullBringsAProfileOrAWorkoutIsRunning() = runTest {
        val (database, repo) = fixture()
        assertFalse(repo.needsSetup {
            database.db.localStateQueries.putValue("pull_cursor", "2026-12-18T00:00:00Z")
            repo.update { it.copy(daysPerWeek = 3) }
        })
        database.db.trainingProfileQueries.deleteAll()
        assertTrue(repo.needsSetup { })
        WorkoutRepository(database, clock).start(null)
        assertFalse(repo.needsSetup { })
    }
}
