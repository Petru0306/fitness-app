package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.core.toX100
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.FoodDto
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Food
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.Nutrients
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** A food that can be logged; nutrients per 100 g, x100. */
data class FoodItem(
    val id: String,
    val custom: Boolean,
    val name: String,
    val brand: String?,
    val nutrients: Nutrients,
    val servingGramsX100: Long? = null,
    val servingLabel: String? = null,
    val barcode: String? = null,
)

/** What a scanned barcode turned out to be. */
sealed interface BarcodeOutcome {
    data class Found(val food: FoodItem) : BarcodeOutcome
    /** The product is known but lacks values needed to log it; [name]/[brand] help create it as an own food. */
    data class Incomplete(val name: String?, val brand: String?) : BarcodeOutcome
    data object NotFound : BarcodeOutcome
    /** Not on the phone, and the server can't be reached. */
    data object Offline : BarcodeOutcome
    /** The server couldn't ask Open Food Facts right now. */
    data object Unavailable : BarcodeOutcome
}

data class FoodSearchResult(
    val foods: List<FoodItem>,
    /** False when only foods on the phone were searched (offline) or the server could not ask Open Food Facts. */
    val complete: Boolean,
    val offline: Boolean,
)

data class CustomFoodDraft(
    val id: String?,
    val name: String,
    val brand: String,
    val nutrients: Nutrients,
    val servingGramsX100: Long?,
    val servingLabel: String,
)

/** Why a custom food cannot be saved; the editor shows it next to the offending input. */
enum class FoodProblem { NAME_MISSING, NAME_TOO_LONG, KCAL_OUT_OF_RANGE, MACRO_OUT_OF_RANGE, SERVING_OUT_OF_RANGE, LABEL_TOO_LONG }

class FoodValidationException(val problem: FoodProblem) : IllegalArgumentException(problem.name)

