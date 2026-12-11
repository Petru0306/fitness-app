package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end through the services (real DB, rolled back): personal record recomputation after
 * deletions, per-exercise history, progression suggestions and kg/lbs conversion.
 */
@SpringBootTest
@Transactional
class WorkoutProgressIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private RoutineRepository routineRepository;
    @Autowired private PersonalRecordRepository personalRecordRepository;
    @Autowired private WorkoutSessionService workoutSessionService;
    @Autowired private ExerciseHistoryService exerciseHistoryService;
    @Autowired private ProgressionService progressionService;
    @Autowired private EntityManager entityManager;

    private User user;
    private Exercise bench;

    @BeforeEach
    void setUp() {
        user = userRepository.save(new User("progress-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        bench = exerciseRepository.findAll().stream()
                .filter(e -> e.getName().equals("Bench Press"))
                .findFirst().orElseThrow();
    }

    @Test
    void removingTheSetHoldingARecordFallsBackToTheNextBestSet() {
        WorkoutSession session = workoutSessionService.startSession(user, null);
        WorkoutSet first = log(session, 1, "100", 5);
        WorkoutSet best = log(session, 2, "110", 5);
        WorkoutSet third = log(session, 3, "105", 5);
        assertThat(maxWeight().getValue()).isEqualByComparingTo("110");

        workoutSessionService.removeSet(session.getId(), best.getId(), user);
        entityManager.flush();
        entityManager.clear();

        PersonalRecord record = maxWeight();
        assertThat(record.getValue()).isEqualByComparingTo("105");
        assertThat(record.getAchievedInSet().getId()).isEqualTo(third.getId());

        // A weaker set logged afterwards must not claim the record.
        log(session, 4, "90", 5);
        entityManager.flush();
        entityManager.clear();
        assertThat(maxWeight().getValue()).isEqualByComparingTo("105");
        assertThat(first.getId()).isNotNull();
    }

    @Test
    void deletingASessionRecomputesRecordsFromRemainingSessionsAndDropsOrphanedOnes() {
        WorkoutSession older = workoutSessionService.startSession(user, null);
        WorkoutSet olderSet = log(older, 1, "100", 5);
        WorkoutSession newer = workoutSessionService.startSession(user, null);
        log(newer, 1, "120", 5);
        assertThat(maxWeight().getValue()).isEqualByComparingTo("120");

        workoutSessionService.deleteSession(newer.getId(), user);
        entityManager.flush();
        entityManager.clear();

        PersonalRecord record = maxWeight();
        assertThat(record.getValue()).isEqualByComparingTo("100");
        assertThat(record.getAchievedInSet().getId()).isEqualTo(olderSet.getId());

        workoutSessionService.deleteSession(older.getId(), user);
        entityManager.flush();
        entityManager.clear();
        assertThat(personalRecordRepository.findAllByUserId(user.getId())).isEmpty();
    }

    @Test
    void historyIsNewestFirstAndCanExcludeTheInProgressSession() {
        WorkoutSession older = workoutSessionService.startSession(user, null);
        log(older, 1, "100", 5);
        WorkoutSession newer = workoutSessionService.startSession(user, null);
        log(newer, 1, "102.5", 5);
        log(newer, 2, "102.5", 4);
        setStartedAt(older, OffsetDateTime.now().minusDays(3));
        setStartedAt(newer, OffsetDateTime.now().minusDays(1));

        ExerciseHistoryResponse history = exerciseHistoryService.getHistory(user, bench.getId(), null, 10);
        assertThat(history.sessions()).extracting(ExerciseHistoryEntryResponse::sessionId)
                .containsExactly(newer.getId(), older.getId());
        assertThat(history.sessions().get(0).sets()).extracting(SetSummaryResponse::setNumber).containsExactly(1, 2);

        ExerciseHistoryResponse excluding = exerciseHistoryService.getHistory(user, bench.getId(), newer.getId(), 10);
        assertThat(excluding.sessions()).extracting(ExerciseHistoryEntryResponse::sessionId)
                .containsExactly(older.getId());
    }

    @Test
    void routineSuggestionsFollowLastPerformance() {
        Routine routine = new Routine(user, "Push");
        routine.addExercise(bench, 0, 3, 5);
        routineRepository.saveAndFlush(routine);

        assertThat(progressionService.suggestForRoutine(routine.getId(), user, null))
                .singleElement()
                .extracting(ProgressionSuggestionResponse::suggestionType)
                .isEqualTo("NO_HISTORY");

        WorkoutSession done = workoutSessionService.startSession(user, routine.getId());
        log(done, 1, "100", 5);
        log(done, 2, "100", 5);
        log(done, 3, "100", 5);
        WorkoutSession current = workoutSessionService.startSession(user, routine.getId());
        log(current, 1, "102.5", 5);
        log(current, 2, "102.5", 3);
        setStartedAt(done, OffsetDateTime.now().minusDays(2));
        setStartedAt(current, OffsetDateTime.now());

        ProgressionSuggestionResponse beforeToday =
                progressionService.suggestForRoutine(routine.getId(), user, current.getId()).get(0);
        assertThat(beforeToday.suggestionType()).isEqualTo("INCREASE_WEIGHT");
        assertThat(beforeToday.suggestedWeight()).isEqualByComparingTo("102.5");
        assertThat(beforeToday.lastWorkingSets()).hasSize(3);

        ProgressionSuggestionResponse afterToday =
                progressionService.suggestForRoutine(routine.getId(), user, null).get(0);
        assertThat(afterToday.suggestionType()).isEqualTo("HOLD_WEIGHT");
        assertThat(afterToday.suggestedWeight()).isEqualByComparingTo("102.5");
        assertThat(afterToday.suggestedReps()).isEqualTo(4);
    }

    @Test
    void suggestionsLookAtSeveralWorkoutsAndTheRoutinesRepRange() {
        Routine routine = new Routine(user, "Pull");
        routine.addExercise(new Routine.ExerciseSpec(null, bench, 0, 2, 10, 8, null, null));
        routineRepository.saveAndFlush(routine);

        ProgressionSuggestionResponse first = progressionService.suggestForRoutine(routine.getId(), user, null).get(0);
        assertThat(first.suggestionType()).isEqualTo("NO_HISTORY");
        assertThat(first.suggestedReps()).as("bottom of the 8-10 range").isEqualTo(8);
        assertThat(first.targetRepsMin()).isEqualTo(8);

        for (int daysAgo = 3; daysAgo >= 1; daysAgo--) {
            WorkoutSession session = workoutSessionService.startSession(user, routine.getId());
            log(session, 1, "60", 8);
            log(session, 2, "60", 8);
            setStartedAt(session, OffsetDateTime.now().minusDays(daysAgo));
        }

        ProgressionSuggestionResponse stuck = progressionService.suggestForRoutine(routine.getId(), user, null).get(0);
        assertThat(stuck.suggestionType()).isEqualTo("PLATEAU");
        assertThat(stuck.sessionsAtWeight()).isEqualTo(3);
        assertThat(stuck.suggestedWeight()).isEqualByComparingTo("60");
        assertThat(stuck.suggestedReps()).isEqualTo(9);
    }

    @Test
    void lbsUserEntersAndSeesLbsWhileStorageStaysKg() {
        user.setWeightUnitPref(WeightUnit.LBS);
        WorkoutSession session = workoutSessionService.startSession(user, null);
        log(session, 1, "225", 5);
        entityManager.flush();
        entityManager.clear();

        BigDecimal storedKg = (BigDecimal) entityManager
                .createNativeQuery("SELECT weight FROM workout_sets WHERE session_id = :id")
                .setParameter("id", session.getId())
                .getSingleResult();
        assertThat(storedKg).isEqualByComparingTo("102.058");

        ExerciseHistoryResponse history = exerciseHistoryService.getHistory(user, bench.getId(), null, 10);
        assertThat(history.weightUnit()).isEqualTo("lbs");
        assertThat(history.sessions().get(0).sets().get(0).weight()).isEqualByComparingTo("225.00");
    }

    private WorkoutSet log(WorkoutSession session, int setNumber, String weight, int reps) {
        return workoutSessionService.logSet(session.getId(), user,
                new LogSetRequest(bench.getId(), setNumber, new BigDecimal(weight), reps, false));
    }

    private PersonalRecord maxWeight() {
        return personalRecordRepository.findByUserAndExerciseAndRecordType(user, bench, RecordType.MAX_WEIGHT)
                .orElseThrow();
    }

    /** started_at is DB/creation-managed; pin it so ordering doesn't depend on timing within one transaction. */
    private void setStartedAt(WorkoutSession session, OffsetDateTime startedAt) {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE workout_sessions SET started_at = :at WHERE id = :id")
                .setParameter("at", startedAt)
                .setParameter("id", session.getId())
                .executeUpdate();
        entityManager.clear();
    }
}
