package com.odyssey.fitnessapp.sync;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** {@code valueKg}: kg for max_weight / estimated_1rm, kg x reps for max_set_volume. */
public record SyncPersonalRecord(UUID exerciseId, String recordType, BigDecimal valueKg,
                                 OffsetDateTime achievedAt, UUID workoutSetId) {
}
