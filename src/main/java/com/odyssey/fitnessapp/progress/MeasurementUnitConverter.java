package com.odyssey.fitnessapp.progress;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class MeasurementUnitConverter implements AttributeConverter<MeasurementUnit, String> {

    @Override
    public String convertToDatabaseColumn(MeasurementUnit attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public MeasurementUnit convertToEntityAttribute(String dbData) {
        return dbData == null ? null : MeasurementUnit.fromDbValue(dbData);
    }
}
