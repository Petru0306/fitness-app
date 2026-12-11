package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/**
 * {@code targetRepsMin}: bottom of the rep range (top = {@code targetReps}), null for a single
 * target. {@code restSeconds}: fixed rest, null = automatic (the phone sizes it per set).
 */
public record SyncRoutineExercise(@NotNull UUID id,
                                  @NotNull UUID exerciseId,
                                  @PositiveOrZero int orderIndex,
                                  @Positive int targetSets,
                                  @Positive int targetReps,
                                  @Positive Integer targetRepsMin,
                                  @PositiveOrZero @Max(3600) Integer restSeconds,
                                  @Positive Integer supersetGroup) {
}
