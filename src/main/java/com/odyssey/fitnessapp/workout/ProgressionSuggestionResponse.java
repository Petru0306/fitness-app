package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Suggested target for the next time this routine exercise is performed.
 * {@code suggestedWeight} is null when there is no history (the user picks a starting weight).
 * {@code targetRepsMin}-{@code targetReps} is the rep range (equal for a single target);
 * {@code sessionsAtWeight}: consecutive latest workouts at the current weight (plateau context).
 * {@code lastPerformedAt} / {@code lastWorkingSets} describe the latest session.
 */
public record ProgressionSuggestionResponse(UUID routineExerciseId, UUID exerciseId, String exerciseName,
                                            int targetSets, int targetRepsMin, int targetReps, String suggestionType,
                                            BigDecimal suggestedWeight, int suggestedReps, int sessionsAtWeight,
                                            String weightUnit,
                                            OffsetDateTime lastPerformedAt, List<SetSummaryResponse> lastWorkingSets) {
}
