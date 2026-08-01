package com.odyssey.fitnessapp.workout;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record RoutineResponse(UUID id, String name, List<RoutineExerciseResponse> exercises, OffsetDateTime createdAt) {
}
