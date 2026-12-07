package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One logged food. The name and nutrients (per 100 g) are the copy taken when it was logged;
 * {@code foodId} only records where they came from, and is stored as null if that food is
 * unknown or not usable by this user.
 */
public record SyncFoodEntry(@NotNull UUID id,
                            @NotNull LocalDate loggedOn,
                            @NotNull @Pattern(regexp = "breakfast|lunch|dinner|snack") String meal,
                            UUID foodId,
                            @NotBlank @Size(max = 255) String foodName,
                            @Size(max = 255) String foodBrand,
                            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("5000") @Digits(integer = 4, fraction = 2) BigDecimal quantityGrams,
                            @NotNull @DecimalMin("0") @DecimalMax("1000") @Digits(integer = 4, fraction = 2) BigDecimal kcalPer100g,
                            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal proteinPer100g,
                            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal carbsPer100g,
                            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal fatPer100g,
                            @NotNull OffsetDateTime modifiedAt) {
}
