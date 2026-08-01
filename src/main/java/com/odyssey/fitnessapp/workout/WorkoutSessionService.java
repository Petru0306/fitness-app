package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class WorkoutSessionService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final RoutineRepository routineRepository;
    private final ExerciseRepository exerciseRepository;
    private final PersonalRecordService personalRecordService;
    private final EntityManager entityManager;

    public WorkoutSessionService(WorkoutSessionRepository workoutSessionRepository,
                                  RoutineRepository routineRepository,
                                  ExerciseRepository exerciseRepository,
                                  PersonalRecordService personalRecordService,
                                  EntityManager entityManager) {
        this.workoutSessionRepository = workoutSessionRepository;
        this.routineRepository = routineRepository;
        this.exerciseRepository = exerciseRepository;
        this.personalRecordService = personalRecordService;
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

        WorkoutSet set = session.addSet(exercise, request.setNumber(), request.weight(), request.reps(), request.warmup());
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

        session.removeSet(set);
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
