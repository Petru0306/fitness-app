package com.odyssey.fitnessapp.workout;

import java.util.List;
import java.util.UUID;

/** Sessions are newest first, so {@code sessions.get(0)} is "last time you did this exercise". */
public record ExerciseHistoryResponse(UUID exerciseId, String exerciseName, String weightUnit,
                                      List<ExerciseHistoryEntryResponse> sessions) {
}
