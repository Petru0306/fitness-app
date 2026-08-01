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

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class WorkoutSessionRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private RoutineRepository routineRepository;

    @Autowired
    private WorkoutSessionRepository workoutSessionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void cascadePersistsAndOrphanRemovalDeletesWorkoutSets() {
        User user = new User("session-test@example.com", "irrelevant-hash");
        userRepository.save(user);

        List<Exercise> exercises = exerciseRepository.findAll();
        Exercise first = exercises.get(0);
        Exercise second = exercises.get(1);

        WorkoutSession session = new WorkoutSession(user, null);
        session.addSet(first, 1, new BigDecimal("100.00"), 8, false);
        session.addSet(second, 1, new BigDecimal("50.00"), 12, false);
        workoutSessionRepository.save(session);

        entityManager.flush();
        entityManager.clear();

        WorkoutSession reloaded = workoutSessionRepository.findById(session.getId()).orElseThrow();
        assertThat(reloaded.getWorkoutSets()).hasSize(2);

        WorkoutSet toRemove = reloaded.getWorkoutSets().get(0);
        reloaded.removeSet(toRemove);
        workoutSessionRepository.save(reloaded);

        entityManager.flush();
        entityManager.clear();

        WorkoutSession reloadedAgain = workoutSessionRepository.findById(session.getId()).orElseThrow();
        assertThat(reloadedAgain.getWorkoutSets()).hasSize(1);
    }

    @Test
    void deletingRoutineSetsWorkoutSessionRoutineToNullInsteadOfDeletingSession() {
        User user = new User("session-routine-test@example.com", "irrelevant-hash");
        userRepository.save(user);

        Exercise exercise = exerciseRepository.findAll().get(0);

        Routine routine = new Routine(user, "Leg Day");
        routine.addExercise(exercise, 0, 3, 10);
        routineRepository.save(routine);

        WorkoutSession session = new WorkoutSession(user, routine);
        session.addSet(exercise, 1, new BigDecimal("60.00"), 10, false);
        workoutSessionRepository.save(session);

        entityManager.flush();
        entityManager.clear();

        routineRepository.deleteById(routine.getId());
        entityManager.flush();
        entityManager.clear();

        WorkoutSession reloaded = workoutSessionRepository.findById(session.getId()).orElseThrow();
        assertThat(reloaded.getRoutine()).isNull();
    }
}
