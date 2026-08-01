package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PersonalRecordResponse(UUID exerciseId, String exerciseName,
                                      String recordType, BigDecimal value, OffsetDateTime achievedAt) {
}
