package com.odyssey.fitnessapp.workout;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ExerciseHistoryEntryResponse(UUID sessionId, OffsetDateTime startedAt, OffsetDateTime endedAt,
                                           List<SetSummaryResponse> sets) {
}
