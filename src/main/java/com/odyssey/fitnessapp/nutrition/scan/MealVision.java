package com.odyssey.fitnessapp.nutrition.scan;

/** Estimates the foods in a meal photo. */
public interface MealVision {

    boolean isConfigured();

    /**
     * @throws MealVisionUnavailableException when the model can't be reached or fails; the
     *         request may be retried later
     */
    ScannedMeal scan(byte[] jpeg);
}
