package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.exercise.MuscleGroupRepository;
import com.odyssey.fitnessapp.sync.SyncItemResult.Status;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sync against the real database. Not @Transactional: every pushed item commits in its own
 * transaction (by design), so test data is committed and removed explicitly in tearDown.
 */
@SpringBootTest
class SyncIntegrationTest {

    @Autowired private SyncService syncService;
    @Autowired private UserRepository userRepository;
    @Autowired private ExerciseRepository exerciseRepository;
    @Autowired private MuscleGroupRepository muscleGroupRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID> userIds = new ArrayList<>();
    private User user;
    private UUID bench;
    private UUID chest;
    private OffsetDateTime t0;

    @BeforeEach
    void setUp() {
        user = newUser();
        bench = exerciseRepository.findAll().stream().filter(e -> e.getName().equals("Bench Press")).findFirst().orElseThrow().getId();
        chest = muscleGroupRepository.findAll().stream().filter(m -> m.getName().equals("chest")).findFirst().orElseThrow().getId();
        t0 = OffsetDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MICROS);
    }

    @AfterEach
    void tearDown() {
        for (UUID id : userIds) {
            jdbc.update("DELETE FROM personal_records WHERE user_id = ?", id);
            jdbc.update("DELETE FROM workout_sessions WHERE user_id = ?", id);
            jdbc.update("DELETE FROM routines WHERE user_id = ?", id);
            jdbc.update("DELETE FROM exercises WHERE created_by_user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    void offlineWorkoutIsCreatedOnceAndRePushIsIdempotent() {
        UUID fly = UUID.randomUUID();
        UUID routineId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        SyncPushRequest push = new SyncPushRequest(
                List.of(new SyncExercise(fly, "Cable Fly", chest, true, t0)),
                List.of(new SyncRoutine(routineId, "Push", t0, List.of(
                        new SyncRoutineExercise(UUID.randomUUID(), bench, 0, 3, 5, null, 120, null),
                        new SyncRoutineExercise(UUID.randomUUID(), fly, 1, 3, 12, 8, null, null)))),
                List.of(session(sessionId, routineId, t0, set(bench, 1, "100", 5), set(bench, 2, "100", 5), set(fly, 1, "20", 12))),
                null);

        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);
        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);

        assertThat(count("SELECT count(*) FROM workout_sets WHERE session_id = ?", sessionId)).isEqualTo(3);
        SyncPullResponse pull = syncService.pull(user.getId(), null);
        assertThat(pull.sessions()).singleElement().satisfies(s -> {
            assertThat(s.routineId()).isEqualTo(routineId);
            assertThat(s.sets()).hasSize(3);
        });
        assertThat(pull.routines()).singleElement().satisfies(r -> assertThat(r.exercises()).hasSize(2));
        assertThat(pull.exercises()).anySatisfy(e -> {
            assertThat(e.id()).isEqualTo(fly);
            assertThat(e.custom()).isTrue();
        });
        assertThat(pull.personalRecords()).anySatisfy(pr -> {
            assertThat(pr.exerciseId()).isEqualTo(bench);
            assertThat(pr.recordType()).isEqualTo("max_weight");
            assertThat(pr.valueKg()).isEqualByComparingTo("100");
        });
    }

    @Test
    void lastWriteWinsOnClientModificationTime() {
        UUID sessionId = UUID.randomUUID();
        UUID setId = UUID.randomUUID();
        push(session(sessionId, null, t0.plusMinutes(10), new SyncSet(setId, bench, 1, new BigDecimal("100"), 5, false)));

        // An older edit from another device loses...
        assertThat(push(session(sessionId, null, t0.plusMinutes(5), new SyncSet(setId, bench, 1, new BigDecimal("80"), 5, false))))
                .isEqualTo(Status.STALE);
        assertThat(maxWeightKg()).isEqualByComparingTo("100");

        // ...a newer one wins, edits the set in place, and the record follows it down.
        assertThat(push(session(sessionId, null, t0.plusMinutes(20), new SyncSet(setId, bench, 1, new BigDecimal("90"), 5, false))))
                .isEqualTo(Status.APPLIED);
        assertThat(count("SELECT count(*) FROM workout_sets WHERE session_id = ?", sessionId)).isEqualTo(1);
        assertThat(maxWeightKg()).isEqualByComparingTo("90");
    }

    @Test
    void repsInReserveRoundTripAndAnImpossibleValueIsRejected() {
        UUID sessionId = UUID.randomUUID();
        UUID rated = UUID.randomUUID();
        UUID unrated = UUID.randomUUID();
        assertThat(push(session(sessionId, null, t0, new SyncSet(rated, bench, 1, new BigDecimal("100"), 5, false, 2),
                new SyncSet(unrated, bench, 2, new BigDecimal("100"), 5, false)))).isEqualTo(Status.APPLIED);
        assertThat(syncService.pull(user.getId(), null).sessions().getFirst().sets())
                .extracting(SyncSet::rir).containsExactly(2, null);

        // Rating it later edits the stored set in place.
        assertThat(push(session(sessionId, null, t0.plusMinutes(1),
                new SyncSet(rated, bench, 1, new BigDecimal("100"), 5, false, 0)))).isEqualTo(Status.APPLIED);
        assertThat(syncService.pull(user.getId(), null).sessions().getFirst().sets())
                .extracting(SyncSet::rir).containsExactly(0);

        assertThat(push(session(sessionId, null, t0.plusMinutes(2),
                new SyncSet(rated, bench, 1, new BigDecimal("100"), 5, false, 7)))).isEqualTo(Status.REJECTED);
    }

    @Test
    void theTrainingProfileIsOnePerAccountAndLastWriteWins() {
        assertThat(syncService.pull(user.getId(), null).trainingProfile()).isNull();

        assertThat(pushProfile(user, profile(user.getId(), "STRENGTH", 4, t0))).isEqualTo(Status.APPLIED);
        assertThat(pushProfile(user, profile(user.getId(), "STRENGTH", 4, t0))).isEqualTo(Status.APPLIED);
        assertThat(pushProfile(user, profile(user.getId(), "GENERAL", 2, t0.minusMinutes(5)))).isEqualTo(Status.STALE);

        SyncTrainingProfile stored = syncService.pull(user.getId(), OffsetDateTime.now()).trainingProfile();
        assertThat(stored.focus()).isEqualTo("STRENGTH");
        assertThat(stored.daysPerWeek()).isEqualTo(4);
        assertThat(stored.equipment()).containsExactly("barbell", "dumbbell");
        assertThat(stored.priorityMuscles()).isEmpty();
        assertThat(stored.birthDate()).isEqualTo(LocalDate.of(1995, 4, 12));
        assertThat(stored.heightCm()).isEqualByComparingTo("181.5");
        assertThat(stored.modifiedAt()).isEqualTo(t0);
    }

    @Test
    void anotherAccountsProfileAndInvalidAnswersAreRejected() {
        User bob = newUser();
        pushProfile(user, profile(user.getId(), "STRENGTH", 4, t0));

        assertThat(pushProfile(bob, profile(user.getId(), "GENERAL", 2, t0.plusMinutes(5)))).isEqualTo(Status.REJECTED);
        assertThat(pushProfile(user, profile(user.getId(), "ASTRONAUT", 4, t0.plusMinutes(5)))).isEqualTo(Status.REJECTED);
        assertThat(pushProfile(user, profile(user.getId(), "GENERAL", 8, t0.plusMinutes(5)))).isEqualTo(Status.REJECTED);
        assertThat(syncService.push(user, new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("training_profile", user.getId(), t0.plusMinutes(5))))).results().getFirst().status())
                .isEqualTo(Status.REJECTED);

        assertThat(syncService.pull(user.getId(), null).trainingProfile().focus()).isEqualTo("STRENGTH");
        assertThat(syncService.pull(bob.getId(), null).trainingProfile()).isNull();
    }

    @Test
    void aSplitKeepsItsOrderAndSurvivesTheDeletionOfOneOfItsRoutines() {
        UUID splitId = UUID.randomUUID();
        UUID upper = UUID.randomUUID();
        UUID lower = UUID.randomUUID();
        assertThat(pushSplit(user, split(splitId, "Upper / Lower", List.of(upper, lower), t0, t0))).isEqualTo(Status.APPLIED);
        assertThat(pushSplit(user, split(splitId, "Older", List.of(lower), null, t0.minusMinutes(1)))).isEqualTo(Status.STALE);
        assertThat(pushSplit(user, split(splitId, "Upper / Lower", List.of(lower, upper), t0, t0.plusMinutes(1)))).isEqualTo(Status.APPLIED);

        assertThat(syncService.push(user, new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("routine", upper, t0.plusMinutes(2))))).results().getFirst().status()).isEqualTo(Status.APPLIED);

        assertThat(syncService.pull(user.getId(), null).splits()).singleElement().satisfies(s -> {
            assertThat(s.name()).isEqualTo("Upper / Lower");
            assertThat(s.templateKey()).isEqualTo("upper_lower");
            assertThat(s.routineIds()).containsExactly(lower, upper);
            assertThat(s.activatedAt()).isEqualTo(t0);
        });

        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();
        assertThat(syncService.push(user, new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("split", splitId, t0.plusMinutes(3))))).results().getFirst().status()).isEqualTo(Status.APPLIED);
        assertThat(syncService.pull(user.getId(), null).splits()).isEmpty();
        assertThat(syncService.pull(user.getId(), cursor).deletions()).extracting(SyncDeletion::entityType).contains("split");
    }

    @Test
    void invalidAndForeignSplitsAreRejected() {
        UUID splitId = UUID.randomUUID();
        UUID day = UUID.randomUUID();
        pushSplit(user, split(splitId, "Mine", List.of(day), null, t0));

        assertThat(pushSplit(newUser(), split(splitId, "Theirs", List.of(day), null, t0.plusMinutes(1)))).isEqualTo(Status.REJECTED);
        assertThat(pushSplit(user, split(splitId, "Twice", List.of(day, day), null, t0.plusMinutes(1)))).isEqualTo(Status.REJECTED);
        assertThat(pushSplit(user, split(splitId, " ", List.of(day), null, t0.plusMinutes(1)))).isEqualTo(Status.REJECTED);
        assertThat(pushSplit(user, split(splitId, "Future", List.of(day), OffsetDateTime.now().plusDays(1), t0.plusMinutes(1))))
                .isEqualTo(Status.REJECTED);

        assertThat(syncService.pull(user.getId(), null).splits()).extracting(SyncSplit::name).containsExactly("Mine");
    }

    private Status pushSplit(User owner, SyncSplit split) {
        return syncService.push(owner, new SyncPushRequest(null, null, null, null, null, null, null, null, null, null, null,
                List.of(split))).results().getFirst().status();
    }

    private static SyncSplit split(UUID id, String name, List<UUID> routines, OffsetDateTime activatedAt, OffsetDateTime modifiedAt) {
        return new SyncSplit(id, name, "upper_lower", routines, activatedAt, modifiedAt);
    }

    private Status pushProfile(User owner, SyncTrainingProfile profile) {
        return syncService.push(owner, new SyncPushRequest(null, null, null, null, null, null, null, null, null, null,
                List.of(profile))).results().getFirst().status();
    }

    private static SyncTrainingProfile profile(UUID id, String focus, int days, OffsetDateTime modifiedAt) {
        return new SyncTrainingProfile(id, focus, "INTERMEDIATE", days, 60, "COMMERCIAL", List.of("barbell", "dumbbell"),
                null, true, "MALE", LocalDate.of(1995, 4, 12), new BigDecimal("181.5"), modifiedAt);
    }

    @Test
    void aStaleClientGetsTheServerVersionOnItsNextIncrementalPull() {
        UUID sessionId = UUID.randomUUID();
        push(session(sessionId, null, t0.plusMinutes(10), set(bench, 1, "100", 5)));
        // The server version is older than this client's cursor, so a plain incremental pull would skip it.
        jdbc.update("UPDATE workout_sessions SET updated_at = now() - interval '1 hour' WHERE id = ?", sessionId);
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        assertThat(push(session(sessionId, null, t0.plusMinutes(5), set(bench, 1, "80", 5)))).isEqualTo(Status.STALE);

        assertThat(syncService.pull(user.getId(), cursor).sessions()).singleElement().satisfies(s -> {
            assertThat(s.modifiedAt()).isEqualTo(t0.plusMinutes(10));
            assertThat(s.sets().get(0).weightKg()).isEqualByComparingTo("100");
        });
    }

    @Test
    void aStaleEditOfADeletedEntityGetsTheDeletionOnItsNextIncrementalPull() {
        UUID sessionId = UUID.randomUUID();
        push(session(sessionId, null, t0, set(bench, 1, "100", 5)));
        syncService.push(user, new SyncPushRequest(null, null, null, List.of(new SyncDeletion("session", sessionId, t0.plusMinutes(10)))));
        jdbc.update("UPDATE sync_tombstones SET recorded_at = now() - interval '1 hour' WHERE entity_id = ?", sessionId);
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        assertThat(push(session(sessionId, null, t0.plusMinutes(5), set(bench, 1, "100", 5)))).isEqualTo(Status.STALE);

        assertThat(syncService.pull(user.getId(), cursor).deletions()).extracting(SyncDeletion::id).containsExactly(sessionId);
    }

    @Test
    void removingAndRenumberingSetsThroughSyncRecomputesRecords() {
        UUID sessionId = UUID.randomUUID();
        SyncSet a = set(bench, 1, "100", 5);
        SyncSet b = set(bench, 2, "120", 5);
        push(session(sessionId, null, t0, a, b));
        assertThat(maxWeightKg()).isEqualByComparingTo("120");

        // b dropped, a renumbered, a new set takes number 1: in-place updates that only satisfy
        // the (session, exercise, set_number) uniqueness once the whole flush is done.
        SyncSet aRenumbered = new SyncSet(a.id(), bench, 2, a.weightKg(), a.reps(), false);
        SyncSet c = set(bench, 1, "105", 3);
        assertThat(push(session(sessionId, null, t0.plusMinutes(1), aRenumbered, c))).isEqualTo(Status.APPLIED);

        assertThat(maxWeightKg()).isEqualByComparingTo("105");
        assertThat(count("SELECT count(*) FROM workout_sets WHERE id = ?", b.id())).isZero();
    }

    @Test
    void deletionIsPulledAsTombstoneAndBeatsOlderEditsButNotNewerOnes() {
        UUID sessionId = UUID.randomUUID();
        push(session(sessionId, null, t0, set(bench, 1, "100", 5)));
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        SyncPushRequest delete = new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("session", sessionId, t0.plusMinutes(10))));
        assertThat(syncService.push(user, delete).results()).extracting(SyncItemResult::status).containsExactly(Status.APPLIED);
        assertThat(syncService.pull(user.getId(), null).personalRecords()).isEmpty();

        SyncPullResponse incremental = syncService.pull(user.getId(), cursor);
        assertThat(incremental.deletions()).singleElement().satisfies(d -> {
            assertThat(d.entityType()).isEqualTo("session");
            assertThat(d.id()).isEqualTo(sessionId);
        });

        // A stale offline edit made before the deletion must not resurrect the session...
        assertThat(push(session(sessionId, null, t0.plusMinutes(5), set(bench, 1, "100", 5)))).isEqualTo(Status.STALE);
        assertThat(count("SELECT count(*) FROM workout_sessions WHERE id = ?", sessionId)).isZero();

        // ...but an edit made after it does, and the tombstone goes away.
        assertThat(push(session(sessionId, null, t0.plusMinutes(15), set(bench, 1, "100", 5)))).isEqualTo(Status.APPLIED);
        assertThat(count("SELECT count(*) FROM sync_tombstones WHERE entity_id = ?", sessionId)).isZero();
    }

    @Test
    void incrementalPullReturnsOnlyWhatChangedSinceTheCursor() {
        UUID first = UUID.randomUUID();
        push(session(first, null, t0, set(bench, 1, "100", 5)));
        SyncPullResponse initial = syncService.pull(user.getId(), null);
        assertThat(initial.exercises()).extracting(SyncExercise::id).contains(bench);

        // Move the first session's server write time before the cursor window, as if it was synced long ago.
        jdbc.update("UPDATE workout_sessions SET updated_at = now() - interval '1 hour' WHERE id = ?", first);
        jdbc.update("UPDATE exercises SET updated_at = now() - interval '1 hour' WHERE id = ?", bench);
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        UUID second = UUID.randomUUID();
        push(session(second, null, t0.plusMinutes(1), set(bench, 1, "102.5", 5)));

        SyncPullResponse incremental = syncService.pull(user.getId(), cursor);
        assertThat(incremental.sessions()).extracting(SyncSession::id).containsExactly(second);
        assertThat(incremental.exercises()).extracting(SyncExercise::id).doesNotContain(bench);
    }

    @Test
    void foreignIdsAreRejectedAndOneBadItemDoesNotBlockTheRest() {
        UUID aliceSession = UUID.randomUUID();
        UUID aliceExercise = UUID.randomUUID();
        syncService.push(user, new SyncPushRequest(List.of(new SyncExercise(aliceExercise, "Alice's Fly", chest, true, t0)),
                null, List.of(session(aliceSession, null, t0, set(bench, 1, "100", 5))), null));

        User bob = newUser();
        UUID bobSession = UUID.randomUUID();
        SyncPushResponse response = syncService.push(bob, new SyncPushRequest(
                List.of(new SyncExercise(aliceExercise, "hijack", chest, true, t0.plusMinutes(1))),
                null,
                List.of(
                        session(aliceSession, null, t0.plusMinutes(1), set(bench, 1, "1", 1)),
                        session(UUID.randomUUID(), null, t0, set(aliceExercise, 1, "50", 5)),
                        session(UUID.randomUUID(), null, t0, new SyncSet(UUID.randomUUID(), bench, 1, new BigDecimal("50"), 0, false)),
                        session(UUID.randomUUID(), null, OffsetDateTime.now().plusDays(1), set(bench, 1, "50", 5)),
                        session(bobSession, null, t0, set(bench, 1, "60", 5))),
                List.of(new SyncDeletion("session", aliceSession, t0.plusMinutes(30)))));

        assertThat(response.results()).extracting(SyncItemResult::status).containsExactly(
                Status.REJECTED,  // someone else's custom exercise
                Status.REJECTED,  // someone else's session id
                Status.REJECTED,  // set references someone else's custom exercise
                Status.REJECTED,  // reps = 0 fails validation
                Status.REJECTED,  // timestamp a day in the future
                Status.APPLIED,   // the valid item still goes through
                Status.REJECTED); // deleting someone else's session
        assertThat(count("SELECT count(*) FROM workout_sessions WHERE id = ?", aliceSession)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM workout_sessions WHERE id = ?", bobSession)).isEqualTo(1);
    }

    @Test
    void deletingAnExerciseStillInUseIsRejected() {
        UUID fly = UUID.randomUUID();
        syncService.push(user, new SyncPushRequest(List.of(new SyncExercise(fly, "Cable Fly", chest, true, t0)),
                null, List.of(session(UUID.randomUUID(), null, t0, set(fly, 1, "20", 12))), null));

        SyncPushResponse response = syncService.push(user, new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("exercise", fly, t0.plusMinutes(5)))));

        assertThat(response.results()).singleElement().satisfies(r -> {
            assertThat(r.status()).isEqualTo(Status.REJECTED);
            assertThat(r.message()).contains("in routines or workout history");
        });
        assertThat(count("SELECT count(*) FROM exercises WHERE id = ?", fly)).isEqualTo(1);
    }

    // ------------------------------------------------------------------ helpers

    private User newUser() {
        User u = userRepository.save(new User("sync-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }

    private Status push(SyncSession session) {
        return syncService.push(user, new SyncPushRequest(null, null, List.of(session), null))
                .results().get(0).status();
    }

    private static SyncSession session(UUID id, UUID routineId, OffsetDateTime modifiedAt, SyncSet... sets) {
        return new SyncSession(id, routineId, modifiedAt.minusMinutes(1), null, modifiedAt, List.of(sets));
    }

    private static SyncSet set(UUID exerciseId, int setNumber, String kg, int reps) {
        return new SyncSet(UUID.randomUUID(), exerciseId, setNumber, new BigDecimal(kg), reps, false);
    }

    private BigDecimal maxWeightKg() {
        return jdbc.queryForObject("SELECT value FROM personal_records WHERE user_id = ? AND exercise_id = ? AND record_type = 'max_weight'",
                BigDecimal.class, user.getId(), bench);
    }

    private long count(String sql, UUID id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }
}
