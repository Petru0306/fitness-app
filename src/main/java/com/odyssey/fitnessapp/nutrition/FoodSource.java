package com.odyssey.fitnessapp.nutrition;

public enum FoodSource {
    /** A product from Open Food Facts, cached server-side and shared by all users. */
    OFF,
    /** A food created by a user; owned and synced. */
    CUSTOM;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static FoodSource fromDbValue(String dbValue) {
        return FoodSource.valueOf(dbValue.toUpperCase());
    }
}
