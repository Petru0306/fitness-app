package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** The best record of a type across all exercises of a muscle group, with the exercise that holds it. */
public record MuscleGroupRecordResponse(String muscleGroup, String recordType, BigDecimal value, String weightUnit,
                                        UUID exerciseId, String exerciseName, OffsetDateTime achievedAt) {
}
