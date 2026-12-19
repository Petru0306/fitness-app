package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.workout.ProgressionRules.Suggestion;
import com.odyssey.fitnessapp.workout.ProgressionRules.Type;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The progression rules. The same cases are in the phone's DomainTest (Progression.kt):
 * change both together. Weights are hundredths of the user's unit; KG step = 2.5 kg.
 */
class ProgressionRulesTest {

    private static final long KG = 250;
    private static final long LBS = 500;

    /** One workout: every set at {@code weight} (hundredths) with these reps. */
    private static List<ProgressionRules.Set> workout(long weight, int... reps) {
        return Arrays.stream(reps).mapToObj(r -> new ProgressionRules.Set(weight, r)).toList();
    }

    @SafeVarargs
    private static List<List<ProgressionRules.Set>> newestFirst(List<ProgressionRules.Set>... workouts) {
        return new ArrayList<>(List.of(workouts));
    }

    private static void assertSuggestion(Suggestion s, Type type, Long weight, int reps) {
        assertThat(s.type()).isEqualTo(type);
        assertThat(s.weight()).isEqualTo(weight);
        assertThat(s.reps()).isEqualTo(reps);
    }

    @Test
    void noHistoryAimsForTheBottomOfTheRangeWithoutWeight() {
        assertSuggestion(ProgressionRules.suggest(List.of(), 3, 8, 12, KG), Type.NO_HISTORY, null, 8);
    }

