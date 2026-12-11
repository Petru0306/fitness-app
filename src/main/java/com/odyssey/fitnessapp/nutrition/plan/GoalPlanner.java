package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Occupation;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;

/**
 * Daily calories and macros from a body and a goal: deterministic, so the same answers always
 * give the same targets, and the AI coach only ever chooses the inputs (goal, pace, protein).
 *
 * <ol>
 *   <li>Resting energy: Katch-McArdle when body fat is known (370 + 21.6 × lean kg), otherwise
 *       Mifflin-St Jeor.</li>
 *   <li>Maintenance: resting × daily movement (1.2 desk, 1.35 on your feet, 1.5 physical work) plus
 *       the workouts, at about 5 MET for resistance training (0.07 kcal per kg per minute,
 *       net of resting), spread over the week.</li>
 *   <li>Goal: fat loss at 0.25 / 0.5 / 0.75 % of body weight a week (7700 kcal per kg), never more
 *       than 25 % under maintenance; recomposition 8 % under; muscle gain 5 / 10 / 15 % over (at
 *       most 500 kcal). Never below resting energy, nor 1500 kcal (men) / 1200 kcal (women).</li>
 *   <li>Macros on a reference weight — the body weight, or for a high BMI or body fat the weight
 *       at a reasonable one, so protein isn't inflated by fat mass: protein 1.8–2.2 g/kg by goal,
 *       fat 0.6–1.2 g/kg by preference (at least 20 % of calories), carbohydrates the rest.</li>
 * </ol>
 */
public final class GoalPlanner {

    static final double KCAL_PER_KG = 7700;
    static final double MAX_DEFICIT_SHARE = 0.25;
    static final double RECOMP_DEFICIT_SHARE = 0.08;
    static final double MAX_SURPLUS_KCAL = 500;
    static final double MIN_PROTEIN_PER_KG = 1.6;
    static final double MAX_PROTEIN_PER_KG = 2.4;
    static final double MIN_FAT_PER_KG = 0.6;
    /** Same limits as a goal set by hand (NutritionGoalRequest). */
    static final int MIN_KCAL = 500;
    static final int MAX_KCAL = 10000;
    static final int MAX_MACRO_G = 1000;

    private GoalPlanner() {
    }

    public record Inputs(
            Sex sex, int age, double heightCm, double weightKg, Double bodyFatPercent,
            Occupation occupation, int trainingSessionsPerWeek, int trainingMinutes,
            BodyGoal goal, Pace pace, CarbPreference carbPreference, Double targetWeightKg,
            /** Null = the goal's default. */
            Double proteinPerKg) {
    }

    public enum Formula { MIFFLIN_ST_JEOR, KATCH_MCARDLE }

    public record Plan(
            int kcal, int proteinG, int carbsG, int fatG,
            int restingKcal, int maintenanceKcal, int exerciseKcal, int adjustmentKcal,
            Formula formula,
            /** Expected change a week, kg (negative = loss); 0 for maintenance. */
            double weeklyChangeKg,
            /** Weeks to the target weight at that pace; null without a target or going the other way. */
            Integer weeksToTarget,
            double proteinPerKg, double referenceWeightKg,
            /** The goal asked for less than is safe; the plan stops at the floor. */
            boolean limitedByFloor,
            BodyGoal goal, Pace pace, CarbPreference carbPreference) {
    }

