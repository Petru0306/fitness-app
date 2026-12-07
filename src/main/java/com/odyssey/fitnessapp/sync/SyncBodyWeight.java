package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Always kg on the wire, 3 decimals (storage precision), like workout weights. */
public record SyncBodyWeight(@NotNull UUID id,
                             @NotNull LocalDate measuredOn,
                             @NotNull @DecimalMin("20") @DecimalMax("500") @Digits(integer = 3, fraction = 3) BigDecimal weightKg,
                             @NotNull OffsetDateTime modifiedAt) {
}
