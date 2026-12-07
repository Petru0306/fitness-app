package com.odyssey.fitnessapp.nutrition;

import java.math.BigDecimal;
import java.util.UUID;

/** A food as offered in search results; nutrients per 100 g. */
public record FoodResponse(UUID id, String source, String barcode, String name, String brand,
                           BigDecimal kcalPer100g, BigDecimal proteinPer100g, BigDecimal carbsPer100g,
                           BigDecimal fatPer100g, BigDecimal servingGrams, String servingLabel) {

    static FoodResponse from(Food food) {
        Nutrients n = food.getNutrients();
        return new FoodResponse(food.getId(), food.getSource().toDbValue(), food.getBarcode(), food.getName(),
                food.getBrand(), n.kcal(), n.protein(), n.carbs(), n.fat(), food.getServingGrams(),
                food.getServingLabel());
    }
}
