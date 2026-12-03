package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Progressive overload: if every working set hit the routine's target reps last time (and there
 * were at least as many working sets as targeted), add one load increment (2.5 kg / 5 lbs);
 * otherwise keep the weight and aim for one more rep than the weakest set, up to the target.
 * Bodyweight exercises (logged at 0) progress by reps instead of load.
 */
@Service
@Transactional(readOnly = true)
public class ProgressionService {

    public enum SuggestionType {
        /** Never performed: no weight suggestion, aim for the target reps. */
        NO_HISTORY,
        /** Target achieved on every set: add one increment, keep target reps. */
        INCREASE_WEIGHT,
        /** Target achieved on a bodyweight exercise: one more rep than the weakest set. */
        INCREASE_REPS,
        /** Target missed: same weight, one more rep than the weakest set (capped at target). */
        HOLD_WEIGHT
    }

    /** A completed working set, weight in kg. */
    record SetResult(BigDecimal weightKg, int reps) {
    }

    /** {@code weight} is in the user's unit; null for {@link SuggestionType#NO_HISTORY}. */
    record Suggestion(SuggestionType type, BigDecimal weight, int reps) {
    }

    private final RoutineRepository routineRepository;
    private final ExerciseHistoryService exerciseHistoryService;

    public ProgressionService(RoutineRepository routineRepository, ExerciseHistoryService exerciseHistoryService) {
        this.routineRepository = routineRepository;
        this.exerciseHistoryService = exerciseHistoryService;
    }

    /**
     * @param excludeSessionId the in-progress session, if any, so suggestions are based on the previous workout
     */
    public List<ProgressionSuggestionResponse> suggestForRoutine(UUID routineId, User user, UUID excludeSessionId) {
        Routine routine = routineRepository.findByIdAndUserId(routineId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Routine not found: " + routineId));
        WeightUnit unit = user.getWeightUnitPref();

        List<ProgressionSuggestionResponse> result = new ArrayList<>();
        for (RoutineExercise re : routine.getRoutineExercises()) {
            List<ExerciseHistoryService.Performance> last = exerciseHistoryService.findRecentPerformances(
                    user.getId(), re.getExercise().getId(), excludeSessionId, true, 1);
            List<WorkoutSet> workingSets = last.isEmpty() ? List.of() : last.get(0).workingSets();

            Suggestion suggestion = suggest(
                    workingSets.stream().map(s -> new SetResult(s.getWeight(), s.getReps())).toList(),
                    re.getTargetSets(), re.getTargetReps(), unit);

            result.add(new ProgressionSuggestionResponse(re.getId(), re.getExercise().getId(), re.getExercise().getName(),
                    re.getTargetSets(), re.getTargetReps(), suggestion.type().name(), suggestion.weight(),
                    suggestion.reps(), unit.toDbValue(),
                    last.isEmpty() ? null : last.get(0).session().getStartedAt(),
                    ExerciseHistoryService.toSummaries(workingSets, unit)));
        }
        return result;
    }

    static Suggestion suggest(List<SetResult> lastWorkingSets, int targetSets, int targetReps, WeightUnit unit) {
        if (lastWorkingSets.isEmpty()) {
            return new Suggestion(SuggestionType.NO_HISTORY, null, targetReps);
        }

        BigDecimal topWeightKg = lastWorkingSets.stream()
                .map(SetResult::weightKg)
                .max(Comparator.naturalOrder())
                .orElseThrow();
        int weakestReps = lastWorkingSets.stream().mapToInt(SetResult::reps).min().orElseThrow();
        boolean targetAchieved = lastWorkingSets.size() >= targetSets && weakestReps >= targetReps;
        BigDecimal topWeight = unit.fromKg(topWeightKg);

        if (!targetAchieved) {
            return new Suggestion(SuggestionType.HOLD_WEIGHT, topWeight, Math.min(targetReps, weakestReps + 1));
        }
        if (topWeightKg.signum() == 0) {
            return new Suggestion(SuggestionType.INCREASE_REPS, topWeight, weakestReps + 1);
        }
        return new Suggestion(SuggestionType.INCREASE_WEIGHT, topWeight.add(unit.progressionIncrement()), targetReps);
    }
}
