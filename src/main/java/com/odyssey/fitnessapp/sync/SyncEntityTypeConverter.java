package com.odyssey.fitnessapp.sync;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class SyncEntityTypeConverter implements AttributeConverter<SyncEntityType, String> {

    @Override
    public String convertToDatabaseColumn(SyncEntityType attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public SyncEntityType convertToEntityAttribute(String dbData) {
        return dbData == null ? null : SyncEntityType.fromDbValue(dbData);
    }
}
