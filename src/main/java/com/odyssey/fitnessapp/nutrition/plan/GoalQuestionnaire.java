package com.odyssey.fitnessapp.nutrition.plan;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The answers to the daily-targets questionnaire. Used for one calculation and not stored: they
 * are personal (body, age), and the phone keeps its own copy to prefill the next time.
 * Weights are kg and height cm, whatever unit the user sees.
 *
 * @param bodyFatPercent  null = not known
 * @param goal            null = let the coach read it from [description]
 * @param pace            null = moderate
 * @param targetWeightKg  null = no particular weight in mind
 * @param carbPreference  null = balanced
 * @param description     the user's own words about the body they want; optional
 */
public record GoalQuestionnaire(
        @NotNull Sex sex,
        @Min(14) @Max(100) int age,
        @DecimalMin("120") @DecimalMax("230") double heightCm,
        @DecimalMin("30") @DecimalMax("300") double weightKg,
        @DecimalMin("3") @DecimalMax("60") Double bodyFatPercent,
        @NotNull Occupation occupation,
        @Min(0) @Max(14) int trainingSessionsPerWeek,
        @Min(0) @Max(240) int trainingMinutes,
        BodyGoal goal,
        Pace pace,
        @DecimalMin("30") @DecimalMax("300") Double targetWeightKg,
        CarbPreference carbPreference,
        @Size(max = GoalQuestionnaire.MAX_DESCRIPTION) String description) {

    public static final int MAX_DESCRIPTION = 1000;

    public boolean hasDescription() {
        return description != null && !description.isBlank();
    }

    public enum Sex { MALE, FEMALE }

    /** Daily movement outside the gym. */
    public enum Occupation { SEDENTARY, STANDING, PHYSICAL }

    public enum BodyGoal { LOSE_FAT, RECOMP, MAINTAIN, BUILD_MUSCLE }

    public enum Pace { SLOW, MODERATE, FAST }

    public enum CarbPreference { BALANCED, HIGHER_CARB, LOWER_CARB }
}
