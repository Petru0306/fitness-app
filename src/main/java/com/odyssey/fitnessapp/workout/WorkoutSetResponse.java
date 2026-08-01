package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.util.UUID;

public record WorkoutSetResponse(UUID id, UUID exerciseId, String exerciseName,
                                  int setNumber, BigDecimal weight, int reps, boolean warmup) {
}
