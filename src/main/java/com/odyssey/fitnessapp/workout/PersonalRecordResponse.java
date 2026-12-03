package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code value} is in {@code weightUnit}: a weight for max_weight / estimated_1rm, and
 * weight x reps for max_set_volume.
 */
public record PersonalRecordResponse(UUID exerciseId, String exerciseName, String muscleGroup,
                                      String recordType, BigDecimal value, String weightUnit,
                                      OffsetDateTime achievedAt) {
}
