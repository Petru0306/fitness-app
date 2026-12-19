package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Suggested targets for a routine's exercises, from the last workouts (see {@link ProgressionRules}:
 * double progression over the routine's rep range, plateau and deload detection). Weights are
 * converted to the user's unit before the rules run, so the phone computes the same numbers.
 */
@Service
@Transactional(readOnly = true)
public class ProgressionService {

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
            List<ExerciseHistoryService.Performance> recent = exerciseHistoryService.findRecentPerformances(
                    user.getId(), re.getExercise().getId(), excludeSessionId, true, ProgressionRules.LOOKBACK);
            List<WorkoutSet> lastWorkingSets = recent.isEmpty() ? List.of() : recent.getFirst().workingSets();

            ProgressionRules.Suggestion suggestion = suggest(
                    recent.stream().map(ExerciseHistoryService.Performance::workingSets).toList(),
                    re.getTargetSets(), re.getRepRangeMin(), re.getTargetReps(), unit);

            result.add(new ProgressionSuggestionResponse(re.getId(), re.getExercise().getId(), re.getExercise().getName(),
                    re.getTargetSets(), re.getRepRangeMin(), re.getTargetReps(), suggestion.type().name(),
                    suggestion.weight() == null ? null : BigDecimal.valueOf(suggestion.weight(), 2),
                    suggestion.reps(), suggestion.sessionsAtWeight(), unit.toDbValue(),
                    recent.isEmpty() ? null : recent.getFirst().session().getStartedAt(),
                    ExerciseHistoryService.toSummaries(lastWorkingSets, unit)));
        }
        return result;
    }

    /** The rules on weights converted to hundredths of the user's unit (as the phone stores them). */
    static ProgressionRules.Suggestion suggest(List<List<WorkoutSet>> sessions, int targetSets, int repsMin, int repsMax,
                                               WeightUnit unit) {
        List<List<ProgressionRules.Set>> converted = sessions.stream()
                .map(sets -> sets.stream()
                        .map(set -> new ProgressionRules.Set(hundredths(unit.fromKg(set.getWeight())), set.getReps(),
                                set.getRir()))
                        .toList())
                .toList();
        return ProgressionRules.suggest(converted, targetSets, repsMin, repsMax, hundredths(unit.progressionIncrement()));
    }

    private static long hundredths(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }
}
