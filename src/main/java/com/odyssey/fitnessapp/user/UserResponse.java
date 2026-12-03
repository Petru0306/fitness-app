package com.odyssey.fitnessapp.user;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserResponse(UUID id, String email, String weightUnit, OffsetDateTime createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getWeightUnitPref().toDbValue(), user.getCreatedAt());
    }
}
