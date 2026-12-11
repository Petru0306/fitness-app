package com.odyssey.fitnessapp.nutrition.plan;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;

import java.util.List;

/**
 * What the coach model returns (its JSON schema is derived from this record). It chooses the
 * planner's inputs and explains them; it never sets the numbers, which the planner computes and
 * bounds. Everything here is checked again on the server.
 */
public record CoachAdvice(
        @JsonPropertyDescription("The goal that best matches what the user describes.")
        BodyGoal goal,
        @JsonPropertyDescription("A sustainable pace for that goal; SLOW when the description suggests caution.")
        Pace pace,
        @JsonPropertyDescription("A realistic body weight in kg for what they describe, if it implies one; 0 when it doesn't.")
        double targetWeightKg,
        @JsonPropertyDescription("Daily protein in grams per kg of reference body weight, between 1.6 and 2.4.")
        double proteinPerKg,
        @JsonPropertyDescription("How to split the remaining calories, from what they say about how they like to eat or train.")
        CarbPreference carbPreference,
        @JsonPropertyDescription("Two or three sentences in Romanian, addressed to the user (\"tu\"): what you understood they want and the approach. No calorie or gram numbers.")
        String summary,
        @JsonPropertyDescription("Three short, concrete tips in Romanian for reaching this goal (food, training, habits). No calorie numbers.")
        List<String> tips,
        @JsonPropertyDescription("One sentence in Romanian if the goal is unrealistic, unhealthy or worth discussing with a doctor; empty otherwise.")
        String warning) {
}
