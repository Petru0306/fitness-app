package com.odyssey.fitnessapp.workout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record RoutineRequest(@NotBlank String name, @NotEmpty List<@Valid RoutineExerciseRequest> exercises) {
}
