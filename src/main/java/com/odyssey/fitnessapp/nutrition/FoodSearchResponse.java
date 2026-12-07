package com.odyssey.fitnessapp.nutrition;

import java.util.List;

/**
 * @param complete false when Open Food Facts could not be asked: the results then come only
 *                 from the user's custom foods and products cached by earlier searches.
 */
public record FoodSearchResponse(boolean complete, List<FoodResponse> results) {
}
