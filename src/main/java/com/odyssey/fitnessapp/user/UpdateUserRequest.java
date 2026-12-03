package com.odyssey.fitnessapp.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UpdateUserRequest(
        @NotNull @Pattern(regexp = "kg|lbs", message = "must be 'kg' or 'lbs'") String weightUnit) {
}
