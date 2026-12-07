package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A kind of body measurement. Pushed: only the user's custom types. Pulled: predefined ones too
 * ({@code custom = false}; their name is a stable English key such as "waist", for clients to translate).
 */
public record SyncMeasurementType(@NotNull UUID id,
                                  @NotBlank @Size(max = 100) String name,
                                  @NotNull @Pattern(regexp = "length|percent") String unit,
                                  boolean custom,
                                  @NotNull OffsetDateTime modifiedAt) {
}
