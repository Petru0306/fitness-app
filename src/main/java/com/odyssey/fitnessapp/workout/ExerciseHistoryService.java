package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ExerciseHistoryService {

    public static final int MAX_HISTORY_LIMIT = 50;

    private final WorkoutSessionRepository workoutSessionRepository;
    private final WorkoutSetRepository workoutSetRepository;
    private final ExerciseRepository exerciseRepository;

    public ExerciseHistoryService(WorkoutSessionRepository workoutSessionRepository,
                                  WorkoutSetRepository workoutSetRepository,
                                  ExerciseRepository exerciseRepository) {
        this.workoutSessionRepository = workoutSessionRepository;
        this.workoutSetRepository = workoutSetRepository;
        this.exerciseRepository = exerciseRepository;
    }

    /** One past session's sets for a single exercise, ordered by set number. */
    public record Performance(WorkoutSession session, List<WorkoutSet> sets) {
        public List<WorkoutSet> workingSets() {
            return sets.stream().filter(s -> !s.isWarmup()).toList();
        }
    }

    public ExerciseHistoryResponse getHistory(User user, UUID exerciseId, UUID excludeSessionId, int limit) {
        if (limit < 1 || limit > MAX_HISTORY_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_HISTORY_LIMIT);
        }
        Exercise exercise = exerciseRepository.findVisibleExercise(exerciseId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Exercise not found: " + exerciseId));
        WeightUnit unit = user.getWeightUnitPref();

        List<ExerciseHistoryEntryResponse> entries = findRecentPerformances(user.getId(), exerciseId, excludeSessionId, false, limit)
                .stream()
                .map(p -> new ExerciseHistoryEntryResponse(p.session().getId(), p.session().getStartedAt(),
                        p.session().getEndedAt(), toSummaries(p.sets(), unit)))
                .toList();
        return new ExerciseHistoryResponse(exercise.getId(), exercise.getName(), unit.toDbValue(), entries);
    }

    public List<Performance> findRecentPerformances(UUID userId, UUID exerciseId, UUID excludeSessionId,
                                                    boolean requireWorkingSet, int limit) {
        List<WorkoutSession> sessions = workoutSessionRepository.findRecentContainingExercise(
                userId, exerciseId, excludeSessionId, requireWorkingSet, Limit.of(limit));
        if (sessions.isEmpty()) {
            return List.of();
        }

        Map<UUID, List<WorkoutSet>> setsBySession = workoutSetRepository
                .findBySessionsAndExercise(sessions.stream().map(WorkoutSession::getId).toList(), exerciseId)
                .stream()
                .collect(Collectors.groupingBy(s -> s.getSession().getId()));

        return sessions.stream()
                .map(s -> new Performance(s, setsBySession.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    static List<SetSummaryResponse> toSummaries(List<WorkoutSet> sets, WeightUnit unit) {
        return sets.stream()
                .map(s -> new SetSummaryResponse(s.getSetNumber(), unit.fromKg(s.getWeight()), s.getReps(), s.isWarmup(), s.getRir()))
                .toList();
    }
}
