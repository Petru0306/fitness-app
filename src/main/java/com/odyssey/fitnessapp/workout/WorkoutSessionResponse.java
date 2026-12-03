package com.odyssey.fitnessapp.workout;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record WorkoutSessionResponse(UUID id, UUID routineId, String routineName,
                                      OffsetDateTime startedAt, OffsetDateTime endedAt,
                                      String weightUnit, List<WorkoutSetResponse> sets) {
}
