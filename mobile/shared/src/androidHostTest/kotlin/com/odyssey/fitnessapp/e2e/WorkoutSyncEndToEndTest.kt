package com.odyssey.fitnessapp.e2e

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.data.remote.ExerciseMedia
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.RecordType
import com.odyssey.fitnessapp.data.repository.RoutineDraft
import com.odyssey.fitnessapp.data.repository.RoutineExerciseDraft
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.GymType
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.domain.WeightUnit
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/**
 * Two "phones" (separate local databases) against a real backend: what one records offline must
 * reach the other intact. Runs only when FITNESS_E2E_URL is set (e.g. http://localhost:8081);
 * creates an account `e2e-...@example.invalid`.
 */
class WorkoutSyncEndToEndTest {

    private val baseUrl: String? = System.getenv("FITNESS_E2E_URL")

    private class Phone(baseUrl: String) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
        val database = LocalDatabase(driver, Dispatchers.IO, tempPhotoDirectory())
        val auth = AuthRepository(MemoryTokenStore(), database)
        val api = FitnessApi(baseUrl, tokenProvider = { auth.currentToken() }).also { auth.api = it }
        val sync = SyncEngine(database, api)
        val exercises = ExerciseRepository(database, ExerciseMedia(baseUrl))
        val routines = RoutineRepository(database)
        val workouts = WorkoutRepository(database)
        val trainingProfiles = TrainingProfileRepository(database)
        val splits = SplitRepository(database, routines, trainingProfiles)
        val profile = ProfileRepository(database, api)
    }

    private class MemoryTokenStore : TokenStore {
        private var token: String? = null
        override suspend fun read() = token
        override suspend fun write(token: String) {
            this.token = token
        }
        override suspend fun clear() {
            token = null
        }
    }

    @Test
    fun aSplitTakenOnOnePhoneIsActiveOnTheOtherAndItsDeletionReachesBoth() {
        val url = baseUrl ?: return println("FITNESS_E2E_URL not set: skipping end-to-end test")
        runBlocking {
            val email = "e2e-${Uuid.random().toString().take(8)}@example.invalid"
            val phoneA = Phone(url)
            val phoneB = Phone(url)
            try {
                phoneA.auth.register(email, "e2e-password-1")
                phoneA.sync.sync()
                phoneA.trainingProfiles.update {
                    TrainingProfileRules.withGym(
                        TrainingProfile(focus = TrainingFocus.HYPERTROPHY, experience = Experience.INTERMEDIATE, daysPerWeek = 4,
                            sessionMinutes = 60, guided = true), GymType.COMMERCIAL)
                }
                val plan = assertNotNull(phoneA.splits.observeRecommended().first())
                assertEquals(0, plan.days.sumOf { it.skipped })
                val id = phoneA.splits.adopt(plan, "E2E Split")
                assertEquals(emptyList(), phoneA.sync.sync().rejected)

                phoneB.auth.login(email, "e2e-password-1")
                phoneB.sync.sync()
                val onB = phoneB.splits.observeSplits().first().single()
                assertEquals(phoneA.splits.observeSplits().first().single(), onB)
                assertTrue(onB.active)
                assertEquals(4, onB.days.size)

                phoneB.splits.moveDay(id, onB.days[1].id, -1)
                phoneB.sync.sync()
                phoneA.sync.sync()
                assertEquals(onB.days[1].id, phoneA.splits.observeSplits().first().single().days.first().id)

                phoneA.splits.delete(id, withRoutines = true)
                assertEquals(emptyList(), phoneA.sync.sync().rejected)
                phoneB.sync.sync()
                assertEquals(emptyList(), phoneB.splits.observeSplits().first())
                assertEquals(emptyList(), phoneB.routines.observeRoutines().first())
            } finally {
                phoneA.driver.close()
                phoneB.driver.close()
            }
        }
    }

    @Test
    fun aWorkoutRecordedOnOnePhoneArrivesIntactOnAnother() {
        val url = baseUrl ?: return println("FITNESS_E2E_URL not set: skipping end-to-end test")
        runBlocking {
            val email = "e2e-${Uuid.random().toString().take(8)}@example.invalid"
            val password = "e2e-password-1"
            val phoneA = Phone(url)
            val phoneB = Phone(url)
            try {
                phoneA.auth.register(email, password)
                phoneA.sync.sync()
                val library = phoneA.exercises.observeLibrary().first()
                assertTrue(library.isNotEmpty(), "predefined exercises pulled")
                val chest = library.first { it.muscleGroupName == "chest" }
                val predefined = chest.exercises.first()

                // Offline on phone A: a custom exercise, a routine with a superset, a workout in lbs.
                val custom = phoneA.exercises.createCustomExercise("E2E Cable Crossover", chest.muscleGroupId)
                val routineId = phoneA.routines.save(
                    RoutineDraft(
                        id = null,
                        name = "E2E Push",
                        exercises = listOf(
                            RoutineExerciseDraft(exerciseId = predefined.id, exerciseName = predefined.name, targetSets = 2, targetReps = 5, restSeconds = 150),
                            RoutineExerciseDraft(exerciseId = custom, exerciseName = "E2E Cable Crossover", linkedToNext = true),
                            RoutineExerciseDraft(exerciseId = predefined.id, exerciseName = predefined.name),
                        ),
                    )
                )
                val session = phoneA.workouts.start(routineId)
                val lbs225 = WeightUnit.LBS.toMilli(22_500)
                phoneA.workouts.logSet(session, predefined.id, 40_000, 10, warmup = true)
                phoneA.workouts.logSet(session, predefined.id, lbs225, 5, warmup = false, rir = 2)
                val toDelete = phoneA.workouts.logSet(session, predefined.id, lbs225, 3, warmup = false)
                phoneA.workouts.logSet(session, predefined.id, lbs225, 5, warmup = false)
                phoneA.workouts.deleteSet(toDelete)
                phoneA.workouts.logSet(session, custom, 20_000, 12, warmup = false)
                assertTrue(phoneA.workouts.finish(session))
                val answers = TrainingProfileRules.withGym(
                    TrainingProfile(focus = TrainingFocus.STRENGTH, experience = Experience.ADVANCED, daysPerWeek = 4, sessionMinutes = 75,
                        priorityMuscles = setOf("chest"), guided = false, sex = Sex.FEMALE, birthDate = LocalDate(1995, 4, 12), heightCm = 168.5),
                    GymType.CROSSFIT,
                )
                phoneA.trainingProfiles.update { answers }

                val report = phoneA.sync.sync()
                assertEquals(emptyList(), report.rejected, "the server accepts everything the phone produces")
                assertEquals(0, phoneA.sync.pendingChanges())

                // Phone B: same account, fresh install.
                phoneB.auth.login(email, password)
                phoneB.sync.sync()

                val routine = assertNotNull(phoneB.routines.load(routineId))
                assertEquals(listOf(false, true, false), routine.exercises.map { it.linkedToNext })
                assertEquals(150, routine.exercises[0].restSeconds)

                val workout = assertNotNull(phoneB.workouts.observeWorkout(session).first())
                val bench = workout.exercises.first { it.exerciseId == predefined.id }
                assertEquals(listOf(1, 2, 3), bench.sets.map { it.setNumber }, "renumbered after the delete")
                assertEquals(listOf(40_000L, lbs225, lbs225), bench.sets.map { it.weightMilli })
                assertEquals(WeightUnit.LBS.fromMilli(lbs225), 22_500, "225 lbs comes back as 225 lbs")
                assertEquals(listOf(true, false, false), bench.sets.map { it.warmup })
                assertEquals(listOf(null, 2, null), bench.sets.map { it.rir })
                assertEquals(answers, phoneB.trainingProfiles.current())

                val records = phoneB.exercises.observeDetail(predefined.id).first()!!.records
                assertEquals(lbs225, records.first { it.type == RecordType.MAX_WEIGHT }.valueMilli, "server computed the PR")

                // Deleting on B removes the workout from A at A's next sync.
                phoneB.workouts.delete(session)
                phoneB.sync.sync()
                phoneA.sync.sync()
                assertNull(phoneA.workouts.observeWorkout(session).first())

                // The unit preference is account-wide.
                phoneA.profile.setWeightUnit(WeightUnit.LBS)
                phoneB.sync.sync()
                assertEquals(WeightUnit.LBS, phoneB.profile.observeWeightUnit().first())
            } finally {
                phoneA.driver.close()
                phoneB.driver.close()
            }
        }
    }
}
