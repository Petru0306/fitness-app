package com.odyssey.fitnessapp.workout;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/**
 * @param targetRepsMin bottom of the rep range (top = targetReps); omit for a single target
 * @param restSeconds   fixed rest after this exercise's sets; omit (null) for automatic rest
 * @param supersetGroup exercises sharing the same value form a superset/circuit; omit for a regular exercise
 */
public record RoutineExerciseRequest(@NotNull UUID exerciseId, @PositiveOrZero int orderIndex,
                                      @Positive int targetSets, @Positive int targetReps,
                                      @Positive Integer targetRepsMin,
                                      @PositiveOrZero @Max(3600) Integer restSeconds,
                                      @Positive Integer supersetGroup) {
}
