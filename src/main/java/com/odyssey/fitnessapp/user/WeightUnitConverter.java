package com.odyssey.fitnessapp.user;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class WeightUnitConverter implements AttributeConverter<WeightUnit, String> {

    @Override
    public String convertToDatabaseColumn(WeightUnit attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public WeightUnit convertToEntityAttribute(String dbData) {
        return dbData == null ? null : WeightUnit.fromDbValue(dbData);
    }
}
