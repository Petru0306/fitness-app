package com.odyssey.fitnessapp.exercise;

import java.util.UUID;

public record ExerciseResponse(UUID id, String name, String muscleGroup, boolean custom) {
}
