package com.odyssey.fitnessapp.progress;

import java.math.BigDecimal;

/** What a measurement type's values are: a length in cm, or a percentage (body fat). */
public enum MeasurementUnit {
    LENGTH(new BigDecimal("1"), new BigDecimal("500")),
    PERCENT(new BigDecimal("1"), new BigDecimal("75"));

    private final BigDecimal min;
    private final BigDecimal max;

    MeasurementUnit(BigDecimal min, BigDecimal max) {
        this.min = min;
        this.max = max;
    }

    public boolean accepts(BigDecimal value) {
        return value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
    }

    public BigDecimal min() {
        return min;
    }

    public BigDecimal max() {
        return max;
    }

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static MeasurementUnit fromDbValue(String dbValue) {
        return MeasurementUnit.valueOf(dbValue.toUpperCase());
    }
}
