package com.odyssey.fitnessapp.workout;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/**
 * @param restSeconds   rest after this exercise's sets; defaults to {@link Routine#DEFAULT_REST_SECONDS} when omitted
 * @param supersetGroup exercises sharing the same value form a superset/circuit; omit for a regular exercise
 */
public record RoutineExerciseRequest(@NotNull UUID exerciseId, @PositiveOrZero int orderIndex,
                                      @Positive int targetSets, @Positive int targetReps,
                                      @PositiveOrZero @Max(3600) Integer restSeconds,
                                      @Positive Integer supersetGroup) {

    public int restSecondsOrDefault() {
        return restSeconds == null ? Routine.DEFAULT_REST_SECONDS : restSeconds;
    }
}
