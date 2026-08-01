package com.odyssey.fitnessapp.workout;

public enum RecordType {
    MAX_WEIGHT,
    ESTIMATED_1RM,
    MAX_SET_VOLUME;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static RecordType fromDbValue(String dbValue) {
        return RecordType.valueOf(dbValue.toUpperCase());
    }
}
