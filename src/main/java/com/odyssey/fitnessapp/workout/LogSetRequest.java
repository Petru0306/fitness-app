package com.odyssey.fitnessapp.workout;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

public record LogSetRequest(@NotNull UUID exerciseId, @Positive int setNumber,
                             @NotNull @PositiveOrZero BigDecimal weight,
                             @Positive int reps, boolean warmup) {
}
