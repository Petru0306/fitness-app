package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

/** Sync always carries canonical kg (3 decimals, storage precision); unit conversion is a display concern. */
public record SyncSet(@NotNull UUID id,
                      @NotNull UUID exerciseId,
                      @Positive @Max(100) int setNumber,
                      @NotNull @PositiveOrZero @DecimalMax("1000") @Digits(integer = 4, fraction = 3) BigDecimal weightKg,
                      @Positive @Max(1000) int reps,
                      boolean warmup) {
}
