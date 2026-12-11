package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;

import java.util.List;

/**
 * A proposal for the daily targets; nothing is saved until the phone sets them with
 * PUT /api/nutrition/goals. Weights in kg.
 *
 * @param coach        what the AI understood, or null when it wasn't asked or didn't answer
 * @param coachStatus  whether the description was read by the AI
 * @param goal         the goal the numbers are for (the user's, or the AI's when they left it to it)
 */
public record GoalPlanResponse(
        int kcal, int proteinG, int carbsG, int fatG,
        int restingKcal, int maintenanceKcal, int exerciseKcal, int adjustmentKcal,
        GoalPlanner.Formula formula,
        double weeklyChangeKg,
        Integer weeksToTarget,
        Double targetWeightKg,
        double proteinPerKg,
        boolean limitedByFloor,
        BodyGoal goal, Pace pace, CarbPreference carbPreference,
        Coach coach,
        CoachStatus coachStatus,
        int coachRemainingToday) {

    public record Coach(String summary, List<String> tips, String warning) {
    }

    public enum CoachStatus {
        /** No description, so no model request. */
        NOT_ASKED,
        USED,
        /** No API key on the server, or the model failed; the plan uses the questionnaire alone. */
        UNAVAILABLE,
        LIMIT_REACHED
    }
}
