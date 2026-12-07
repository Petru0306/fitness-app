package com.odyssey.fitnessapp.e2e

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.CustomFoodDraft
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/**
 * Nutrition across two "phones" against a real backend, including a real Open Food Facts search.
 * Runs only when FITNESS_E2E_URL is set; creates an account `e2e-...@example.invalid`.
 */
class NutritionSyncEndToEndTest {

    private val baseUrl: String? = System.getenv("FITNESS_E2E_URL")

    private class Phone(baseUrl: String) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
        val database = LocalDatabase(driver, Dispatchers.IO, tempPhotoDirectory())
        val auth = AuthRepository(MemoryTokenStore(), database)
        val api = FitnessApi(baseUrl, tokenProvider = { auth.currentToken() }).also { auth.api = it }
        val sync = SyncEngine(database, api)
        val foods = FoodRepository(database, api)
        val nutrition = NutritionRepository(database, api)
        val bodyWeight = BodyWeightRepository(database)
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
    fun aDayLoggedOnOnePhoneArrivesIntactOnAnother() {
        val url = baseUrl ?: return println("FITNESS_E2E_URL not set: skipping end-to-end test")
        runBlocking {
            val email = "e2e-${Uuid.random().toString().take(8)}@example.invalid"
            val password = "e2e-password-1"
            val phoneA = Phone(url)
            val phoneB = Phone(url)
            try {
                phoneA.auth.register(email, password)
                phoneA.sync.sync()
                val today = phoneA.nutrition.today()

                val search = phoneA.foods.search("iaurt grecesc")
                assertTrue(search.foods.isNotEmpty(), "Open Food Facts returned nothing")
                println("search complete=${search.complete}: " + search.foods.take(3).map { it.name })
                val product = search.foods.first()
                phoneA.foods.remember(product)
                phoneA.nutrition.log(today, Meal.BREAKFAST, product, 150_00)

                val ownId = phoneA.foods.saveCustom(
                    CustomFoodDraft(null, "Ciorbă de burtă", "", Nutrients(62_50, 5_10, 3_20, 3_45), 350_00, "1 bol")
                )
                phoneA.nutrition.log(today, Meal.LUNCH, phoneA.foods.food(ownId)!!, 412_35)
                phoneA.profile.setWeightUnit(WeightUnit.LBS)
                phoneA.bodyWeight.log(today, WeightUnit.LBS.toMilli(180_00))
                phoneA.nutrition.setGoal(2400, 180, 250, 75)
                val report = phoneA.sync.sync()
                assertEquals(emptyList(), report.rejected)
                val dayA = phoneA.nutrition.observeDay(today).first()

                phoneB.auth.login(email, password)
                phoneB.sync.sync()
                val dayB = phoneB.nutrition.observeDay(today).first()
                assertEquals(dayA.total, dayB.total)
                assertEquals(product.name, dayB.meals.getValue(Meal.BREAKFAST).single().name)
                assertEquals(412_35, dayB.meals.getValue(Meal.LUNCH).single().gramsX100)
                assertEquals(2400, dayB.goal?.kcal)
                assertEquals("180", WeightUnit.LBS.format(phoneB.bodyWeight.observeDaily().first().single().weightMilli, withUnit = false))
                assertEquals(350_00, phoneB.foods.food(ownId)?.servingGramsX100)

                // B deletes the custom food; A keeps the lunch it logged from it.
                phoneB.foods.deleteCustom(ownId)
                phoneB.sync.sync()
                phoneA.sync.sync()
                assertNull(phoneA.foods.food(ownId))
                val lunch = phoneA.nutrition.observeDay(today).first().meals.getValue(Meal.LUNCH).single()
                assertNull(lunch.foodId)
                assertEquals("Ciorbă de burtă", lunch.name)
                println("e2e account: $email")
            } finally {
                phoneA.driver.close()
                phoneB.driver.close()
            }
        }
    }
}
