package com.odyssey.fitnessapp.workout;

import java.util.UUID;

public record RoutineExerciseResponse(UUID id, UUID exerciseId, String exerciseName, int orderIndex, int targetSets,
                                       int targetReps, Integer targetRepsMin, Integer restSeconds,
                                       Integer supersetGroup) {
}
