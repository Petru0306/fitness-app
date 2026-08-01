package com.odyssey.fitnessapp.exercise;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ExerciseRequest(@NotBlank String name, @NotNull UUID muscleGroupId) {
}
