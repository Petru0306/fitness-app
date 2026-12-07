package com.odyssey.fitnessapp.nutrition.scan;

import java.math.BigDecimal;
import java.util.List;

/** Estimated foods of a meal photo, within the food log's limits, for the user to review before logging. */
public record MealScanResponse(List<Food> foods, String note, int remainingToday) {

    public record Food(String name, BigDecimal grams, BigDecimal kcalPer100g, BigDecimal proteinPer100g,
                       BigDecimal carbsPer100g, BigDecimal fatPer100g) {
    }
}
