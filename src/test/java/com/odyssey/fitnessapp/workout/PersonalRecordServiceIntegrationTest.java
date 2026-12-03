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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PersonalRecordServiceIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private WorkoutSessionRepository workoutSessionRepository;

    @Autowired
    private PersonalRecordRepository personalRecordRepository;

    @Autowired
    private PersonalRecordService personalRecordService;

    @Autowired
    private EntityManager entityManager;

    @Test
    void firstNonWarmupSetCreatesAllThreeRecordTypes() {
        User user = new User("pr-test-1@example.com", "irrelevant-hash");
        userRepository.save(user);
        Exercise exercise = exerciseRepository.findAll().get(0);

        WorkoutSession session = new WorkoutSession(user, null);
        WorkoutSet set = session.addSet(exercise, 1, new BigDecimal("100.00"), 5, false);
        workoutSessionRepository.save(session);
        entityManager.flush();

        personalRecordService.updateRecordsForSet(set);
        entityManager.flush();
        entityManager.clear();

        Optional<PersonalRecord> maxWeight = personalRecordRepository
                .findByUserAndExerciseAndRecordType(user, exercise, RecordType.MAX_WEIGHT);
        Optional<PersonalRecord> maxVolume = personalRecordRepository
                .findByUserAndExerciseAndRecordType(user, exercise, RecordType.MAX_SET_VOLUME);
        Optional<PersonalRecord> estimated1rm = personalRecordRepository
                .findByUserAndExerciseAndRecordType(user, exercise, RecordType.ESTIMATED_1RM);

        assertThat(maxWeight).isPresent();
        assertThat(maxWeight.get().getValue()).isEqualByComparingTo("100.00");

        assertThat(maxVolume).isPresent();
        assertThat(maxVolume.get().getValue()).isEqualByComparingTo("500.00");

        // Epley: 100 * (1 + 5/30) = 116.666..., stored at 3 decimals (V11)
        assertThat(estimated1rm).isPresent();
        assertThat(estimated1rm.get().getValue()).isEqualByComparingTo("116.667");
    }

    @Test
    void warmupSetDoesNotCreateRecords() {
        User user = new User("pr-test-2@example.com", "irrelevant-hash");
        userRepository.save(user);
        Exercise exercise = exerciseRepository.findAll().get(0);

        WorkoutSession session = new WorkoutSession(user, null);
        WorkoutSet set = session.addSet(exercise, 1, new BigDecimal("200.00"), 5, true);
        workoutSessionRepository.save(session);
        entityManager.flush();

        personalRecordService.updateRecordsForSet(set);
        entityManager.flush();
        entityManager.clear();

        assertThat(personalRecordRepository
                .findByUserAndExerciseAndRecordType(user, exercise, RecordType.MAX_WEIGHT))
                .isEmpty();
    }

    @Test
    void betterSetUpdatesRecordAndWorseSetDoesNotOverwriteIt() {
        User user = new User("pr-test-3@example.com", "irrelevant-hash");
        userRepository.save(user);
        Exercise exercise = exerciseRepository.findAll().get(0);

        WorkoutSession session = new WorkoutSession(user, null);
        WorkoutSet firstSet = session.addSet(exercise, 1, new BigDecimal("100.00"), 5, false);
        WorkoutSet betterSet = session.addSet(exercise, 2, new BigDecimal("110.00"), 5, false);
        WorkoutSet worseSet = session.addSet(exercise, 3, new BigDecimal("90.00"), 5, false);
        workoutSessionRepository.save(session);
        entityManager.flush();

        personalRecordService.updateRecordsForSet(firstSet);
        entityManager.flush();

        personalRecordService.updateRecordsForSet(betterSet);
        entityManager.flush();

        personalRecordService.updateRecordsForSet(worseSet);
        entityManager.flush();
        entityManager.clear();

        PersonalRecord maxWeight = personalRecordRepository
                .findByUserAndExerciseAndRecordType(user, exercise, RecordType.MAX_WEIGHT)
                .orElseThrow();
        assertThat(maxWeight.getValue()).isEqualByComparingTo("110.00");
        assertThat(maxWeight.getAchievedInSet().getId()).isEqualTo(betterSet.getId());

        // upsert, not insert-per-attempt: still exactly one row per (user, exercise, record_type)
        List<PersonalRecord> allForThisExercise = personalRecordRepository.findAll().stream()
                .filter(r -> r.getExercise().getId().equals(exercise.getId())
                        && r.getUser().getId().equals(user.getId()))
                .toList();
        assertThat(allForThisExercise).hasSize(3);
    }
}
