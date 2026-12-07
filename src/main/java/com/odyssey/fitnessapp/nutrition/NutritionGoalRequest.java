package com.odyssey.fitnessapp.nutrition;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** @param effectiveFrom the user's local "today" (the server can't know the user's time zone) */
public record NutritionGoalRequest(@NotNull LocalDate effectiveFrom,
                                   @Min(500) @Max(10000) int kcal,
                                   @Min(0) @Max(1000) int proteinG,
                                   @Min(0) @Max(1000) int carbsG,
                                   @Min(0) @Max(1000) int fatG) {
}
