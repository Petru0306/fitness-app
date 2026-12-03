package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.user.WeightUnit;
import com.odyssey.fitnessapp.workout.ProgressionService.SetResult;
import com.odyssey.fitnessapp.workout.ProgressionService.Suggestion;
import com.odyssey.fitnessapp.workout.ProgressionService.SuggestionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProgressionServiceTest {

    private static SetResult set(String kg, int reps) {
        return new SetResult(new BigDecimal(kg), reps);
    }

    @Test
    void noHistorySuggestsTargetRepsWithoutWeight() {
        Suggestion s = ProgressionService.suggest(List.of(), 3, 8, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.NO_HISTORY);
        assertThat(s.weight()).isNull();
        assertThat(s.reps()).isEqualTo(8);
    }

    @Test
    void allSetsAtTargetAddsKgIncrement() {
        Suggestion s = ProgressionService.suggest(
                List.of(set("100", 5), set("100", 5), set("100", 6)), 3, 5, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.INCREASE_WEIGHT);
        assertThat(s.weight()).isEqualByComparingTo("102.5");
        assertThat(s.reps()).isEqualTo(5);
    }

    @Test
    void lbsUserGetsLbsIncrementOnDisplayedWeight() {
        // 225 lbs as stored in kg (3 decimals)
        Suggestion s = ProgressionService.suggest(
                List.of(set("102.058", 5), set("102.058", 5), set("102.058", 5)), 3, 5, WeightUnit.LBS);

        assertThat(s.type()).isEqualTo(SuggestionType.INCREASE_WEIGHT);
        assertThat(s.weight()).isEqualByComparingTo("230.00");
    }

    @Test
    void missedRepsHoldsWeightAndAimsForOneMoreRepThanWeakestSet() {
        Suggestion s = ProgressionService.suggest(
                List.of(set("100", 8), set("100", 6), set("100", 5)), 3, 8, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.HOLD_WEIGHT);
        assertThat(s.weight()).isEqualByComparingTo("100");
        assertThat(s.reps()).isEqualTo(6);
    }

    @Test
    void oneMoreRepIsCappedAtTarget() {
        Suggestion s = ProgressionService.suggest(
                List.of(set("100", 8), set("100", 8), set("100", 7)), 3, 8, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.HOLD_WEIGHT);
        assertThat(s.reps()).isEqualTo(8);
    }

    @Test
    void fewerSetsThanTargetIsNotAchievedEvenIfRepsWereHit() {
        Suggestion s = ProgressionService.suggest(
                List.of(set("100", 5), set("100", 5)), 3, 5, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.HOLD_WEIGHT);
        assertThat(s.weight()).isEqualByComparingTo("100");
    }

    @Test
    void achievedBodyweightExerciseProgressesByReps() {
        Suggestion s = ProgressionService.suggest(
                List.of(set("0", 10), set("0", 9), set("0", 10)), 3, 8, WeightUnit.KG);

        assertThat(s.type()).isEqualTo(SuggestionType.INCREASE_REPS);
        assertThat(s.weight()).isEqualByComparingTo("0");
        assertThat(s.reps()).isEqualTo(10);
    }
}
