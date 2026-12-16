package com.odyssey.fitnessapp.nutrition.scan;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/**
 * What the model returns for a meal (photo and/or description) (its JSON schema is derived from these records).
 * Estimates only: the user reviews and corrects every value before anything is logged.
 */
public record ScannedMeal(
        @JsonPropertyDescription("Every distinct food or drink of the meal, one entry each. Empty if there is no food.")
        List<Item> foods,
        @JsonPropertyDescription("One short sentence in Romanian for the user, e.g. what was hard to estimate; empty if nothing to add.")
        String note) {

    public record Item(
            @JsonPropertyDescription("Name in Romanian, specific about preparation, e.g. \"piept de pui la grătar\", \"orez alb fiert\".")
            String name,
            @JsonPropertyDescription("Estimated weight of this portion as served, in grams.")
            double grams,
            @JsonPropertyDescription("Energy per 100 g of the food as served, in kcal.")
            double kcalPer100g,
            @JsonPropertyDescription("Protein per 100 g, in grams.")
            double proteinPer100g,
            @JsonPropertyDescription("Carbohydrates per 100 g, in grams.")
            double carbsPer100g,
            @JsonPropertyDescription("Fat per 100 g, in grams.")
            double fatPer100g) {
    }
}