    @Test
    void topOfASingleTargetAddsOneIncrement() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 5, 5, 6)), 3, 5, 5, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10250L, 5);
    }

    @Test
    void lbsUseTheLbsIncrement() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(22500, 5, 5, 5)), 3, 5, 5, LBS);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 23000L, 5);
    }

    @Test
    void repsWellPastTheRangeMakeABiggerJumpBackToTheBottomOfTheRange() {
        // Best set 100 x 9: Epley allows ~108.3 kg for 6 reps -> three increments.
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 9, 9, 9)), 3, 6, 8, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10750L, 6);
    }

    @Test
    void theJumpIsCappedAtTenPercent() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 12, 12, 11)), 3, 6, 8, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 11000L, 6);
    }

    @Test
    void insideTheRangeKeepsTheWeightAndAddsARepToTheWeakestSet() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 10, 9, 8)), 3, 8, 12, KG);
        assertSuggestion(s, Type.HOLD_WEIGHT, 10000L, 9);
    }

    @Test
    void theNextRepIsCappedAtTheTopOfTheRange() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 12, 12, 11)), 3, 8, 12, KG);
        assertSuggestion(s, Type.HOLD_WEIGHT, 10000L, 12);
    }

    @Test
    void fewerSetsThanTargetedIsNotTheTopOfTheRange() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(10000, 5, 5)), 3, 5, 5, KG);
        assertSuggestion(s, Type.HOLD_WEIGHT, 10000L, 5);
    }

    @Test
    void bodyweightProgressesByReps() {
        Suggestion s = ProgressionRules.suggest(newestFirst(workout(0, 10, 9, 10)), 3, 8, 8, KG);
        assertSuggestion(s, Type.INCREASE_REPS, 0L, 10);
    }

    @Test
    void threeWorkoutsAtTheSameWeightWithoutANewBestIsAPlateau() {
        Suggestion s = ProgressionRules.suggest(newestFirst(
                workout(10000, 8, 8, 8), workout(10000, 8, 8, 8), workout(10000, 8, 8, 8)), 3, 8, 10, KG);
        assertSuggestion(s, Type.PLATEAU, 10000L, 9);
        assertThat(s.sessionsAtWeight()).isEqualTo(3);
    }

    @Test
    void stillAddingRepsAtTheSameWeightIsNotAPlateau() {
        Suggestion s = ProgressionRules.suggest(newestFirst(
                workout(10000, 9, 9, 8), workout(10000, 8, 8, 8), workout(10000, 8, 8, 7)), 3, 8, 10, KG);
        assertSuggestion(s, Type.HOLD_WEIGHT, 10000L, 9);
    }

    @Test
    void aWeightChangeStartsCountingAgain() {
        Suggestion s = ProgressionRules.suggest(newestFirst(
                workout(10000, 8, 8, 8), workout(9750, 8, 8, 8), workout(9750, 8, 8, 8)), 3, 8, 10, KG);
        assertSuggestion(s, Type.HOLD_WEIGHT, 10000L, 9);
        assertThat(s.sessionsAtWeight()).isEqualTo(1);
    }

    @Test
    void fiveWorkoutsStuckDeloadAboutTenPercentAimingForTheTop() {
        List<List<ProgressionRules.Set>> history = newestFirst(
                workout(10000, 8, 8, 8), workout(10000, 8, 8, 8), workout(10000, 8, 8, 8),
                workout(10000, 8, 8, 8), workout(10000, 8, 8, 8));
        assertSuggestion(ProgressionRules.suggest(history, 3, 8, 10, KG), Type.DELOAD, 9000L, 10);
    }

    @Test
    void aDeloadOfALightWeightIsStillOneIncrementLower() {
        List<List<ProgressionRules.Set>> history = newestFirst(
                workout(500, 8, 8), workout(500, 8, 8), workout(500, 8, 8), workout(500, 8, 8), workout(500, 8, 8));
        assertSuggestion(ProgressionRules.suggest(history, 2, 8, 12, KG), Type.DELOAD, 250L, 12);
    }

    @Test
    void afterAJumpThatWasTooBigBuildRepsAtTheLighterWeight() {
        Suggestion s = ProgressionRules.suggest(newestFirst(
                workout(10000, 10, 10, 10), workout(10250, 7, 6, 6)), 3, 8, 10, KG);
        assertSuggestion(s, Type.BUILD_REPS, 10000L, 11);
    }

    @Test
    void aRecentFailedHeavierAttemptLimitsTheNextJumpToOneIncrement() {
        Suggestion s = ProgressionRules.suggest(newestFirst(
                workout(10000, 12, 12, 12), workout(10000, 9, 9, 9), workout(10250, 5, 5, 4)), 3, 6, 8, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10250L, 6);
    }

    @Test
    void onlyTheLastSixWorkoutsCount() {
        List<List<ProgressionRules.Set>> history = newestFirst(
                workout(10000, 9, 9, 9), workout(10000, 8, 8, 8), workout(10000, 8, 8, 8),
                workout(10000, 8, 8, 8), workout(10000, 8, 8, 8), workout(10000, 8, 8, 8),
                workout(10000, 10, 10, 10));
        // Counting the 7th (best ever) would make the latest five "stuck" -> DELOAD; it is ignored,
        // so the latest workout is a new best.
        assertSuggestion(ProgressionRules.suggest(history, 3, 8, 12, KG), Type.HOLD_WEIGHT, 10000L, 10);
    }

    /** {reps, rir} pairs at one weight. */
    private static List<ProgressionRules.Set> rated(long weight, int[]... sets) {
        return Arrays.stream(sets).map(s -> new ProgressionRules.Set(weight, s[0], s[1])).toList();
    }

    @Test
    void setsFarFromFailureAddWeightBeforeTheTopOfTheRange() {
        // 100 x 8 with 4 left: 12 reps possible -> ~105 kg for 8 reps with 2 left.
        Suggestion s = ProgressionRules.suggest(newestFirst(rated(10000, new int[]{8, 5}, new int[]{8, 4}, new int[]{8, 4})), 3, 8, 12, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10500L, 8);
    }

    @Test
    void oneHardOrUnratedSetIsNotTooEasy() {
        assertSuggestion(ProgressionRules.suggest(newestFirst(rated(10000, new int[]{8, 5}, new int[]{8, 4}, new int[]{8, 3})), 3, 8, 12, KG),
                Type.HOLD_WEIGHT, 10000L, 9);
        List<ProgressionRules.Set> mixed = new ArrayList<>(rated(10000, new int[]{8, 5}, new int[]{8, 5}));
        mixed.add(new ProgressionRules.Set(10000, 8));
        assertSuggestion(ProgressionRules.suggest(newestFirst(mixed), 3, 8, 12, KG), Type.HOLD_WEIGHT, 10000L, 9);
    }

    @Test
    void theTopReachedAtFailureStillAddsOnlyOneIncrement() {
        Suggestion s = ProgressionRules.suggest(newestFirst(rated(10000, new int[]{9, 0}, new int[]{9, 0}, new int[]{9, 0})), 3, 6, 8, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10250L, 6);
    }

    @Test
    void theTopReachedWithRepsLeftJumpsFurther() {
        // 11 reps possible -> 100 x 41 / 38 = 107.9 for 6 reps with 2 left.
        Suggestion s = ProgressionRules.suggest(newestFirst(rated(10000, new int[]{8, 3}, new int[]{8, 3}, new int[]{8, 3})), 3, 6, 8, KG);
        assertSuggestion(s, Type.INCREASE_WEIGHT, 10750L, 6);
    }

    @Test
    void everySetUnderTheRangeNearFailureLowersTheWeight() {
        Suggestion s = ProgressionRules.suggest(newestFirst(rated(10000, new int[]{7, 1}, new int[]{6, 0}, new int[]{5, 0})), 3, 8, 12, KG);
        assertSuggestion(s, Type.LOWER_WEIGHT, 9500L, 8);
        // Never more than about 10% at once.
        assertSuggestion(ProgressionRules.suggest(newestFirst(rated(10000, new int[]{3, 0}, new int[]{2, 0})), 3, 8, 12, KG),
                Type.LOWER_WEIGHT, 9000L, 8);
    }

    @Test
    void underTheRangeWithoutRirOrAfterASingleSetKeepsTheWeight() {
        assertSuggestion(ProgressionRules.suggest(newestFirst(workout(10000, 7, 6, 5)), 3, 8, 12, KG), Type.HOLD_WEIGHT, 10000L, 6);
        assertSuggestion(ProgressionRules.suggest(newestFirst(rated(10000, new int[]{6, 0})), 3, 8, 12, KG), Type.HOLD_WEIGHT, 10000L, 7);
    }

    @Test
    void anInvalidRangeIsRefused() {
        assertThatThrownBy(() -> ProgressionRules.suggest(List.of(), 3, 10, 8, KG))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
