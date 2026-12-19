package com.odyssey.fitnessapp.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.seedLibrary
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.data.timer.RestAlarm
import com.odyssey.fitnessapp.data.timer.RestTimer
import com.odyssey.fitnessapp.ui.workout.ActiveWorkoutState
import com.odyssey.fitnessapp.ui.workout.ActiveWorkoutViewModel
import com.odyssey.fitnessapp.ui.workout.SetInput
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Logging from the card: an empty row stands for its target, and the rest follows the effort. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private lateinit var driver: JdbcSqliteDriver
    private lateinit var database: LocalDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var timer: RestTimer
    private lateinit var vm: ActiveWorkoutViewModel
    private lateinit var open: () -> ActiveWorkoutViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        inMemoryDatabase(main).let { (d, db) -> driver = d; database = db }
        database.db.localStateQueries.upsertProfile("u-1", "a@b.c", "kg")
        database.seedLibrary()
        workouts = WorkoutRepository(database)
        timer = RestTimer(database, object : RestAlarm {
            override val canAlertOnTime = true
            override fun schedule(endsAt: Instant, exerciseName: String) = Unit
            override fun cancel() = Unit
            override fun requestOnTimePermission() = Unit
        }, background)
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) })
        val auth = AuthRepository(object : TokenStore {
            override suspend fun read(): String? = null
            override suspend fun write(token: String) = Unit
            override suspend fun clear() = Unit
        }, database)
        open = {
            ActiveWorkoutViewModel(workouts, ProfileRepository(database, api), TrainingProfileRepository(database), timer,
                SyncCoordinator(background, SyncEngine(database, api), auth))
        }
    }

    @AfterTest
    fun tearDown() {
        background.cancel()
        driver.close()
        Dispatchers.resetMain()
    }

    /** A finished workout with these sets of e-1 (kg x 1000, reps), then a new one with it added. */
    private suspend fun startAfter(vararg sets: Pair<Long, Int>) {
        if (sets.isNotEmpty()) {
            val before = workouts.start(null)
            sets.forEach { (weight, reps) -> workouts.logSet(before, "ex-bench", weight, reps, false, null) }
            workouts.finish(before)
        }
        workouts.addExercise(workouts.start(null), "ex-bench")
        vm = open()
    }

    private suspend fun workout(): Workout =
        (vm.state.first { (it as? ActiveWorkoutState.Active)?.workout?.exercises?.isNotEmpty() == true } as ActiveWorkoutState.Active).workout

    @Test
    fun theCheckOnAnEmptyRowLogsTheTarget() = runTest(main) {
        startAfter(60_000L to 9, 60_000L to 8)
        backgroundScope.launch { vm.state.collect {} }
        vm.contexts.first { "ex-bench" in it }
        val target = vm.targets(workout().exercises.single()).first()
        assertEquals(6_000, target.weightHundredths)

        vm.logSet(workout(), workout().exercises.single())
        val set = workout().exercises.single().sets.single()
        assertEquals(60_000L to target.reps, set.weightMilli to set.reps)
        // The effort is never assumed.
        assertEquals(null, set.rir)
    }

    @Test
    fun whatIsTypedReplacesOnlyThatField() = runTest(main) {
        startAfter(60_000L to 9, 60_000L to 8)
        backgroundScope.launch { vm.state.collect {} }
        vm.contexts.first { "ex-bench" in it }
        vm.onInputChange("ex-bench", SetInput(reps = "7"))
        vm.logSet(workout(), workout().exercises.single())
        assertEquals(60_000L to 7, workout().exercises.single().sets.single().let { it.weightMilli to it.reps })

        vm.onInputChange("ex-bench", SetInput(warmup = true))
        vm.logSet(workout(), workout().exercises.single())
        assertEquals(Triple(30_000L, 10, true), workout().exercises.single().sets.last().let { Triple(it.weightMilli, it.reps, it.warmup) })
    }

    @Test
    fun withNothingToGoByTheWeightIsAskedFor() = runTest(main) {
        startAfter()
        backgroundScope.launch { vm.state.collect {} }
        vm.contexts.first { "ex-bench" in it }
        vm.logSet(workout(), workout().exercises.single())
        assertEquals(Strings.weightInvalid, vm.inputs.value.getValue("ex-bench").error)
        assertTrue(workout().exercises.single().sets.isEmpty())
    }

    @Test
    fun answeringTheEffortAdjustsTheRunningRest() = runTest(main) {
        startAfter(60_000L to 9)
        backgroundScope.launch { vm.state.collect {} }
        vm.contexts.first { "ex-bench" in it }
        vm.logSet(workout(), workout().exercises.single())
        val before = assertNotNull(timer.state.value).totalSeconds
        fun exercise() = (vm.state.value as ActiveWorkoutState.Active).workout.exercises.single()
        vm.rateSet(exercise(), exercise().sets.single(), 0)
        val harder = timer.state.value!!.totalSeconds
        assertTrue(harder > before)
        vm.rateSet(exercise(), exercise().sets.single(), 3)
        assertEquals(before, timer.state.value!!.totalSeconds)
    }
}
