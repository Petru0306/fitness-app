package com.odyssey.fitnessapp.sync;

/** Top-level synced entities. Child rows (routine exercises, sets) travel inside their aggregate. */
public enum SyncEntityType {
    EXERCISE,
    ROUTINE,
    SESSION,
    FOOD,
    FOOD_ENTRY,
    BODY_WEIGHT,
    MEASUREMENT_TYPE,
    MEASUREMENT,
    PHOTO,
    /** One per account (id = user id); it is only ever edited, so it never has a tombstone. */
    TRAINING_PROFILE,
    SPLIT;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static SyncEntityType fromDbValue(String dbValue) {
        return SyncEntityType.valueOf(dbValue.toUpperCase());
    }

    /** Null for anything that isn't the wire name of a type. */
    static SyncEntityType fromWire(String value) {
        if (value == null) return null;
        for (SyncEntityType type : values()) {
            if (type.toDbValue().equals(value)) return type;
        }
        return null;
    }
}
