package com.odyssey.fitnessapp.sync;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** A whole routine aggregate: the exercise list replaces the stored one (matched by id). */
public record SyncRoutine(@NotNull UUID id,
                          @NotBlank @Size(max = 255) String name,
                          @NotNull OffsetDateTime modifiedAt,
                          @NotEmpty @Size(max = 100) List<@NotNull @Valid SyncRoutineExercise> exercises) {
}
