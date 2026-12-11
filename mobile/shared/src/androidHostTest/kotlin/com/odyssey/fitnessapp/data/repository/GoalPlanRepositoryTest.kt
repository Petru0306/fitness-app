package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.GoalCoachDto
import com.odyssey.fitnessapp.data.remote.GoalPlanDto
import com.odyssey.fitnessapp.data.remote.GoalQuestionnaireDto
import com.odyssey.fitnessapp.domain.BodyGoal
import com.odyssey.fitnessapp.domain.CarbPreference
import com.odyssey.fitnessapp.domain.GoalAnswers
import com.odyssey.fitnessapp.domain.Occupation
import com.odyssey.fitnessapp.domain.Pace
import com.odyssey.fitnessapp.domain.Sex
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class GoalPlanRepositoryTest {
    private var driver: JdbcSqliteDriver? = null
    private var sent: GoalQuestionnaireDto? = null
    private var reachable = true

    private val complete = GoalAnswers(
        goal = BodyGoal.LOSE_FAT, description = "  abdomen vizibil ", sex = Sex.MALE, age = 30, heightCm = 180.0,
        weightKg = 80.0, occupation = Occupation.SEDENTARY, sessionsPerWeek = 4, minutesPerSession = 60,
        pace = Pace.MODERATE, targetWeightKg = 74.0, carbPreference = CarbPreference.BALANCED,
    )

    private val plan = GoalPlanDto(
        kcal = 1890, proteinG = 176, carbsG = 179, fatG = 64, restingKcal = 1780, maintenanceKcal = 2328,
        exerciseKcal = 192, adjustmentKcal = -440, formula = "MIFFLIN_ST_JEOR", weeklyChangeKg = -0.4, weeksToTarget = 15,
        targetWeightKg = 74.0, proteinPerKg = 2.2, limitedByFloor = false, goal = BodyGoal.LOSE_FAT, pace = Pace.MODERATE,
        carbPreference = CarbPreference.BALANCED, coach = GoalCoachDto("Vrei să slăbești.", listOf("Proteine")),
        coachStatus = "USED", coachRemainingToday = 4,
    )

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun TestScope.setUp(): Pair<LocalDatabase, GoalPlanRepository> {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        val engine = MockEngine { request ->
            if (!reachable) return@MockEngine respondError(HttpStatusCode.ServiceUnavailable)
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            when (request.url.encodedPath) {
                "/api/nutrition/goals/plan" -> {
                    sent = ApiJson.decodeFromString(GoalQuestionnaireDto.serializer(), request.body.toByteArray().decodeToString())
                    respond(ApiJson.encodeToString(GoalPlanDto.serializer(), plan), HttpStatusCode.OK, json)
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = engine)
        return database to GoalPlanRepository(database, api)
    }

    @Test
    fun theAnswersGoToTheServerAsAskedAndTheProposalComesBack() = runTest {
        val (_, repo) = setUp()
        val outcome = repo.plan(complete)
        assertIs<GoalPlanOutcome.Planned>(outcome)
        assertEquals(1890, outcome.plan.kcal)
        assertEquals(listOf("Proteine"), outcome.plan.coach?.tips)
        val request = sent!!
        assertEquals(BodyGoal.LOSE_FAT, request.goal)
        assertEquals("abdomen vizibil", request.description)
        assertEquals(74.0, request.targetWeightKg)
        assertNull(request.bodyFatPercent)
    }

    @Test
    fun leavingTheGoalToTheCoachSendsNoGoalPaceOrTarget() = runTest {
        val (_, repo) = setUp()
        repo.plan(complete.copy(decideForMe = true, goal = null))
        val request = sent!!
        assertNull(request.goal)
        assertNull(request.pace)
        assertNull(request.targetWeightKg)
        assertEquals("abdomen vizibil", request.description)
    }

    @Test
    fun anUnfinishedQuestionnaireIsNotSent() = runTest {
        val (_, repo) = setUp()
        assertIs<GoalPlanOutcome.Failed>(repo.plan(complete.copy(occupation = null)))
        assertNull(sent)
    }

    @Test
    fun theAnswersStayOnThePhoneAndGoAwayAtSignOut() = runTest {
        val (database, repo) = setUp()
        assertNull(repo.savedAnswers())
        repo.saveAnswers(complete)
        assertEquals(complete, repo.savedAnswers())
        database.wipe()
        assertNull(repo.savedAnswers())
    }

    @Test
    fun offlineTheCoachIsUnknown() = runTest {
        val (_, repo) = setUp()
        reachable = false
        assertNull(repo.availability())
    }
}