class FoodRepository(
    private val database: LocalDatabase,
    private val api: FitnessApi,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    fun observeCustomFoods(): Flow<List<FoodItem>> =
        db.foodQueries.selectCustom().asFlow().mapToList(database.io).map { rows -> rows.map { it.toItem() } }

    suspend fun food(id: String): FoodItem? = withContext(database.io) {
        db.foodQueries.selectById(id).executeAsOneOrNull()?.toItem()
    }

    /**
     * The user's own foods matching [query] first, then the server's results (Open Food Facts).
     * Offline, it searches what is on the phone: custom foods and products picked before.
     * Throws [ApiException.Unauthorized] so the caller can ask for a new sign-in.
     */
    suspend fun search(query: String): FoodSearchResult {
        val local = searchLocally(query)
        val remote = try {
            api.searchFoods(query.trim())
        } catch (e: ApiException.Unauthorized) {
            throw e
        } catch (e: ApiException) {
            return FoodSearchResult(local, complete = false, offline = true)
        }
        // Local custom foods win: they may hold edits the server hasn't received yet.
        val customs = local.filter { it.custom }
        val shown = customs.mapTo(HashSet()) { it.id }
        val fromServer = remote.results.map { it.toItem() }.filter { shown.add(it.id) }
        return FoodSearchResult(customs + fromServer, complete = remote.complete, offline = false)
    }

    private suspend fun searchLocally(query: String): List<FoodItem> = withContext(database.io) {
        val pattern = "%" + escapeLike(query.trim().lowercase()) + "%"
        db.foodQueries.search(pattern, LOCAL_RESULTS).executeAsList().map { it.toItem() }
    }

    /**
     * A product by its barcode: from the phone when it was scanned or picked before (works offline),
     * else from the server (Open Food Facts). A product found online is kept on the phone.
     * Throws [ApiException.Unauthorized] so the caller can ask for a new sign-in.
     */
    suspend fun lookupBarcode(rawBarcode: String): BarcodeOutcome {
        val barcode = rawBarcode.trim()
        if (!isBarcode(barcode)) return BarcodeOutcome.NotFound
        withContext(database.io) {
            db.foodQueries.selectByBarcode(barcodeVariants(barcode)).executeAsOneOrNull()?.toItem()
        }?.let { return BarcodeOutcome.Found(it) }
        val response = try {
            api.lookupBarcode(barcode)
        } catch (e: ApiException.Unauthorized) {
            throw e
        } catch (e: ApiException.Network) {
            return BarcodeOutcome.Offline
        } catch (e: ApiException) {
            return BarcodeOutcome.Unavailable
        }
        return when (response.status) {
            "found" -> response.food?.toItem()?.let { food ->
                remember(food)
                BarcodeOutcome.Found(food)
            } ?: BarcodeOutcome.Unavailable
            "incomplete" -> BarcodeOutcome.Incomplete(response.name, response.brand)
            else -> BarcodeOutcome.NotFound
        }
    }

    /** Keeps a product picked from the search on the phone, so it can be found and logged again offline. */
    suspend fun remember(food: FoodItem) = withContext(database.io) {
        if (food.custom) return@withContext
        db.foodQueries.upsert(
            Food(food.id, false, food.barcode, food.name, food.brand, food.nutrients.kcalX100, food.nutrients.proteinX100,
                food.nutrients.carbsX100, food.nutrients.fatX100, food.servingGramsX100, food.servingLabel, 0)
        )
    }

    fun validate(draft: CustomFoodDraft): FoodProblem? {
        val name = draft.name.trim()
        val n = draft.nutrients
        return when {
            name.isEmpty() -> FoodProblem.NAME_MISSING
            name.length > NutritionRules.MAX_NAME_LENGTH || draft.brand.trim().length > NutritionRules.MAX_NAME_LENGTH ->
                FoodProblem.NAME_TOO_LONG
            n.kcalX100 !in 0..NutritionRules.MAX_KCAL_X100 -> FoodProblem.KCAL_OUT_OF_RANGE
            listOf(n.proteinX100, n.carbsX100, n.fatX100).any { it !in 0..NutritionRules.MAX_MACRO_X100 } ->
                FoodProblem.MACRO_OUT_OF_RANGE
            draft.servingGramsX100 != null && draft.servingGramsX100 !in 1..NutritionRules.MAX_GRAMS_X100 ->
                FoodProblem.SERVING_OUT_OF_RANGE
            draft.servingLabel.trim().length > NutritionRules.MAX_SERVING_LABEL_LENGTH -> FoodProblem.LABEL_TOO_LONG
            else -> null
        }
    }

    /** Works offline: the food exists locally at once and is queued for the next push. Returns its id. */
    suspend fun saveCustom(draft: CustomFoodDraft): String = withContext(database.io) {
        validate(draft)?.let { throw FoodValidationException(it) }
        val id = draft.id ?: newId()
        db.transaction {
            val previous = db.foodQueries.selectById(id).executeAsOneOrNull()
            require(previous == null || previous.custom) { "Only custom foods can be edited" }
            val stamp = clock.nextStamp(previous?.modified_at)
            val label = draft.servingLabel.trim().takeIf { it.isNotEmpty() && draft.servingGramsX100 != null }
            db.foodQueries.upsert(
                Food(id, true, null, draft.name.trim(), draft.brand.trim().ifEmpty { null }, draft.nutrients.kcalX100,
                    draft.nutrients.proteinX100, draft.nutrients.carbsX100, draft.nutrients.fatX100,
                    draft.servingGramsX100, label, stamp)
            )
            db.outboxQueries.enqueue(EntityType.FOOD.wire, id, Operation.UPSERT, null, stamp)
        }
        id
    }

    /** Logged days keep the values they were logged with. */
    suspend fun deleteCustom(id: String) = withContext(database.io) {
        val now = clock.nowMicros()
        db.transaction {
            db.foodQueries.deleteById(id)
            db.foodLogQueries.unlinkFood(id)
            db.outboxQueries.enqueue(EntityType.FOOD.wire, id, Operation.DELETE, now, now)
        }
    }

    private companion object {
        const val LOCAL_RESULTS = 30L
    }
}

/** EAN-8, UPC-A, EAN-13 or GTIN-14: what the scanner reads and the server accepts. */
fun isBarcode(value: String): Boolean = value.length in setOf(8, 12, 13, 14) && value.all { it in '0'..'9' }

/** A UPC-A and the same product's EAN-13 (with a leading zero) are one product. */
internal fun barcodeVariants(barcode: String): List<String> = buildList {
    add(barcode)
    if (barcode.length == 12) add("0$barcode")
    if (barcode.length == 13 && barcode.startsWith("0")) add(barcode.substring(1))
}

internal fun escapeLike(value: String): String =
    value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

private fun Food.toItem() = FoodItem(
    id = id,
    custom = custom,
    name = name,
    brand = brand,
    nutrients = Nutrients(kcal_x100, protein_x100, carbs_x100, fat_x100),
    servingGramsX100 = serving_grams_x100,
    servingLabel = serving_label,
    barcode = barcode,
)

private fun FoodDto.toItem() = FoodItem(
    id = id,
    custom = source == "custom",
    name = name,
    brand = brand,
    nutrients = Nutrients(toX100(kcalPer100g), toX100(proteinPer100g), toX100(carbsPer100g), toX100(fatPer100g)),
    servingGramsX100 = servingGrams?.let(::toX100),
    servingLabel = servingLabel,
    barcode = barcode,
)
