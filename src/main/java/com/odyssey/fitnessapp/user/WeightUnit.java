package com.odyssey.fitnessapp.user;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A user's display/input unit. All weights are persisted in kg; conversion happens only at the
 * API boundary (request in, response out), based on {@code users.weight_unit_pref}.
 */
public enum WeightUnit {
    KG(new BigDecimal("2.5")),
    LBS(new BigDecimal("5"));

    /** Scale of persisted kg values (workout_sets.weight, personal_records.value). */
    public static final int STORAGE_SCALE = 3;

    /** Scale of values returned to / accepted from clients, in the user's unit. */
    public static final int DISPLAY_SCALE = 2;

    /** Exact by definition (international avoirdupois pound). */
    private static final BigDecimal KG_PER_LB = new BigDecimal("0.45359237");

    private final BigDecimal progressionIncrement;

    WeightUnit(BigDecimal progressionIncrement) {
        this.progressionIncrement = progressionIncrement;
    }

    /** Converts a value expressed in this unit to kg, at storage precision. */
    public BigDecimal toKg(BigDecimal value) {
        BigDecimal kg = this == KG ? value : value.multiply(KG_PER_LB);
        return kg.setScale(STORAGE_SCALE, RoundingMode.HALF_UP);
    }

    /** Converts a stored kg value (or kg x reps volume) to this unit, at display precision. */
    public BigDecimal fromKg(BigDecimal kg) {
        BigDecimal value = this == KG ? kg : kg.divide(KG_PER_LB, 10, RoundingMode.HALF_UP);
        return value.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /** Smallest practical load jump in this unit (2.5 kg, or 5 lbs = a pair of 2.5 lb plates). */
    public BigDecimal progressionIncrement() {
        return progressionIncrement;
    }

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static WeightUnit fromDbValue(String dbValue) {
        return WeightUnit.valueOf(dbValue.toUpperCase());
    }
}
