package com.odyssey.fitnessapp.user;

public enum WeightUnit {
    KG,
    LBS;

    public String toDbValue() {
        return name().toLowerCase();
    }

    public static WeightUnit fromDbValue(String dbValue) {
        return WeightUnit.valueOf(dbValue.toUpperCase());
    }
}
