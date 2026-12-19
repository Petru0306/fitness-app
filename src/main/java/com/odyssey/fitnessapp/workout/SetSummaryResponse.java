package com.odyssey.fitnessapp.workout;

import java.math.BigDecimal;

/** A set as shown in history/progression views; weight is in the user's preferred unit. */
public record SetSummaryResponse(int setNumber, BigDecimal weight, int reps, boolean warmup, Integer rir) {
}
