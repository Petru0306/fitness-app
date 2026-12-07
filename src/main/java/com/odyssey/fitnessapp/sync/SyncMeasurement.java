package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Always cm (lengths) or % (body fat) on the wire, 4 decimals; inches are a display concern. */
public record SyncMeasurement(@NotNull UUID id,
                              @NotNull UUID typeId,
                              @NotNull LocalDate measuredOn,
                              @NotNull @DecimalMin("1") @DecimalMax("500") @Digits(integer = 3, fraction = 4) BigDecimal value,
                              @NotNull OffsetDateTime modifiedAt) {
}
