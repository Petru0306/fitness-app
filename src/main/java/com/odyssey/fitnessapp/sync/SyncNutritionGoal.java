package com.odyssey.fitnessapp.sync;

import java.time.LocalDate;

/** Pull-only: goals are set through {@code PUT /api/nutrition/goals}. */
public record SyncNutritionGoal(LocalDate effectiveFrom, int kcal, int proteinG, int carbsG, int fatG) {
}
