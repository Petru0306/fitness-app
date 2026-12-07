package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A progress photo's metadata. The picture itself goes through {@code /api/photos/{id}/content};
 * {@code hasContent} (set by the server in a pull; clients omit it in a push, and it is ignored there) tells other devices whether it can be downloaded yet.
 */
public record SyncPhoto(@NotNull UUID id,
                        @NotNull LocalDate takenOn,
                        @NotNull @Pattern(regexp = "front|side|back|other") String pose,
                        @NotNull OffsetDateTime modifiedAt,
                        Boolean hasContent) {
}
