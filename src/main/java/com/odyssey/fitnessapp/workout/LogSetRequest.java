package com.odyssey.fitnessapp.workout;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * @param weight in the user's preferred unit ({@code users.weight_unit_pref}); converted to kg before storage
 */
public record LogSetRequest(@NotNull UUID exerciseId, @Positive @Max(100) int setNumber,
                             @NotNull @PositiveOrZero @DecimalMax("2000") @Digits(integer = 4, fraction = 2) BigDecimal weight,
                             @Positive @Max(1000) int reps, boolean warmup) {
}
