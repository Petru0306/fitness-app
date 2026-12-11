package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.MuscleGroup;
import com.odyssey.fitnessapp.workout.Routine.ExerciseSpec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoutineValidationTest {

    private static final Exercise EXERCISE = new Exercise(new MuscleGroup("chest"), "Bench Press", false);

    private static ExerciseSpec spec(int orderIndex, Integer supersetGroup) {
        return new ExerciseSpec(null, EXERCISE, orderIndex, 3, 10, null, 90, supersetGroup);
    }

    @Test
    void acceptsAdjacentSupersetMembersRegardlessOfInputOrder() {
        assertThatCode(() -> Routine.validate(List.of(
                spec(0, null), spec(2, 1), spec(1, 1), spec(3, 2), spec(5, 2), spec(4, 2), spec(6, null))))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsSupersetInterruptedByAnotherExercise() {
        assertThatThrownBy(() -> Routine.validate(List.of(spec(0, 1), spec(1, null), spec(2, 1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("adjacent");
    }

    @Test
    void rejectsSingleMemberSuperset() {
        assertThatThrownBy(() -> Routine.validate(List.of(spec(0, 1), spec(1, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 2");
    }

    @Test
    void rejectsDuplicateOrderIndex() {
        assertThatThrownBy(() -> Routine.validate(List.of(spec(0, null), spec(0, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate orderIndex");
    }
}
