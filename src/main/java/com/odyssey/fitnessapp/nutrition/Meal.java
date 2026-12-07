package com.odyssey.fitnessapp.nutrition;

public enum Meal {
    BREAKFAST,
    LUNCH,
    DINNER,
    SNACK;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static Meal fromDbValue(String dbValue) {
        return Meal.valueOf(dbValue.toUpperCase());
    }
}
