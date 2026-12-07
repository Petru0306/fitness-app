package com.odyssey.fitnessapp.nutrition;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class FoodSourceConverter implements AttributeConverter<FoodSource, String> {

    @Override
    public String convertToDatabaseColumn(FoodSource attribute) {
        return attribute == null ? null : attribute.toDbValue();
    }

    @Override
    public FoodSource convertToEntityAttribute(String dbData) {
        return dbData == null ? null : FoodSource.fromDbValue(dbData);
    }
}
