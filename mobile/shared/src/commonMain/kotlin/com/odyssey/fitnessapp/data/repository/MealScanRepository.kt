package com.odyssey.fitnessapp.data.repository

import com.odyssey.fitnessapp.core.toX100
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.NutritionRules

/** A food estimated from a meal photo or description, as the user reviews it before logging. Values x100. */
data class ScannedFood(val name: String, val gramsX100: Long, val nutrients: Nutrients)

data class MealScanAvailability(val enabled: Boolean, val dailyLimit: Int, val remainingToday: Int)

sealed interface ScanOutcome {
    data class Estimated(val foods: List<ScannedFood>, val note: String?, val remainingToday: Int) : ScanOutcome
    /** Today's allowance is used up. */
    data object LimitReached : ScanOutcome
    /** The server has no model configured, or the model failed (the scan isn't counted). */
    data object Unavailable : ScanOutcome
    data object Offline : ScanOutcome
    /** The server refused the request (not a usable image, too large, or an empty description). */
    data object Rejected : ScanOutcome
}

/**
 * AI meal estimates from a photo, a description, or both: online only. The photo is shrunk and
 * re-encoded on the phone (which also drops its metadata, GPS included) before it is shown or sent;
 * the server forwards it to the model and keeps nothing. It is never written to the phone's storage.
 */
class MealScanRepository(
    private val api: FitnessApi,
    private val images: ImageProcessor,
) {
    /** Null when the server can't be reached. */
    suspend fun availability(): MealScanAvailability? = try {
        api.mealScanStatus().let { MealScanAvailability(it.enabled, it.dailyLimit, it.remainingToday) }
    } catch (e: ApiException.Unauthorized) {
        throw e
    } catch (e: ApiException) {
        null
    }

    /** The picture as it will be shown and sent: upright JPEG, at most 1600 px, no metadata. Null if unreadable. */
    suspend fun preparePhoto(picture: ByteArray): ByteArray? = try {
        images.prepare(picture)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }

    /**
     * Estimates from a photo already passed through [preparePhoto], a description, or both.
     * @throws ApiException.Unauthorized when the session expired
     */
    suspend fun estimate(photo: ByteArray?, description: String?): ScanOutcome {
        val text = description?.trim()?.take(MAX_DESCRIPTION_LENGTH)?.takeIf { it.isNotEmpty() }
        if (photo == null && text == null) return ScanOutcome.Rejected
        val response = try {
            api.estimateMeal(photo, text)
        } catch (e: ApiException.Unauthorized) {
            throw e
        } catch (e: ApiException.Network) {
            return ScanOutcome.Offline
        } catch (e: ApiException.Validation) {
            return ScanOutcome.Rejected
        } catch (e: ApiException.Server) {
            return when (e.status) {
                429 -> ScanOutcome.LimitReached
                413, 415 -> ScanOutcome.Rejected
                else -> ScanOutcome.Unavailable
            }
        }
        val foods = response.foods.mapNotNull { dto ->
            val food = ScannedFood(
                name = dto.name.trim().take(NutritionRules.MAX_NAME_LENGTH),
                gramsX100 = toX100(dto.grams),
                nutrients = Nutrients(toX100(dto.kcalPer100g), toX100(dto.proteinPer100g), toX100(dto.carbsPer100g),
                    toX100(dto.fatPer100g)),
            )
            food.takeIf { isLoggable(it) }
        }
        return ScanOutcome.Estimated(foods, response.note?.takeIf { it.isNotBlank() }, response.remainingToday)
    }

    companion object {
        /** The server's limit on a description. */
        const val MAX_DESCRIPTION_LENGTH = 1000
    }

    fun isLoggable(food: ScannedFood): Boolean =
        food.name.isNotBlank() && food.name.length <= NutritionRules.MAX_NAME_LENGTH &&
            food.gramsX100 in 1..NutritionRules.MAX_GRAMS_X100 && NutritionRules.validNutrients(food.nutrients)
}
