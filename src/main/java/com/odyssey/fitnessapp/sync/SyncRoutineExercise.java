package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record SyncRoutineExercise(@NotNull UUID id,
                                  @NotNull UUID exerciseId,
                                  @PositiveOrZero int orderIndex,
                                  @Positive int targetSets,
                                  @Positive int targetReps,
                                  @PositiveOrZero @Max(3600) int restSeconds,
                                  @Positive Integer supersetGroup) {
}
