package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.FoodDto
import com.odyssey.fitnessapp.data.remote.FoodSearchResponseDto
import com.odyssey.fitnessapp.data.remote.NutritionGoalDto
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.Nutrients
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class NutritionRepositoryTest {
    private var driver: JdbcSqliteDriver? = null
    private val clock = MutableClock()
    private val day = LocalDate(2026, 12, 1)

    /** null = the server is unreachable. */
    private var searchResponse: FoodSearchResponseDto? = null
    private var goalsAnswer: List<NutritionGoalDto>? = null

    private val yogurt = FoodItem("off-1", false, "Iaurt grecesc", "Monor", Nutrients(129_00, 6_30, 3_40, 10_00), 150_00, "1 pahar")
    private val chicken = FoodItem("off-2", false, "Piept de pui", null, Nutrients(110_00, 23_10, 0, 1_20))

    @AfterTest
    fun close() {
        driver?.close()
    }

    private class Fixture(val database: LocalDatabase, val foods: FoodRepository, val nutrition: NutritionRepository,
                          val bodyWeight: BodyWeightRepository)

    private fun TestScope.setUp(): Fixture {
        val (d, database) = inMemoryDatabase(UnconfinedTestDispatcher(testScheduler))
        driver = d
        val engine = MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            when {
                request.url.encodedPath == "/api/foods/search" ->
                    searchResponse?.let { respond(ApiJson.encodeToString(it), HttpStatusCode.OK, json) }
                        ?: respondError(HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath == "/api/nutrition/goals" && request.method == HttpMethod.Put ->
                    goalsAnswer?.let { respond(ApiJson.encodeToString(it), HttpStatusCode.OK, json) }
                        ?: respondError(HttpStatusCode.ServiceUnavailable)
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = engine)
        return Fixture(
            database,
            FoodRepository(database, api, clock),
            NutritionRepository(database, api, clock, timeZone = { TimeZone.UTC }),
            BodyWeightRepository(database, clock),
        )
    }

    @Test
    fun aDayAddsUpExactlyPerMealAndAgainstTheGoalInForce() = runTest {
        val f = setUp()
        f.database.db.foodLogQueries.insertGoal(com.odyssey.fitnessapp.db.Nutrition_goal("2026-11-01", 2500, 180, 250, 80))
        f.database.db.foodLogQueries.insertGoal(com.odyssey.fitnessapp.db.Nutrition_goal("2026-12-02", 2000, 180, 150, 70))

        f.nutrition.log(day, Meal.BREAKFAST, yogurt, 150_00)
        clock.advance(1.seconds)
        f.nutrition.log(day, Meal.LUNCH, chicken, 203_50)
        clock.advance(1.seconds)
        f.nutrition.log(day.plus(DatePeriod(days = 1)), Meal.LUNCH, chicken, 100_00)

        val log = f.nutrition.observeDay(day).first()
        assertEquals(listOf("Iaurt grecesc"), log.meals.getValue(Meal.BREAKFAST).map { it.name })
        assertEquals(193_50, log.mealTotals.getValue(Meal.BREAKFAST).kcalX100) // 150 g x 129 kcal / 100 g
        assertEquals(223_85, log.mealTotals.getValue(Meal.LUNCH).kcalX100)     // 203.5 g x 110
        assertEquals(417_35, log.total.kcalX100)
        assertEquals(56_46, log.total.proteinX100)                             // 9.45 + 47.0085, rounded once
        assertEquals(2500, log.goal?.kcal)
        assertEquals(2000, f.nutrition.observeDay(day.plus(DatePeriod(days = 1))).first().goal?.kcal)
        assertEquals(3, f.database.db.outboxQueries.countPending().executeAsOne())
    }

    @Test
    fun editingAndDeletingAnEntryIsQueuedForSync() = runTest {
        val f = setUp()
        val id = f.nutrition.log(day, Meal.SNACK, yogurt, 150_00)
        val stamp = f.database.db.foodLogQueries.selectById(id).executeAsOne().modified_at

        f.nutrition.update(id, Meal.DINNER, 200_00)
        val edited = f.database.db.foodLogQueries.selectById(id).executeAsOne()
        assertEquals("dinner", edited.meal)
        assertEquals(200_00, edited.quantity_grams_x100)
        assertTrue(edited.modified_at > stamp, "an edit in the same instant must still be newer")

        f.nutrition.delete(id)
        assertNull(f.database.db.foodLogQueries.selectById(id).executeAsOneOrNull())
        assertEquals("delete", f.database.db.outboxQueries.selectOne("food_entry", id).executeAsOne().operation)
        assertFailsWith<IllegalArgumentException> { f.nutrition.log(day, Meal.SNACK, yogurt, 0) }
        assertFailsWith<IllegalArgumentException> { f.nutrition.log(day, Meal.SNACK, yogurt, 5000_01) }
    }

    @Test
    fun undoingADeletionBringsTheSameEntryBackAndWinsOverTheDeletion() = runTest {
        val f = setUp()
        val id = f.nutrition.log(day, Meal.LUNCH, chicken, 203_50)
        val before = f.database.db.foodLogQueries.selectById(id).executeAsOne()

        val deleted = f.nutrition.delete(id)!!
        val deletedAt = f.database.db.outboxQueries.selectOne("food_entry", id).executeAsOne().deleted_at!!
        assertNull(f.nutrition.delete(id), "already gone: nothing more to undo")
        // The deletion may have reached the server before the undo.
        f.database.db.outboxQueries.remove("food_entry", id)
        f.nutrition.restore(deleted)

        val after = f.database.db.foodLogQueries.selectById(id).executeAsOne()
        assertEquals(before, after.copy(modified_at = before.modified_at))
        assertTrue(after.modified_at > deletedAt, "the same instant on the clock: the undo must still be newer")
        val queued = f.database.db.outboxQueries.selectOne("food_entry", id).executeAsOne()
        assertEquals("upsert", queued.operation)
        assertNull(queued.deleted_at)

        // Once only: a later edit isn't overwritten by a repeated undo.
        f.nutrition.update(id, Meal.DINNER, 100_00)
        f.nutrition.restore(deleted)
        assertEquals(100_00, f.database.db.foodLogQueries.selectById(id).executeAsOne().quantity_grams_x100)
    }

    @Test
    fun recentFoodsAreDistinctNewestFirstWithTheLastQuantity() = runTest {
        val f = setUp()
        f.nutrition.log(day, Meal.BREAKFAST, yogurt, 150_00)
        clock.advance(1.hours)
        f.nutrition.log(day, Meal.LUNCH, chicken, 200_00)
        clock.advance(1.hours)
        f.nutrition.log(day, Meal.DINNER, yogurt, 250_00)

        val recent = f.nutrition.observeRecentFoods().first()
        assertEquals(listOf("Iaurt grecesc" to 250_00L, "Piept de pui" to 200_00L), recent.map { it.food.name to it.lastGramsX100 })
    }

    @Test
    fun searchShowsOwnFoodsFirstAndFallsBackToThePhoneOffline() = runTest {
        val f = setUp()
        val draft = CustomFoodDraft(null, "Iaurt de casă", "", Nutrients(60_00, 3_50, 4_70, 3_00), null, "")
        val ownId = f.foods.saveCustom(draft)
        searchResponse = FoodSearchResponseDto(true, listOf(
            FoodDto(ownId, "custom", null, "Iaurt de casă (server copy)", null, 60.0, 3.5, 4.7, 3.0),
            FoodDto("off-1", "off", "594", "Iaurt grecesc", "Monor", 129.0, 6.3, 3.4, 10.0, 150.0, "1 pahar"),
        ))

        val online = f.foods.search("iaurt")
        assertEquals(listOf("Iaurt de casă", "Iaurt grecesc"), online.foods.map { it.name })
        assertFalse(online.offline)

        f.foods.remember(online.foods[1])
        searchResponse = null
        val offline = f.foods.search("IAURT")
        assertTrue(offline.offline)
        assertEquals(listOf("Iaurt de casă", "Iaurt grecesc"), offline.foods.map { it.name })
        assertEquals(150_00, offline.foods[1].servingGramsX100)
        // LIKE wildcards are literal.
        assertEquals(emptyList(), f.foods.search("%").foods)
    }

    @Test
    fun deletingACustomFoodKeepsTheDaysItWasLoggedOn() = runTest {
        val f = setUp()
        val id = f.foods.saveCustom(CustomFoodDraft(null, "Sarmale", "", Nutrients(180_00, 9_00, 8_00, 12_00), 300_00, "3 bucăți"))
        val entryId = f.nutrition.log(day, Meal.DINNER, f.foods.food(id)!!, 300_00)

        f.foods.deleteCustom(id)

        val entry = f.database.db.foodLogQueries.selectById(entryId).executeAsOne()
        assertNull(entry.food_id)
        assertEquals(540_00, f.nutrition.observeDay(day).first().total.kcalX100)
        assertEquals("delete", f.database.db.outboxQueries.selectOne("food", id).executeAsOne().operation)
    }

    @Test
    fun customFoodsAreValidatedLikeOnTheServer() = runTest {
        val f = setUp()
        val ok = CustomFoodDraft(null, "Pâine", "", Nutrients(250_00, 9_00, 49_00, 3_00), null, "")
        assertNull(f.foods.validate(ok))
        assertEquals(FoodProblem.NAME_MISSING, f.foods.validate(ok.copy(name = "  ")))
        assertEquals(FoodProblem.KCAL_OUT_OF_RANGE, f.foods.validate(ok.copy(nutrients = ok.nutrients.copy(kcalX100 = 1000_01))))
        assertEquals(FoodProblem.MACRO_OUT_OF_RANGE, f.foods.validate(ok.copy(nutrients = ok.nutrients.copy(fatX100 = 100_01))))
        assertEquals(FoodProblem.SERVING_OUT_OF_RANGE, f.foods.validate(ok.copy(servingGramsX100 = 0)))
        assertFailsWith<FoodValidationException> { f.foods.saveCustom(ok.copy(name = "")) }
    }

    @Test
    fun goalsNeedTheServerAndReplaceTheLocalList() = runTest {
        val f = setUp()
        clock.instant = kotlin.time.Instant.parse("2026-12-01T23:30:00Z")
        assertFailsWith<com.odyssey.fitnessapp.data.remote.ApiException> { f.nutrition.setGoal(2200, 170, 220, 70) }

        goalsAnswer = listOf(NutritionGoalDto("2026-11-01", 2500, 180, 250, 80), NutritionGoalDto("2026-12-01", 2200, 170, 220, 70))
        f.nutrition.setGoal(2200, 170, 220, 70)
        assertEquals(listOf(2500, 2200), f.nutrition.observeGoals().first().map { it.kcal })
        assertFailsWith<IllegalArgumentException> { f.nutrition.setGoal(100, 0, 0, 0) }
    }

    @Test
    fun aDayHasOneBodyWeightAndTheLatestChangeIsShown() = runTest {
        val f = setUp()
        f.bodyWeight.log(day, 82_000)
        clock.advance(1.hours)
        f.bodyWeight.log(day, 81_600)
        f.bodyWeight.log(day.plus(DatePeriod(days = 1)), 81_400)
        // Another device logged the same day while offline.
        f.database.db.bodyWeightQueries.upsert(com.odyssey.fitnessapp.db.Body_weight("other", day.toString(), 90_000, 1))

        assertEquals(listOf(81_600L, 81_400L), f.bodyWeight.observeDaily().first().map { it.weightMilli })
        assertEquals(2, f.database.db.bodyWeightQueries.selectOnDay(day.toString()).executeAsList().size)

        f.bodyWeight.delete(day)
        assertEquals(listOf(81_400L), f.bodyWeight.observeDaily().first().map { it.weightMilli })
        assertEquals("delete", f.database.db.outboxQueries.selectOne("body_weight", "other").executeAsOne().operation)
        assertFailsWith<IllegalArgumentException> { f.bodyWeight.log(day, 19_999) }
    }

    @Test
    fun dailyTotalsMatchEachDayAndCarryTheGoalInForce() = runTest {
        val f = setUp()
        f.database.db.foodLogQueries.insertGoal(
            com.odyssey.fitnessapp.db.Nutrition_goal("2026-12-02", 2000, 150, 200, 70),
        )
        val next = day.plus(DatePeriod(days = 1))
        f.nutrition.log(day, Meal.BREAKFAST, yogurt, 173_33)
        f.nutrition.log(day, Meal.LUNCH, chicken, 212_50)
        f.nutrition.log(next, Meal.DINNER, chicken, 99_99)

        val totals = f.nutrition.observeDailyTotals().first()
        assertEquals(setOf(day, next), totals.keys)
        // Same rounding as the day's own screen, to the hundredth.
        assertEquals(f.nutrition.observeDay(day).first().total, totals.getValue(day).first)
        assertEquals(f.nutrition.observeDay(next).first().total, totals.getValue(next).first)
        // The goal starts on the second day.
        assertNull(totals.getValue(day).second)
        assertEquals(2000, totals.getValue(next).second?.kcal)
    }
}
