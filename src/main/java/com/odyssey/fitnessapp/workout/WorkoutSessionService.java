package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.sync.SyncEntityType;
import com.odyssey.fitnessapp.sync.TombstoneService;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class WorkoutSessionService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final RoutineRepository routineRepository;
    private final ExerciseRepository exerciseRepository;
    private final PersonalRecordService personalRecordService;
    private final TombstoneService tombstoneService;
    private final EntityManager entityManager;

    public WorkoutSessionService(WorkoutSessionRepository workoutSessionRepository,
                                  RoutineRepository routineRepository,
                                  ExerciseRepository exerciseRepository,
                                  PersonalRecordService personalRecordService,
                                  TombstoneService tombstoneService,
                                  EntityManager entityManager) {
        this.workoutSessionRepository = workoutSessionRepository;
        this.routineRepository = routineRepository;
        this.exerciseRepository = exerciseRepository;
        this.personalRecordService = personalRecordService;
        this.tombstoneService = tombstoneService;
        this.entityManager = entityManager;
    }

    public WorkoutSession startSession(User user, UUID routineId) {
        Routine routine = null;
        if (routineId != null) {
            routine = routineRepository.findByIdAndUserId(routineId, user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Routine not found: " + routineId));
        }

        WorkoutSession session = new WorkoutSession(user, routine);
        // saveAndFlush: id (GenerationType.UUID) and startedAt (@CreationTimestamp) are only
        // populated on the in-memory entity once the INSERT actually runs.
        workoutSessionRepository.saveAndFlush(session);
        return session;
    }

    public WorkoutSet logSet(UUID sessionId, User user, LogSetRequest request) {
        WorkoutSession session = findOwnedSession(sessionId, user);
        Exercise exercise = exerciseRepository.findVisibleExercise(request.exerciseId(), user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Exercise not found: " + request.exerciseId()));

        // The client sends weight in the user's unit; storage is always kg.
        BigDecimal weightKg = user.getWeightUnitPref().toKg(request.weight());
        WorkoutSet set = session.addSet(exercise, request.setNumber(), weightKg, request.reps(), request.warmup(),
                request.rir());
        // session is already managed (fetched above), so saveAndFlush() here would call
        // merge() under the hood, which returns a detached COPY rather than attaching this
        // exact `set` instance - flush() alone lets the normal cascade=ALL persist happen
        // in place and populates `set`'s id, which personalRecordService needs as a real FK.
        entityManager.flush();

        personalRecordService.updateRecordsForSet(set);

        return set;
    }

    public void removeSet(UUID sessionId, UUID setId, User user) {
        WorkoutSession session = findOwnedSession(sessionId, user);
        WorkoutSet set = session.getWorkoutSets().stream()
                .filter(s -> s.getId().equals(setId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Set not found: " + setId));

        personalRecordService.deleteRecordsAchievedIn(List.of(set));
        session.removeSet(set);
        // Execute the DELETEs before recomputing, so the removed set is no longer a candidate.
        entityManager.flush();
        personalRecordService.recomputeRecords(session.getUser(), set.getExercise());
    }

    public void deleteSession(UUID sessionId, User user) {
        delete(findOwnedSession(sessionId, user), OffsetDateTime.now());
    }

    /**
     * Deletes a session, recomputes the records its sets held, and records the deletion for sync.
     *
     * @param deletedAt when the deletion happened (client clock when it comes from sync)
     */
    public void delete(WorkoutSession session, OffsetDateTime deletedAt) {
        List<WorkoutSet> sets = List.copyOf(session.getWorkoutSets());
        Set<Exercise> affectedExercises = new LinkedHashSet<>();
        sets.forEach(s -> affectedExercises.add(s.getExercise()));
        User owner = session.getUser();

        personalRecordService.deleteRecordsAchievedIn(sets);
        workoutSessionRepository.delete(session);
        entityManager.flush();
        affectedExercises.forEach(exercise -> personalRecordService.recomputeRecords(owner, exercise));
        tombstoneService.record(owner.getId(), SyncEntityType.SESSION, session.getId(), deletedAt);
    }

    public WorkoutSession endSession(UUID sessionId, User user) {
        WorkoutSession session = findOwnedSession(sessionId, user);
        session.endSession();
        return session;
    }

    @Transactional(readOnly = true)
    public WorkoutSession getSession(UUID id, User user) {
        return findOwnedSession(id, user);
    }

    @Transactional(readOnly = true)
    public List<WorkoutSession> listSessions(User user) {
        return workoutSessionRepository.findAllByUserIdOrderByStartedAtDesc(user.getId());
    }

    private WorkoutSession findOwnedSession(UUID id, User user) {
        return workoutSessionRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Workout session not found: " + id));
    }
}
