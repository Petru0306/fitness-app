package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.nutrition.plan.GoalPlanResponse.Coach;
import com.odyssey.fitnessapp.nutrition.plan.GoalPlanResponse.CoachStatus;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Proposes daily targets from the questionnaire. With a description, the AI coach first chooses
 * whatever the user left open (goal, pace, target weight, eating preference) and the protein
 * intake; the user's own choices always win, and the numbers always come from {@link GoalPlanner}.
 * Nothing is stored except the per-day request count.
 */
@Service
public class GoalPlanService {

    static final int MAX_SUMMARY = 600;
    static final int MAX_TIP = 240;
    static final int MAX_TIPS = 3;

    private final GoalCoach coach;
    private final GoalCoachQuota quota;
    private final int dailyLimit;

    public GoalPlanService(GoalCoach coach, GoalCoachQuota quota,
                           @Value("${app.goal-coach.daily-limit}") int dailyLimit) {
        this.coach = coach;
        this.quota = quota;
        this.dailyLimit = dailyLimit;
    }

    public record Status(boolean coachEnabled, int dailyLimit, int remainingToday) {
    }

    public Status status(UUID userId) {
        return new Status(coach.isConfigured(), dailyLimit, remaining(userId));
    }

    public GoalPlanResponse plan(UUID userId, GoalQuestionnaire answers) {
        CoachAdvice advice = null;
        CoachStatus status = CoachStatus.NOT_ASKED;
        if (answers.hasDescription()) {
            if (!coach.isConfigured()) {
                status = CoachStatus.UNAVAILABLE;
            } else {
                LocalDate day = quota.today();
                if (!quota.tryReserve(userId, dailyLimit)) {
                    status = CoachStatus.LIMIT_REACHED;
                } else {
                    try {
                        advice = coach.advise(answers);
                        status = CoachStatus.USED;
                    } catch (GoalCoachUnavailableException e) {
                        quota.release(userId, day);
                        status = CoachStatus.UNAVAILABLE;
                    }
                }
            }
        }

        BodyGoal goal = firstNonNull(answers.goal(), advice == null ? null : advice.goal(), BodyGoal.MAINTAIN);
        Pace pace = firstNonNull(answers.pace(), advice == null ? null : advice.pace(), Pace.MODERATE);
        CarbPreference carbs = firstNonNull(answers.carbPreference(),
                advice == null ? null : advice.carbPreference(), CarbPreference.BALANCED);
        Double target = answers.targetWeightKg() != null
                ? answers.targetWeightKg()
                : advice == null ? null : plausibleTarget(advice.targetWeightKg(), answers.weightKg());
        Double protein = advice == null || !Double.isFinite(advice.proteinPerKg()) ? null : advice.proteinPerKg();

        GoalPlanner.Plan plan = GoalPlanner.plan(new GoalPlanner.Inputs(
                answers.sex(), answers.age(), answers.heightCm(), answers.weightKg(), answers.bodyFatPercent(),
                answers.occupation(), answers.trainingSessionsPerWeek(), answers.trainingMinutes(),
                goal, pace, carbs, target, protein));

        return new GoalPlanResponse(
                plan.kcal(), plan.proteinG(), plan.carbsG(), plan.fatG(),
                plan.restingKcal(), plan.maintenanceKcal(), plan.exerciseKcal(), plan.adjustmentKcal(),
                plan.formula(), plan.weeklyChangeKg(), plan.weeksToTarget(), target, plan.proteinPerKg(),
                plan.limitedByFloor(), goal, pace, carbs,
                advice == null ? null : coachText(advice),
                status,
                remaining(userId));
    }

    private int remaining(UUID userId) {
        return coach.isConfigured() ? Math.max(0, dailyLimit - quota.used(userId)) : 0;
    }

    /** A target the model implied, if it's a weight at all and within 40 % of the current one. */
    static Double plausibleTarget(double targetKg, double weightKg) {
        if (!Double.isFinite(targetKg) || targetKg < 30 || targetKg > 300) return null;
        if (Math.abs(targetKg - weightKg) > 0.4 * weightKg) return null;
        return Math.round(targetKg * 10) / 10.0;
    }

    static Coach coachText(CoachAdvice advice) {
        List<String> tips = advice.tips() == null ? List.of() : advice.tips().stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(tip -> !tip.isEmpty())
                .limit(MAX_TIPS)
                .map(tip -> cut(tip, MAX_TIP))
                .toList();
        String warning = advice.warning() == null || advice.warning().isBlank() ? null : cut(advice.warning().strip(), MAX_SUMMARY);
        String summary = advice.summary() == null ? "" : cut(advice.summary().strip(), MAX_SUMMARY);
        return new Coach(summary, tips, warning);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1).stripTrailing() + "…";
    }

    @SafeVarargs
    private static <T> T firstNonNull(T... values) {
        for (T value : values) if (value != null) return value;
        throw new IllegalStateException();
    }
}
