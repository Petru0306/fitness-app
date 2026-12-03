package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Suggested target for the next time this routine exercise is performed.
 * {@code suggestedWeight} is null when there is no history (the user picks a starting weight).
 * {@code lastPerformedAt} / {@code lastWorkingSets} describe the session the suggestion is based on.
 */
public record ProgressionSuggestionResponse(UUID routineExerciseId, UUID exerciseId, String exerciseName,
                                            int targetSets, int targetReps, String suggestionType,
                                            BigDecimal suggestedWeight, int suggestedReps, String weightUnit,
                                            OffsetDateTime lastPerformedAt, List<SetSummaryResponse> lastWorkingSets) {
}
