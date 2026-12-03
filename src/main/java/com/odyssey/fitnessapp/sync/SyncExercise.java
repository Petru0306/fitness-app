package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A custom exercise. In a push only the user's own custom exercises are accepted; in a pull
 * predefined exercises are included too ({@code custom = false}, ignored in a push).
 */
public record SyncExercise(@NotNull UUID id,
                           @NotBlank @Size(max = 255) String name,
                           @NotNull UUID muscleGroupId,
                           boolean custom,
                           @NotNull OffsetDateTime modifiedAt) {
}
