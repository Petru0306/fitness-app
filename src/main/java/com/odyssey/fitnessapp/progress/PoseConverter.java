package com.odyssey.fitnessapp.progress;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PoseConverter implements AttributeConverter<Pose, String> {

    @Override
    public String convertToDatabaseColumn(Pose attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public Pose convertToEntityAttribute(String dbData) {
        return dbData == null ? null : Pose.fromDbValue(dbData);
    }
}
