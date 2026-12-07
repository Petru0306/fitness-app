package com.odyssey.fitnessapp.nutrition;

import java.time.LocalDate;

public record NutritionGoalResponse(LocalDate effectiveFrom, int kcal, int proteinG, int carbsG, int fatG) {

    public static NutritionGoalResponse from(NutritionGoal goal) {
        return new NutritionGoalResponse(goal.getEffectiveFrom(), goal.getKcal(), goal.getProteinGrams(),
                goal.getCarbsGrams(), goal.getFatGrams());
    }
}
