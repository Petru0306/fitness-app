package com.odyssey.fitnessapp.nutrition.scan;

/**
 * What the user gives for one estimate: a photo of the meal, a description of it in their own
 * words, or both (the description then adds what the photo can't show: oil, hidden fillings,
 * the real portion). At least one is present.
 */
public record MealInput(byte[] jpeg, String description) {

    public MealInput {
        if (jpeg == null && (description == null || description.isBlank())) {
            throw new IllegalArgumentException("A meal photo or a description is required");
        }
    }

    public boolean hasPhoto() {
        return jpeg != null;
    }

    public boolean hasDescription() {
        return description != null && !description.isBlank();
    }
}
