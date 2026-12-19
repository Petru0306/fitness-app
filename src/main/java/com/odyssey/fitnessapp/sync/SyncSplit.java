package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** A training plan: its routines in order. The active split is the one with the latest {@code activatedAt}. */
public record SyncSplit(@NotNull UUID id,
                        @NotBlank @Size(max = 255) String name,
                        @Pattern(regexp = "[a-z0-9_]{1,40}") String templateKey,
                        @NotNull @Size(max = 14) List<@NotNull UUID> routineIds,
                        OffsetDateTime activatedAt,
                        @NotNull OffsetDateTime modifiedAt) {
}
