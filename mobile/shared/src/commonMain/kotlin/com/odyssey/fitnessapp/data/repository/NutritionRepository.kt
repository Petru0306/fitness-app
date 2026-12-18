package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.NutritionGoalDto
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Food_entry
import com.odyssey.fitnessapp.db.Nutrition_goal
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.NutritionGoal
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.NutritionTotals
import com.odyssey.fitnessapp.domain.Nutrients
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

data class LoggedFood(
    val id: String,
    val meal: Meal,
    val foodId: String?,
    val name: String,
    val brand: String?,
    val gramsX100: Long,
    val nutrients: Nutrients,
    val totals: NutritionTotals,
)

data class DayLog(
    val day: LocalDate,
    val meals: Map<Meal, List<LoggedFood>>,
    val mealTotals: Map<Meal, NutritionTotals>,
    val total: NutritionTotals,
    val goal: NutritionGoal?,
)

/** A food logged recently, with how much was eaten last time (to log it again in one tap). */
data class RecentFood(val food: FoodItem, val lastGramsX100: Long)

/** A deleted journal entry, kept only as long as the deletion can be undone. */
class DeletedFoodEntry internal constructor(internal val row: Food_entry, internal val deletedAt: Long)

class NutritionRepository(
    private val database: LocalDatabase,
    private val api: FitnessApi,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val db get() = database.db

    fun today(): LocalDate = clock.todayIn(timeZone())

    fun observeGoals(): Flow<List<NutritionGoal>> =
        db.foodLogQueries.selectGoals().asFlow().mapToList(database.io).map { rows -> rows.map { it.toGoal() } }

    fun observeDay(day: LocalDate): Flow<DayLog> = combine(
        db.foodLogQueries.selectDay(day.toString()).asFlow().mapToList(database.io),
        observeGoals(),
    ) { rows, goals ->
        val entries = rows.map { it.toLogged() }
        val byMeal = Meal.entries.associateWith { meal -> entries.filter { it.meal == meal } }
        DayLog(
            day = day,
            meals = byMeal,
            mealTotals = byMeal.mapValues { (_, list) -> NutritionRules.total(list.map { it.gramsX100 to it.nutrients }) },
            total = NutritionRules.total(entries.map { it.gramsX100 to it.nutrients }),
            goal = NutritionRules.goalFor(day, goals),
        )
    }

    /** Every logged day's totals with the goal in force that day (the progress calendar). */
    fun observeDailyTotals(): Flow<Map<LocalDate, Pair<NutritionTotals, NutritionGoal?>>> = combine(
        db.foodLogQueries.selectDailyTotals().asFlow().mapToList(database.io),
        observeGoals(),
    ) { rows, goals ->
        rows.associate { row ->
            val day = LocalDate.parse(row.logged_on)
            day to (
                NutritionRules.fromProductSums(
                    row.kcal_e4 ?: 0, row.protein_e4 ?: 0, row.carbs_e4 ?: 0, row.fat_e4 ?: 0,
                ) to NutritionRules.goalFor(day, goals)
            )
        }
    }

    fun observeRecentFoods(limit: Long = 30): Flow<List<RecentFood>> =
        db.foodLogQueries.selectRecentFoods(limit).asFlow().mapToList(database.io).map { rows ->
            rows.map {
                RecentFood(
                    food = FoodItem(
                        id = it.food_id ?: "entry:${it.id}",
                        custom = false,
                        name = it.food_name,
                        brand = it.food_brand,
                        nutrients = Nutrients(it.kcal_x100, it.protein_x100, it.carbs_x100, it.fat_x100),
                    ),
                    lastGramsX100 = it.quantity_grams_x100,
                )
            }
        }

    /** Works offline. The food's name and values are copied into the entry. Returns the entry id. */
    suspend fun log(day: LocalDate, meal: Meal, food: FoodItem, gramsX100: Long): String = withContext(database.io) {
        requireGrams(gramsX100)
        val id = newId()
        val stamp = clock.nowMicros()
        // Recent foods that were never linked carry a synthetic id; they are logged unlinked.
        val foodId = food.id.takeUnless { it.startsWith("entry:") }
        db.transaction {
            db.foodLogQueries.upsert(
                Food_entry(id, day.toString(), meal.wire, foodId, food.name, food.brand, gramsX100,
                    food.nutrients.kcalX100, food.nutrients.proteinX100, food.nutrients.carbsX100,
                    food.nutrients.fatX100, stamp)
            )
            db.outboxQueries.enqueue(EntityType.FOOD_ENTRY.wire, id, Operation.UPSERT, null, stamp)
        }
        id
    }

    /**
     * Logs reviewed meal-scan estimates in one go, as entries not linked to any food (works offline).
     * Returns the entry ids.
     */
    suspend fun logScanned(day: LocalDate, meal: Meal, foods: List<ScannedFood>): List<String> = withContext(database.io) {
        foods.forEach {
            requireGrams(it.gramsX100)
            require(it.name.isNotBlank() && it.name.length <= NutritionRules.MAX_NAME_LENGTH) { "Invalid name" }
            require(NutritionRules.validNutrients(it.nutrients)) { "Nutrients out of range" }
        }
        val stamp = clock.nowMicros()
        db.transactionWithResult {
            foods.map { food ->
                val id = newId()
                val n = food.nutrients
                db.foodLogQueries.upsert(
                    Food_entry(id, day.toString(), meal.wire, null, food.name.trim(), null, food.gramsX100,
                        n.kcalX100, n.proteinX100, n.carbsX100, n.fatX100, stamp)
                )
                db.outboxQueries.enqueue(EntityType.FOOD_ENTRY.wire, id, Operation.UPSERT, null, stamp)
                id
            }
        }
    }

    suspend fun update(entryId: String, meal: Meal, gramsX100: Long) = withContext(database.io) {
        requireGrams(gramsX100)
        db.transaction {
            val entry = db.foodLogQueries.selectById(entryId).executeAsOneOrNull() ?: return@transaction
            val stamp = clock.nextStamp(entry.modified_at)
            db.foodLogQueries.upsert(entry.copy(meal = meal.wire, quantity_grams_x100 = gramsX100, modified_at = stamp))
            db.outboxQueries.enqueue(EntityType.FOOD_ENTRY.wire, entryId, Operation.UPSERT, null, stamp)
        }
    }

    /** Returns what was deleted, for [restore]; null if the entry was already gone. */
    suspend fun delete(entryId: String): DeletedFoodEntry? = withContext(database.io) {
        db.transactionWithResult {
            val entry = db.foodLogQueries.selectById(entryId).executeAsOneOrNull() ?: return@transactionWithResult null
            val stamp = clock.nextStamp(entry.modified_at)
            db.foodLogQueries.deleteById(entryId)
            db.outboxQueries.enqueue(EntityType.FOOD_ENTRY.wire, entryId, Operation.DELETE, stamp, stamp)
            DeletedFoodEntry(entry, stamp)
        }
    }

    /**
     * Undoes a [delete]: the same entry, on its day, under its id. Stamped later than the deletion,
     * so it wins on the server too if the deletion was already sent.
     */
    suspend fun restore(deleted: DeletedFoodEntry) = withContext(database.io) {
        val entry = deleted.row
        db.transaction {
            if (db.foodLogQueries.selectById(entry.id).executeAsOneOrNull() != null) return@transaction
            val stamp = clock.nextStamp(deleted.deletedAt)
            db.foodLogQueries.upsert(entry.copy(modified_at = stamp))
            db.outboxQueries.enqueue(EntityType.FOOD_ENTRY.wire, entry.id, Operation.UPSERT, null, stamp)
        }
    }

    fun validateGoal(kcal: Int, proteinG: Int, carbsG: Int, fatG: Int): Boolean =
        kcal in NutritionRules.GOAL_KCAL && listOf(proteinG, carbsG, fatG).all { it in NutritionRules.GOAL_MACRO_GRAMS }

    /**
     * Needs a connection (goals live on the account, like the weight unit). Applies from today on;
     * earlier days keep their goal. Throws [com.odyssey.fitnessapp.data.remote.ApiException] when offline.
     */
    suspend fun setGoal(kcal: Int, proteinG: Int, carbsG: Int, fatG: Int) {
        require(validateGoal(kcal, proteinG, carbsG, fatG)) { "Goal out of range" }
        val goals = api.setNutritionGoal(NutritionGoalDto(today().toString(), kcal, proteinG, carbsG, fatG))
        withContext(database.io) {
            db.transaction {
                db.foodLogQueries.deleteAllGoals()
                goals.forEach { db.foodLogQueries.insertGoal(Nutrition_goal(it.effectiveFrom, it.kcal, it.proteinG, it.carbsG, it.fatG)) }
            }
        }
    }

    private fun requireGrams(gramsX100: Long) =
        require(gramsX100 in 1..NutritionRules.MAX_GRAMS_X100) { "Quantity out of range: $gramsX100" }
}

private fun Food_entry.toLogged(): LoggedFood {
    val nutrients = Nutrients(kcal_x100, protein_x100, carbs_x100, fat_x100)
    return LoggedFood(id, Meal.fromWire(meal), food_id, food_name, food_brand, quantity_grams_x100, nutrients,
        NutritionRules.portion(quantity_grams_x100, nutrients))
}

private fun Nutrition_goal.toGoal() = NutritionGoal(LocalDate.parse(effective_from), kcal, protein_g, carbs_g, fat_g)