    public static Plan plan(Inputs in) {
        double w = in.weightKg();
        double heightM = in.heightCm() / 100;
        boolean male = in.sex() == Sex.MALE;
        Double leanKg = in.bodyFatPercent() == null ? null : w * (1 - in.bodyFatPercent() / 100);

        double resting = leanKg != null
                ? 370 + 21.6 * leanKg
                : 10 * w + 6.25 * in.heightCm() - 5 * in.age() + (male ? 5 : -161);
        double movement = switch (in.occupation()) {
            case SEDENTARY -> 1.2;
            case STANDING -> 1.35;
            case PHYSICAL -> 1.5;
        };
        double exercise = in.trainingSessionsPerWeek() * in.trainingMinutes() * w * 0.07 / 7;
        double maintenance = resting * movement + exercise;

        double adjustment = switch (in.goal()) {
            case LOSE_FAT -> -Math.min(
                    weeklyLossShare(in.pace()) * w * KCAL_PER_KG / 7, MAX_DEFICIT_SHARE * maintenance);
            case RECOMP -> -RECOMP_DEFICIT_SHARE * maintenance;
            case MAINTAIN -> 0;
            case BUILD_MUSCLE -> Math.min(surplusShare(in.pace()) * maintenance, MAX_SURPLUS_KCAL);
        };
        double floor = Math.max(resting, male ? 1500 : 1200);
        double kcalRaw = maintenance + adjustment;
        boolean limited = kcalRaw < floor;
        if (limited) {
            kcalRaw = floor;
            adjustment = floor - maintenance;
        }
        int kcal = clamp((int) Math.round(kcalRaw / 10) * 10, MIN_KCAL, MAX_KCAL);

        double reference = referenceWeight(w, heightM, leanKg, male);
        double proteinPerKg = in.proteinPerKg() != null
                ? Math.clamp(in.proteinPerKg(), MIN_PROTEIN_PER_KG, MAX_PROTEIN_PER_KG)
                : defaultProteinPerKg(in.goal());
        int protein = (int) Math.round(proteinPerKg * reference);

        double fatPerKg = switch (in.carbPreference()) {
            case BALANCED -> 0.8;
            case HIGHER_CARB -> MIN_FAT_PER_KG;
            case LOWER_CARB -> 1.2;
        };
        double fat = Math.max(fatPerKg * reference, 0.2 * kcal / 9);
        double carbs = (kcal - 4.0 * protein - 9 * fat) / 4;
        if (carbs < 0) {
            // Very few calories: fat gives way down to its minimum before carbohydrates go negative.
            fat = Math.max(MIN_FAT_PER_KG * reference, (kcal - 4.0 * protein) / 9);
            carbs = Math.max(0, (kcal - 4.0 * protein - 9 * fat) / 4);
        }

        double weeklyChange = round2(adjustment * 7 / KCAL_PER_KG);
        if (in.goal() == BodyGoal.MAINTAIN) weeklyChange = 0;

        return new Plan(
                kcal,
                clamp(protein, 0, MAX_MACRO_G),
                clamp((int) Math.round(carbs), 0, MAX_MACRO_G),
                clamp((int) Math.round(fat), 0, MAX_MACRO_G),
                (int) Math.round(resting),
                (int) Math.round(maintenance),
                (int) Math.round(exercise),
                (int) Math.round(adjustment),
                leanKg != null ? Formula.KATCH_MCARDLE : Formula.MIFFLIN_ST_JEOR,
                weeklyChange,
                weeksToTarget(w, in.targetWeightKg(), weeklyChange),
                round2(proteinPerKg),
                round2(reference),
                limited,
                in.goal(), in.pace(), in.carbPreference());
    }

    static double weeklyLossShare(Pace pace) {
        return switch (pace) {
            case SLOW -> 0.0025;
            case MODERATE -> 0.005;
            case FAST -> 0.0075;
        };
    }

    static double surplusShare(Pace pace) {
        return switch (pace) {
            case SLOW -> 0.05;
            case MODERATE -> 0.10;
            case FAST -> 0.15;
        };
    }

    static double defaultProteinPerKg(BodyGoal goal) {
        return switch (goal) {
            case LOSE_FAT, RECOMP -> 2.2;
            case MAINTAIN -> 1.8;
            case BUILD_MUSCLE -> 2.0;
        };
    }

    /**
     * The weight macros are scaled on: with known body fat above 25 % (men) / 32 % (women), the
     * weight at 15 % / 25 % with the same lean mass; otherwise, above BMI 27, the weight at BMI 27.
     */
    static double referenceWeight(double weightKg, double heightM, Double leanKg, boolean male) {
        if (leanKg != null) {
            double fatShare = 1 - leanKg / weightKg;
            if (fatShare > (male ? 0.25 : 0.32)) return leanKg / (1 - (male ? 0.15 : 0.25));
            return weightKg;
        }
        return Math.min(weightKg, 27 * heightM * heightM);
    }

    static Integer weeksToTarget(double weightKg, Double targetKg, double weeklyChangeKg) {
        if (targetKg == null || weeklyChangeKg == 0) return null;
        double needed = targetKg - weightKg;
        if (Math.abs(needed) < 0.5 || Math.signum(needed) != Math.signum(weeklyChangeKg)) return null;
        return (int) Math.min(260, Math.ceil(Math.abs(needed) / Math.abs(weeklyChangeKg)));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
