package com.odyssey.fitnessapp.nutrition;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class MealConverter implements AttributeConverter<Meal, String> {

    @Override
    public String convertToDatabaseColumn(Meal attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public Meal convertToEntityAttribute(String dbData) {
        return dbData == null ? null : Meal.fromDbValue(dbData);
    }
}
