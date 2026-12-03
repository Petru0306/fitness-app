package com.odyssey.fitnessapp.sync;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A whole session aggregate: the set list replaces the stored one (matched by id).
 * {@code routineId} pointing at a routine that no longer exists is stored as null,
 * matching the {@code ON DELETE SET NULL} behaviour of the column.
 */
public record SyncSession(@NotNull UUID id,
                          UUID routineId,
                          @NotNull OffsetDateTime startedAt,
                          OffsetDateTime endedAt,
                          @NotNull OffsetDateTime modifiedAt,
                          @NotNull @Size(max = 500) List<@NotNull @Valid SyncSet> sets) {
}
