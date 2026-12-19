package com.odyssey.fitnessapp.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.GoalPlanRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.domain.BodyGoal
import com.odyssey.fitnessapp.domain.Experience
import com.odyssey.fitnessapp.domain.GoalStep
import com.odyssey.fitnessapp.domain.GymType
import com.odyssey.fitnessapp.domain.Occupation
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingProfileRules
import com.odyssey.fitnessapp.ui.nutrition.GoalPlannerViewModel
import com.odyssey.fitnessapp.ui.setup.ProfileSetupViewModel
import com.odyssey.fitnessapp.ui.setup.SetupStage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The setup after sign-in, with the server unreachable: everything but the targets works offline. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileSetupViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private lateinit var driver: JdbcSqliteDriver
    private lateinit var database: LocalDatabase
    private lateinit var profiles: TrainingProfileRepository
    private lateinit var api: FitnessApi
    private lateinit var sync: SyncCoordinator
    private lateinit var auth: AuthRepository

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
        inMemoryDatabase(main).let { (d, db) -> driver = d; database = db }
        database.db.localStateQueries.upsertProfile("u-1", "a@b.c", "kg")
        profiles = TrainingProfileRepository(database)
        api = FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) })
        auth = AuthRepository(object : TokenStore {
            override suspend fun read(): String? = null
            override suspend fun write(token: String) = Unit
            override suspend fun clear() = Unit
        }, database)
        sync = SyncCoordinator(background, SyncEngine(database, api), auth)
    }

    @AfterTest
    fun tearDown() {
        background.cancel()
        driver.close()
        Dispatchers.resetMain()
    }

    private fun setup() = ProfileSetupViewModel(profiles, NutritionRepository(database, api), sync)

    private fun ProfileSetupViewModel.answerEverything() {
        answer { it.copy(focus = TrainingFocus.HYPERTROPHY) }; next()
        answer { it.copy(experience = Experience.INTERMEDIATE) }; next()
        answer { it.copy(daysPerWeek = 4, sessionMinutes = 60) }; next()
        answer { TrainingProfileRules.withGym(it, GymType.HOME) }; next()
        answer { it.copy(guided = true) }; next()
    }

    @Test
    fun theAnswersAreSavedTogetherThenTargetsAreOffered() = runTest(main) {
        val vm = setup()
        vm.next() // nothing chosen: stays
        assertEquals(0, vm.state.value.step)
        vm.answer { it.copy(focus = TrainingFocus.STRENGTH) }
        vm.next()
        assertNull(profiles.current())
        vm.previous()
        vm.answerEverything()

        assertEquals(SetupStage.TARGETS_OFFER, vm.state.first { it.stage != SetupStage.QUESTIONS }.stage)
        val saved = profiles.current()!!
        assertEquals(TrainingFocus.HYPERTROPHY, saved.focus)
        assertEquals(4, saved.daysPerWeek)
        assertTrue(TrainingProfileRules.complete(saved))
    }

    @Test
    fun laterLeavesWithoutHalfAProfileAndIsNotAskedAgain() = runTest(main) {
        database.db.localStateQueries.putValue("pull_cursor", "2026-12-18T00:00:00Z")
        assertTrue(profiles.needsSetup { })
        val vm = setup()
        vm.answer { it.copy(focus = TrainingFocus.STRENGTH) }
        vm.next()
        vm.leave()
        assertEquals(SetupStage.DONE, vm.state.value.stage)
        assertNull(profiles.current())
        assertFalse(profiles.needsSetup { })
    }

    @Test
    fun theTargetsQuestionsReuseTheSetupAndFeedTheProfileAndTheWeightLog() = runTest(main) {
        setup().answerEverything()
        val bodyWeight = BodyWeightRepository(database)
        val vm = GoalPlannerViewModel(GoalPlanRepository(database, api), NutritionRepository(database, api), bodyWeight,
            WorkoutRepository(database), ProfileRepository(database, api), auth, profiles, sync, onboarding = true)
        val loaded = vm.state.first { it.loaded }
        assertFalse(GoalStep.TRAINING in loaded.steps)
        assertEquals(4 to 60, loaded.answers.sessionsPerWeek to loaded.answers.minutesPerSession)

        vm.answer { it.copy(goal = BodyGoal.MAINTAIN, sex = Sex.MALE, occupation = Occupation.SEDENTARY) }
        vm.editBirthDate("12041995")
        vm.editHeight("181,5")
        vm.editWeight("82.4")
        while (!vm.state.value.isLastStep) vm.next()
        vm.next()
        vm.state.first { it.error != null && !it.planning } // the server is down: no plan, but nothing typed is lost

        val profile = profiles.current()!!
        assertEquals(Sex.MALE, profile.sex)
        assertEquals("1995-04-12", profile.birthDate.toString())
        assertEquals(181.5, profile.heightCm)
        assertEquals(TrainingFocus.HYPERTROPHY, profile.focus)
        assertEquals(82_400, bodyWeight.observeDaily().first().single().weightMilli)

        // A typo corrected and calculated again corrects the weight too.
        vm.editWeight("81.4")
        vm.next()
        // Hangs (and times out) if the second value never arrives.
        val corrected = bodyWeight.observeDaily().first { it.last().weightMilli != 82_400L }
        assertEquals(81_400, corrected.single().weightMilli)
    }
}
