package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** A custom food; nutrients per 100 g. Open Food Facts products are never synced (entries carry a copy). */
public record SyncFood(@NotNull UUID id,
                       @NotBlank @Size(max = 255) String name,
                       @Size(max = 255) String brand,
                       @NotNull @DecimalMin("0") @DecimalMax("1000") @Digits(integer = 4, fraction = 2) BigDecimal kcalPer100g,
                       @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal proteinPer100g,
                       @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal carbsPer100g,
                       @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal fatPer100g,
                       @DecimalMin(value = "0", inclusive = false) @DecimalMax("5000") @Digits(integer = 4, fraction = 2) BigDecimal servingGrams,
                       @Size(max = 100) String servingLabel,
                       @NotNull OffsetDateTime modifiedAt) {
}
