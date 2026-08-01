package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class RoutineRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private RoutineRepository routineRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void cascadePersistsAndOrphanRemovalDeletesRoutineExercises() {
        User user = new User("routine-test@example.com", "irrelevant-hash");
        userRepository.save(user);

        List<Exercise> exercises = exerciseRepository.findAll();
        Exercise first = exercises.get(0);
        Exercise second = exercises.get(1);

        Routine routine = new Routine(user, "Push Day");
        routine.addExercise(first, 0, 3, 10);
        routine.addExercise(second, 1, 3, 8);
        routineRepository.save(routine);

        entityManager.flush();
        entityManager.clear();

        Routine reloaded = routineRepository.findById(routine.getId()).orElseThrow();
        assertThat(reloaded.getRoutineExercises()).hasSize(2);

        RoutineExercise toRemove = reloaded.getRoutineExercises().get(0);
        reloaded.removeExercise(toRemove);
        routineRepository.save(reloaded);

        entityManager.flush();
        entityManager.clear();

        Routine reloadedAgain = routineRepository.findById(routine.getId()).orElseThrow();
        assertThat(reloadedAgain.getRoutineExercises()).hasSize(1);
    }
}
