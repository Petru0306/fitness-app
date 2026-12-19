package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SyncDeletion(@NotNull @Pattern(regexp = "exercise|routine|session|food|food_entry|body_weight|measurement_type|measurement|photo|split") String entityType,
                           @NotNull UUID id,
                           @NotNull OffsetDateTime deletedAt) {
}
