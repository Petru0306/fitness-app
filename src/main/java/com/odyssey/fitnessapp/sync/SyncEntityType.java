package com.odyssey.fitnessapp.sync;

/** Top-level synced entities. Child rows (routine exercises, sets) travel inside their aggregate. */
public enum SyncEntityType {
    EXERCISE,
    ROUTINE,
    SESSION;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static SyncEntityType fromDbValue(String dbValue) {
        return SyncEntityType.valueOf(dbValue.toUpperCase());
    }
}
