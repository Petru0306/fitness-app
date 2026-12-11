package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.nutrition.plan.GoalPlanner.Formula;
import com.odyssey.fitnessapp.nutrition.plan.GoalPlanner.Inputs;
import com.odyssey.fitnessapp.nutrition.plan.GoalPlanner.Plan;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Occupation;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GoalPlannerTest {

    /** 30-year-old man, 180 cm, 80 kg, desk job, 4 × 60 min a week. */
    private static Inputs man(BodyGoal goal, Pace pace) {
        return new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                goal, pace, CarbPreference.BALANCED, null, null);
    }

    @Test
    void maintenanceIsMifflinTimesMovementPlusTraining() {
        Plan plan = GoalPlanner.plan(man(BodyGoal.MAINTAIN, Pace.MODERATE));
        // 10·80 + 6.25·180 − 5·30 + 5 = 1780; × 1.2 = 2136; training 4·60·80·0.07/7 = 192
        assertThat(plan.formula()).isEqualTo(Formula.MIFFLIN_ST_JEOR);
        assertThat(plan.restingKcal()).isEqualTo(1780);
        assertThat(plan.exerciseKcal()).isEqualTo(192);
        assertThat(plan.maintenanceKcal()).isEqualTo(2328);
        assertThat(plan.kcal()).isEqualTo(2330);
        assertThat(plan.weeklyChangeKg()).isZero();
        // Protein 1.8 g/kg, fat 0.8 g/kg (≥ 20 % of calories), carbohydrates the rest.
        assertThat(plan.proteinG()).isEqualTo(144);
        assertThat(plan.fatG()).isEqualTo(64);
        assertThat(plan.carbsG()).isEqualTo(295);
        assertThat(4 * plan.proteinG() + 4 * plan.carbsG() + 9 * plan.fatG()).isCloseTo(plan.kcal(), within(10));
    }

    @Test
    void fatLossFollowsThePaceAsAShareOfBodyWeight() {
        Plan moderate = GoalPlanner.plan(man(BodyGoal.LOSE_FAT, Pace.MODERATE));
        // 0.5 % of 80 kg = 0.4 kg a week = 440 kcal a day
        assertThat(moderate.adjustmentKcal()).isEqualTo(-440);
        assertThat(moderate.kcal()).isEqualTo(1890);
        assertThat(moderate.weeklyChangeKg()).isEqualTo(-0.4);
        assertThat(moderate.proteinPerKg()).isEqualTo(2.2);
        assertThat(moderate.proteinG()).isEqualTo(176);

        Plan fast = GoalPlanner.plan(man(BodyGoal.LOSE_FAT, Pace.FAST));
        // 0.75 % would be 660 kcal; capped at 25 % of maintenance (582), that is still under resting
        // energy (1780), so the day stops there.
        assertThat(fast.kcal()).isEqualTo(1780);
        assertThat(fast.limitedByFloor()).isTrue();

        Inputs heavier = new Inputs(Sex.MALE, 30, 185, 110, null, Occupation.STANDING, 4, 60,
                BodyGoal.LOSE_FAT, Pace.FAST, CarbPreference.BALANCED, null, null);
        Plan capped = GoalPlanner.plan(heavier);
        // 0.75 % of 110 kg = 908 kcal a day, more than 25 % of maintenance
        assertThat(capped.adjustmentKcal()).isEqualTo(-Math.round(0.25f * capped.maintenanceKcal()));
        assertThat(capped.limitedByFloor()).isFalse();
    }

    @Test
    void neverBelowRestingEnergyOrTheMinimumForTheSex() {
        Inputs small = new Inputs(Sex.FEMALE, 60, 152, 48, null, Occupation.SEDENTARY, 0, 0,
                BodyGoal.LOSE_FAT, Pace.FAST, CarbPreference.BALANCED, null, null);
        Plan plan = GoalPlanner.plan(small);
        assertThat(plan.kcal()).isEqualTo(1200);
        assertThat(plan.limitedByFloor()).isTrue();
        assertThat(plan.carbsG()).isPositive();
        assertThat(4 * plan.proteinG() + 4 * plan.carbsG() + 9 * plan.fatG()).isCloseTo(1200, within(10));
    }

    @Test
    void muscleGainSurplusIsCapped() {
        assertThat(GoalPlanner.plan(man(BodyGoal.BUILD_MUSCLE, Pace.SLOW)).adjustmentKcal()).isEqualTo(116);
        assertThat(GoalPlanner.plan(man(BodyGoal.BUILD_MUSCLE, Pace.FAST)).adjustmentKcal()).isEqualTo(349);
        Inputs athlete = new Inputs(Sex.MALE, 22, 195, 110, null, Occupation.PHYSICAL, 6, 90,
                BodyGoal.BUILD_MUSCLE, Pace.FAST, CarbPreference.BALANCED, null, null);
        assertThat(GoalPlanner.plan(athlete).adjustmentKcal()).isEqualTo(500);
    }

    @Test
    void knownBodyFatUsesLeanMassAndDoesNotInflateProtein() {
        Inputs lean = new Inputs(Sex.MALE, 30, 180, 80, 15.0, Occupation.SEDENTARY, 4, 60,
                BodyGoal.MAINTAIN, Pace.MODERATE, CarbPreference.BALANCED, null, null);
        Plan plan = GoalPlanner.plan(lean);
        assertThat(plan.formula()).isEqualTo(Formula.KATCH_MCARDLE);
        assertThat(plan.restingKcal()).isEqualTo(1839); // 370 + 21.6 · 68
        assertThat(plan.referenceWeightKg()).isEqualTo(80);

        Inputs higherFat = new Inputs(Sex.MALE, 40, 175, 110, 35.0, Occupation.SEDENTARY, 3, 60,
                BodyGoal.LOSE_FAT, Pace.MODERATE, CarbPreference.BALANCED, null, null);
        // lean 71.5 kg → weight at 15 % fat = 84.1 kg
        assertThat(GoalPlanner.plan(higherFat).referenceWeightKg()).isEqualTo(84.12);
        assertThat(GoalPlanner.plan(higherFat).proteinG()).isEqualTo(185);
    }

    @Test
    void withoutBodyFatAHighBmiScalesMacrosOnBmi27() {
        Inputs heavy = new Inputs(Sex.FEMALE, 35, 165, 100, null, Occupation.STANDING, 2, 45,
                BodyGoal.LOSE_FAT, Pace.MODERATE, CarbPreference.BALANCED, null, null);
        assertThat(GoalPlanner.plan(heavy).referenceWeightKg()).isEqualTo(73.51);
    }

    @Test
    void carbPreferenceMovesCaloriesBetweenFatAndCarbohydrates() {
        Plan balanced = GoalPlanner.plan(man(BodyGoal.MAINTAIN, Pace.MODERATE));
        Plan lower = GoalPlanner.plan(new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                BodyGoal.MAINTAIN, Pace.MODERATE, CarbPreference.LOWER_CARB, null, null));
        Plan higher = GoalPlanner.plan(new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                BodyGoal.MAINTAIN, Pace.MODERATE, CarbPreference.HIGHER_CARB, null, null));
        assertThat(lower.fatG()).isEqualTo(96);
        assertThat(lower.carbsG()).isLessThan(balanced.carbsG());
        // 0.6 g/kg would be 48 g, under 20 % of calories → 52 g
        assertThat(higher.fatG()).isEqualTo(52);
        assertThat(higher.carbsG()).isGreaterThan(balanced.carbsG());
        assertThat(lower.proteinG()).isEqualTo(balanced.proteinG()).isEqualTo(higher.proteinG());
    }

    @Test
    void weeksToTheTargetOnlyWhenHeadingTowardsIt() {
        Inputs toward = new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                BodyGoal.LOSE_FAT, Pace.MODERATE, CarbPreference.BALANCED, 74.0, null);
        assertThat(GoalPlanner.plan(toward).weeksToTarget()).isEqualTo(15); // 6 kg at 0.4 kg a week
        Inputs away = new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                BodyGoal.LOSE_FAT, Pace.MODERATE, CarbPreference.BALANCED, 86.0, null);
        assertThat(GoalPlanner.plan(away).weeksToTarget()).isNull();
        assertThat(GoalPlanner.plan(man(BodyGoal.MAINTAIN, Pace.MODERATE)).weeksToTarget()).isNull();
    }

    @Test
    void aChosenProteinIntakeStaysWithinBounds() {
        Inputs tooMuch = new Inputs(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                BodyGoal.MAINTAIN, Pace.MODERATE, CarbPreference.BALANCED, null, 4.0);
        assertThat(GoalPlanner.plan(tooMuch).proteinPerKg()).isEqualTo(2.4);
        assertThat(GoalPlanner.plan(tooMuch).proteinG()).isEqualTo(192);
    }
}
