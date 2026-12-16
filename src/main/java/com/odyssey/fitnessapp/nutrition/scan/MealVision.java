package com.odyssey.fitnessapp.nutrition.scan;

/** Estimates the foods of a meal from a photo, a description, or both. */
public interface MealVision {

    boolean isConfigured();

    /**
     * @throws MealVisionUnavailableException when the model can't be reached or fails; the
     *         request may be retried later
     */
    ScannedMeal estimate(MealInput input);
}
