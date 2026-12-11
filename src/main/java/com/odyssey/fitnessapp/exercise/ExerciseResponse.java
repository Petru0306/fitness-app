package com.odyssey.fitnessapp.exercise;

import java.util.UUID;

/** {@code content}: how-to content of a library exercise, null for custom exercises. */
public record ExerciseResponse(UUID id, String name, String muscleGroup, boolean custom,
                               ExerciseContentResponse content) {
}
