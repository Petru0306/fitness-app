package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The account's onboarding answers; {@code id} is the user's id. Choices are strings, not enums, so
 * a value this server doesn't know rejects this item only, not the whole push.
 */
public record SyncTrainingProfile(@NotNull UUID id,
                                  @Pattern(regexp = "STRENGTH|HYPERTROPHY|GENERAL|HYBRID") String focus,
                                  @Pattern(regexp = "BEGINNER|INTERMEDIATE|ADVANCED") String experience,
                                  @Min(1) @Max(7) Integer daysPerWeek,
                                  @Min(15) @Max(240) Integer sessionMinutes,
                                  @Pattern(regexp = "COMMERCIAL|HOME|CROSSFIT|BODYWEIGHT") String gymType,
                                  @Size(max = 30) List<@NotNull @Pattern(regexp = "[a-z_]{1,30}") String> equipment,
                                  @Size(max = 30) List<@NotNull @Pattern(regexp = "[a-z_]{1,30}") String> priorityMuscles,
                                  Boolean guided,
                                  @Pattern(regexp = "MALE|FEMALE") String sex,
                                  LocalDate birthDate,
                                  @DecimalMin("120") @DecimalMax("230") BigDecimal heightCm,
                                  @NotNull OffsetDateTime modifiedAt) {
}
