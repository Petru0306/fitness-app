package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.exercise.ExerciseContentResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A custom exercise. In a push only the user's own custom exercises are accepted; in a pull
 * predefined exercises are included too ({@code custom = false}, ignored in a push), with their
 * how-to {@code content} (null for custom exercises; ignored in a push).
 */
public record SyncExercise(@NotNull UUID id,
                           @NotBlank @Size(max = 255) String name,
                           @NotNull UUID muscleGroupId,
                           boolean custom,
                           @NotNull OffsetDateTime modifiedAt,
                           ExerciseContentResponse content) {

    public SyncExercise(UUID id, String name, UUID muscleGroupId, boolean custom, OffsetDateTime modifiedAt) {
        this(id, name, muscleGroupId, custom, modifiedAt, null);
    }
}
