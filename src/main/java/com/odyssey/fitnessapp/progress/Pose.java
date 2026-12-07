package com.odyssey.fitnessapp.progress;

public enum Pose {
    FRONT,
    SIDE,
    BACK,
    OTHER;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static Pose fromDbValue(String dbValue) {
        return Pose.valueOf(dbValue.toUpperCase());
    }
}
