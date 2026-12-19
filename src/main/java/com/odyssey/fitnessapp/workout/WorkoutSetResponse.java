package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.util.UUID;

/** {@code weight} is expressed in {@code weightUnit}, the user's preferred unit. */
public record WorkoutSetResponse(UUID id, UUID exerciseId, String exerciseName,
                                  int setNumber, BigDecimal weight, String weightUnit, int reps, boolean warmup, Integer rir) {
}
