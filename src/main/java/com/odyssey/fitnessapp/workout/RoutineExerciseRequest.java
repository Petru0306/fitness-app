package com.odyssey.fitnessapp.workout;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record RoutineExerciseRequest(@NotNull UUID exerciseId, @PositiveOrZero int orderIndex,
                                      @Positive int targetSets, @Positive int targetReps) {
}
