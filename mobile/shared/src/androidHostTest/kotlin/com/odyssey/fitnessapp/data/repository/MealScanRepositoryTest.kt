package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.MealScanResponseDto
import com.odyssey.fitnessapp.data.remote.ScannedFoodDto
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.Nutrients
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class MealScanRepositoryTest {
    private var driver: JdbcSqliteDriver? = null

    /** What the server answers to POST /api/meals/scan: a body, or an error status. */
    private var answer: Any = HttpStatusCode.ServiceUnavailable
    private var sent: ByteArray? = null

    /** Marks pictures as "prepared" so the test sees the phone never sends the original. */
    private val images = object : ImageProcessor {
        override suspend fun prepare(bytes: ByteArray) = byteArrayOf(9) + bytes
        override suspend fun thumbnail(bytes: ByteArray) = bytes
    }

    @AfterTest
    fun close() {
        driver?.close()
    }

    private fun api() = FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { request ->
        sent = (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
        when (val a = answer) {
            is MealScanResponseDto -> respond(ApiJson.encodeToString(a), HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"))
            is HttpStatusCode -> respondError(a)
            is Throwable -> throw a
            else -> error("unexpected answer")
        }
    })

    @Test
    fun estimatesBecomeExactValuesAndTheSentPhotoIsThePreparedOne() = runTest {
        answer = MealScanResponseDto(
            listOf(
                ScannedFoodDto("orez alb fiert", 180.46, 130.0, 2.7, 28.2, 0.3),
                ScannedFoodDto("  ", 100.0, 100.0, 1.0, 1.0, 1.0),
            ),
            note = "Porția e aproximativă.",
            remainingToday = 4,
        )
        val outcome = MealScanRepository(api(), images).scan(byteArrayOf(1, 2, 3))

        assertContentEquals(byteArrayOf(9, 1, 2, 3), sent)
        val estimated = assertIs<ScanOutcome.Estimated>(outcome)
        assertEquals(listOf(ScannedFood("orez alb fiert", 180_46, Nutrients(130_00, 2_70, 28_20, 30))), estimated.foods)
        assertEquals("Porția e aproximativă.", estimated.note)
        assertEquals(4, estimated.remainingToday)
    }

    @Test
    fun failuresMapToWhatTheUserCanDoAboutThem() = runTest {
        val repo = MealScanRepository(api(), images)
        answer = HttpStatusCode.TooManyRequests
        assertEquals(ScanOutcome.LimitReached, repo.scan(byteArrayOf(1)))
        answer = HttpStatusCode.ServiceUnavailable
        assertEquals(ScanOutcome.Unavailable, repo.scan(byteArrayOf(1)))
        answer = HttpStatusCode.PayloadTooLarge
        assertEquals(ScanOutcome.Rejected, repo.scan(byteArrayOf(1)))
        answer = HttpStatusCode.BadRequest
        assertEquals(ScanOutcome.Rejected, repo.scan(byteArrayOf(1)))
        answer = java.io.IOException("no route to host")
        assertEquals(ScanOutcome.Offline, repo.scan(byteArrayOf(1)))
        assertNull(repo.availability())
        answer = HttpStatusCode.Unauthorized
        assertFailsWith<ApiException.Unauthorized> { repo.scan(byteArrayOf(1)) }
    }

    @Test
    fun reviewedEstimatesAreLoggedUnlinkedAndQueuedForSync() = runTest {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        val nutrition = NutritionRepository(database, api(), MutableClock(), timeZone = { TimeZone.UTC })
        val day = LocalDate(2026, 12, 1)
        val rice = ScannedFood("orez alb fiert", 180_00, Nutrients(130_00, 2_70, 28_20, 30))
        val chicken = ScannedFood("piept de pui la grătar", 150_00, Nutrients(165_00, 31_00, 0, 3_60))

        val ids = nutrition.logScanned(day, Meal.DINNER, listOf(rice, chicken))

        val log = nutrition.observeDay(day).first()
        val dinner = log.meals.getValue(Meal.DINNER)
        assertEquals(listOf("orez alb fiert", "piept de pui la grătar"), dinner.map { it.name }.sorted())
        assertEquals(listOf(null, null), dinner.map { it.foodId })
        assertEquals(481_50, log.total.kcalX100) // 180 g x 130 + 150 g x 165
        assertEquals(ids.toSet(), database.db.outboxQueries.selectAll().executeAsList().map { it.entity_id }.toSet())

        assertFailsWith<IllegalArgumentException> {
            nutrition.logScanned(day, Meal.DINNER, listOf(rice.copy(nutrients = Nutrients(130_00, 101_00, 0, 0))))
        }
        assertEquals(2, nutrition.observeDay(day).first().meals.getValue(Meal.DINNER).size)
    }
}
