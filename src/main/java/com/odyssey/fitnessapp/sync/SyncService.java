package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.exercise.MuscleGroup;
import com.odyssey.fitnessapp.exercise.MuscleGroupRepository;
import com.odyssey.fitnessapp.exercise.ExerciseContentResponse;
import com.odyssey.fitnessapp.exercise.MuscleGroupResponse;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.UserResponse;
import com.odyssey.fitnessapp.user.WeightUnit;
import com.odyssey.fitnessapp.workout.PersonalRecordRepository;
import com.odyssey.fitnessapp.workout.PersonalRecordService;
import com.odyssey.fitnessapp.workout.Routine;
import com.odyssey.fitnessapp.workout.RoutineRepository;
import com.odyssey.fitnessapp.workout.WorkoutSession;
import com.odyssey.fitnessapp.workout.WorkoutSessionRepository;
import com.odyssey.fitnessapp.workout.WorkoutSessionService;
import com.odyssey.fitnessapp.workout.WorkoutSet;
import jakarta.persistence.PersistenceException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.odyssey.fitnessapp.sync.SyncEntityType.BODY_WEIGHT;
import static com.odyssey.fitnessapp.sync.SyncEntityType.EXERCISE;
import static com.odyssey.fitnessapp.sync.SyncEntityType.FOOD;
import static com.odyssey.fitnessapp.sync.SyncEntityType.FOOD_ENTRY;
import static com.odyssey.fitnessapp.sync.SyncEntityType.MEASUREMENT;
import static com.odyssey.fitnessapp.sync.SyncEntityType.MEASUREMENT_TYPE;
import static com.odyssey.fitnessapp.sync.SyncEntityType.PHOTO;
import static com.odyssey.fitnessapp.sync.SyncEntityType.ROUTINE;
import static com.odyssey.fitnessapp.sync.SyncEntityType.SESSION;
import static com.odyssey.fitnessapp.sync.SyncEntityType.SPLIT;
import static com.odyssey.fitnessapp.sync.SyncEntityType.TRAINING_PROFILE;

/**
 * Offline-first sync: clients push their pending changes and pull everything changed since
 * their last cursor. Conflicts are resolved last-write-wins on the client-reported modification
 * time; deletions compete with edits by the same rule (see {@link SyncTombstone}).
 */
@Service
public class SyncService {

    /** How far each pull cursor reaches back into the previous window; see {@link SyncPullResponse#cursor()}. */
    static final Duration CURSOR_OVERLAP = Duration.ofSeconds(30);

    /** Stands in for "no cursor" (first pull), so the queries never bind an untyped NULL timestamp. */
    private static final OffsetDateTime BEGINNING = OffsetDateTime.parse("1970-01-01T00:00:00Z");

    /** A device clock this far ahead would win every conflict, so such timestamps are refused. */
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);

    private final TransactionTemplate itemTransaction;
    private final Validator validator;
    private final UserRepository userRepository;
    private final ExerciseRepository exerciseRepository;
    private final MuscleGroupRepository muscleGroupRepository;
    private final RoutineRepository routineRepository;
    private final WorkoutSessionRepository workoutSessionRepository;
    private final WorkoutSessionService workoutSessionService;
    private final PersonalRecordRepository personalRecordRepository;
    private final PersonalRecordService personalRecordService;
    private final TombstoneService tombstoneService;
    private final SyncTombstoneRepository tombstoneRepository;
    private final NutritionSync nutritionSync;
    private final ProgressSync progressSync;
    private final TrainingProfileSync trainingProfileSync;
    private final SplitSync splitSync;

    public SyncService(PlatformTransactionManager transactionManager,
                       Validator validator,
                       UserRepository userRepository,
                       ExerciseRepository exerciseRepository,
                       MuscleGroupRepository muscleGroupRepository,
                       RoutineRepository routineRepository,
                       WorkoutSessionRepository workoutSessionRepository,
                       WorkoutSessionService workoutSessionService,
                       PersonalRecordRepository personalRecordRepository,
                       PersonalRecordService personalRecordService,
                       TombstoneService tombstoneService,
                       SyncTombstoneRepository tombstoneRepository,
                       NutritionSync nutritionSync,
                       ProgressSync progressSync,
                       TrainingProfileSync trainingProfileSync,
                       SplitSync splitSync) {
        this.itemTransaction = new TransactionTemplate(transactionManager);
        // Each item commits or rolls back on its own: one bad item must not block the rest of the
        // outbox (or, if the push were all-or-nothing, block the device's sync forever).
        this.itemTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.validator = validator;
        this.userRepository = userRepository;
        this.exerciseRepository = exerciseRepository;
        this.muscleGroupRepository = muscleGroupRepository;
        this.routineRepository = routineRepository;
        this.workoutSessionRepository = workoutSessionRepository;
        this.workoutSessionService = workoutSessionService;
        this.personalRecordRepository = personalRecordRepository;
        this.personalRecordService = personalRecordService;
        this.tombstoneService = tombstoneService;
        this.tombstoneRepository = tombstoneRepository;
        this.nutritionSync = nutritionSync;
        this.progressSync = progressSync;
        this.trainingProfileSync = trainingProfileSync;
        this.splitSync = splitSync;
    }

    // ------------------------------------------------------------------ push

    public SyncPushResponse push(User user, SyncPushRequest request) {
        List<SyncItemResult> results = new ArrayList<>();
        for (SyncExercise item : request.exercisesOrEmpty()) {
            results.add(apply(EXERCISE, item, () -> upsertExercise(user, item)));
        }
        for (SyncRoutine item : request.routinesOrEmpty()) {
            results.add(apply(ROUTINE, item, () -> upsertRoutine(user, item)));
        }
        for (SyncSession item : request.sessionsOrEmpty()) {
            results.add(apply(SESSION, item, () -> upsertSession(user, item)));
        }
        for (SyncFood item : request.foodsOrEmpty()) {
            results.add(apply(FOOD, item, () -> nutritionSync.upsertFood(user, item)));
        }
        for (SyncFoodEntry item : request.foodEntriesOrEmpty()) {
            results.add(apply(FOOD_ENTRY, item, () -> nutritionSync.upsertFoodEntry(user, item)));
        }
        for (SyncBodyWeight item : request.bodyWeightsOrEmpty()) {
            results.add(apply(BODY_WEIGHT, item, () -> nutritionSync.upsertBodyWeight(user, item)));
        }
        for (SyncMeasurementType item : request.measurementTypesOrEmpty()) {
            results.add(apply(MEASUREMENT_TYPE, item, () -> progressSync.upsertType(user, item)));
        }
        for (SyncMeasurement item : request.measurementsOrEmpty()) {
            results.add(apply(MEASUREMENT, item, () -> progressSync.upsertMeasurement(user, item)));
        }
        for (SyncPhoto item : request.photosOrEmpty()) {
            results.add(apply(PHOTO, item, () -> progressSync.upsertPhoto(user, item)));
        }
        for (SyncTrainingProfile item : request.trainingProfilesOrEmpty()) {
            results.add(apply(TRAINING_PROFILE, item, () -> trainingProfileSync.upsert(user, item)));
        }
        for (SyncSplit item : request.splitsOrEmpty()) {
            results.add(apply(SPLIT, item, () -> splitSync.upsert(user, item)));
        }
        for (SyncDeletion item : request.deletionsOrEmpty()) {
            SyncEntityType type = item == null ? null : SyncEntityType.fromWire(item.entityType());
            results.add(apply(type, item, () -> delete(user, type, item)));
        }
        return new SyncPushResponse(results);
    }

    private <T> SyncItemResult apply(SyncEntityType type, T item, Supplier<SyncItemResult> action) {
        UUID id = idOf(item);
        String typeName = type == null ? null : type.toDbValue();
        if (item == null) {
            return new SyncItemResult(typeName, null, SyncItemResult.Status.REJECTED, "Item is null");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(item);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            return new SyncItemResult(typeName, id, SyncItemResult.Status.REJECTED, message);
        }
        try {
            return itemTransaction.execute(status -> action.get());
        } catch (IllegalArgumentException | ResourceNotFoundException e) {
            return SyncItemResult.rejected(type, id, e.getMessage());
        } catch (DataIntegrityViolationException | PersistenceException | TransactionSystemException e) {
            // TransactionSystemException: deferred constraints (V9, V13) are only checked at COMMIT.
            return SyncItemResult.rejected(type, id, "Conflicting data");
        } catch (DataAccessException e) {
            // Anything else from the database is not the item's fault (e.g. connectivity):
            // fail the request so the client retries the whole outbox later.
            throw e;
        }
    }

    private SyncItemResult upsertExercise(User user, SyncExercise dto) {
        OffsetDateTime modifiedAt = clientTime(dto.modifiedAt());
        MuscleGroup muscleGroup = muscleGroupRepository.findById(dto.muscleGroupId())
                .orElseThrow(() -> new IllegalArgumentException("Muscle group not found: " + dto.muscleGroupId()));

        Optional<Exercise> existing = exerciseRepository.findById(dto.id());
        if (existing.isPresent()) {
            Exercise exercise = existing.get();
            if (!isOwnCustom(exercise, user)) {
                return SyncItemResult.rejected(EXERCISE, dto.id(), "Not one of your custom exercises");
            }
            if (!modifiedAt.isAfter(exercise.getModifiedAt())) {
                return notNewer(EXERCISE, exercise, modifiedAt);
            }
            exercise.setName(dto.name());
            exercise.setMuscleGroup(muscleGroup);
            exercise.markModified(modifiedAt);
            return SyncItemResult.applied(EXERCISE, dto.id());
        }

        Optional<OffsetDateTime> deletedAt = tombstoneService.deletedAt(user.getId(), EXERCISE, dto.id());
        if (deletedAt.isPresent() && !modifiedAt.isAfter(deletedAt.get())) {
            tombstoneService.requestResend(user.getId(), EXERCISE, dto.id());
            return SyncItemResult.stale(EXERCISE, dto.id(), "Deleted after this change");
        }
        Exercise exercise = new Exercise(dto.id(), muscleGroup, dto.name(), true);
        exercise.setCreatedByUser(user);
        exercise.markModified(modifiedAt);
        exerciseRepository.saveAndFlush(exercise);
        deletedAt.ifPresent(at -> tombstoneService.clear(user.getId(), EXERCISE, dto.id()));
        return SyncItemResult.applied(EXERCISE, dto.id());
    }

    private SyncItemResult upsertRoutine(User user, SyncRoutine dto) {
        OffsetDateTime modifiedAt = clientTime(dto.modifiedAt());

        Optional<Routine> existing = routineRepository.findById(dto.id());
        Optional<OffsetDateTime> deletedAt = Optional.empty();
        if (existing.isPresent()) {
            if (!existing.get().getUser().getId().equals(user.getId())) {
                return SyncItemResult.rejected(ROUTINE, dto.id(), "Not one of your routines");
            }
            if (!modifiedAt.isAfter(existing.get().getModifiedAt())) {
                return notNewer(ROUTINE, existing.get(), modifiedAt);
            }
        } else {
            deletedAt = tombstoneService.deletedAt(user.getId(), ROUTINE, dto.id());
            if (deletedAt.isPresent() && !modifiedAt.isAfter(deletedAt.get())) {
                tombstoneService.requestResend(user.getId(), ROUTINE, dto.id());
                return SyncItemResult.stale(ROUTINE, dto.id(), "Deleted after this change");
            }
        }

        Map<UUID, Exercise> exercises = new HashMap<>();
        List<Routine.ExerciseSpec> specs = dto.exercises().stream()
                .map(re -> new Routine.ExerciseSpec(re.id(), visibleExercise(re.exerciseId(), user, exercises),
                        re.orderIndex(), re.targetSets(), re.targetReps(), re.targetRepsMin(), re.restSeconds(),
                        re.supersetGroup()))
                .toList();

        Routine routine = existing.orElseGet(() -> new Routine(dto.id(), user, dto.name()));
        routine.setName(dto.name());
        routine.syncExercises(specs);
        routine.markModified(modifiedAt);
        if (existing.isEmpty()) {
            routineRepository.save(routine);
        }
        // Surfaces id clashes / constraint violations as this item's failure, translated.
        routineRepository.flush();
        deletedAt.ifPresent(at -> tombstoneService.clear(user.getId(), ROUTINE, dto.id()));
        return SyncItemResult.applied(ROUTINE, dto.id());
    }

    private SyncItemResult upsertSession(User user, SyncSession dto) {
        OffsetDateTime modifiedAt = clientTime(dto.modifiedAt());
        OffsetDateTime startedAt = clientTime(dto.startedAt());
        OffsetDateTime endedAt = dto.endedAt() == null ? null : clientTime(dto.endedAt());
        if (endedAt != null && endedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("endedAt is before startedAt");
        }

        Optional<WorkoutSession> existing = workoutSessionRepository.findById(dto.id());
        Optional<OffsetDateTime> deletedAt = Optional.empty();
        if (existing.isPresent()) {
            if (!existing.get().getUser().getId().equals(user.getId())) {
                return SyncItemResult.rejected(SESSION, dto.id(), "Not one of your sessions");
            }
            if (!modifiedAt.isAfter(existing.get().getModifiedAt())) {
                return notNewer(SESSION, existing.get(), modifiedAt);
            }
        } else {
            deletedAt = tombstoneService.deletedAt(user.getId(), SESSION, dto.id());
            if (deletedAt.isPresent() && !modifiedAt.isAfter(deletedAt.get())) {
                tombstoneService.requestResend(user.getId(), SESSION, dto.id());
                return SyncItemResult.stale(SESSION, dto.id(), "Deleted after this change");
            }
        }

        Routine routine = dto.routineId() == null ? null
                : routineRepository.findByIdAndUserId(dto.routineId(), user.getId()).orElse(null);
        Map<UUID, Exercise> exercises = new HashMap<>();
        List<WorkoutSession.SetSpec> specs = dto.sets().stream()
                .map(s -> new WorkoutSession.SetSpec(s.id(), visibleExercise(s.exerciseId(), user, exercises),
                        s.setNumber(), s.weightKg().setScale(WeightUnit.STORAGE_SCALE, RoundingMode.HALF_UP),
                        s.reps(), s.warmup(), s.rir()))
                .toList();

        WorkoutSession session = existing.orElseGet(() -> new WorkoutSession(dto.id(), user, routine, startedAt));

        // Records must be recomputed for every exercise the session touched before or after.
        Set<Exercise> affected = new LinkedHashSet<>();
        session.getWorkoutSets().forEach(s -> affected.add(s.getExercise()));
        specs.forEach(s -> affected.add(s.exercise()));
        Set<UUID> keptIds = specs.stream().map(WorkoutSession.SetSpec::id).collect(Collectors.toSet());
        List<WorkoutSet> removed = session.getWorkoutSets().stream().filter(s -> !keptIds.contains(s.getId())).toList();
        personalRecordService.deleteRecordsAchievedIn(removed);

        session.setRoutine(routine);
        session.setStartedAt(startedAt);
        session.syncSets(specs);
        session.setEndedAt(endedAt);
        session.markModified(modifiedAt);
        if (existing.isEmpty()) {
            workoutSessionRepository.save(session);
        }
        workoutSessionRepository.flush();
        deletedAt.ifPresent(at -> tombstoneService.clear(user.getId(), SESSION, dto.id()));

        User owner = session.getUser();
        affected.forEach(exercise -> personalRecordService.recomputeRecords(owner, exercise));
        return SyncItemResult.applied(SESSION, dto.id());
    }

    private SyncItemResult delete(User user, SyncEntityType type, SyncDeletion dto) {
        OffsetDateTime deletedAt = clientTime(dto.deletedAt());
        return switch (type) {
            case FOOD, FOOD_ENTRY, BODY_WEIGHT -> nutritionSync.delete(user, type, dto);
            case MEASUREMENT_TYPE, MEASUREMENT, PHOTO -> progressSync.delete(user, type, dto);
            case TRAINING_PROFILE -> SyncItemResult.rejected(type, dto.id(), "The profile can only be edited");
            case SPLIT -> splitSync.delete(user, dto);
            case SESSION -> {
                Optional<WorkoutSession> existing = workoutSessionRepository.findById(dto.id());
                if (existing.isEmpty()) {
                    tombstoneService.record(user.getId(), SESSION, dto.id(), deletedAt);
                    yield SyncItemResult.applied(SESSION, dto.id());
                }
                WorkoutSession session = existing.get();
                if (!session.getUser().getId().equals(user.getId())) {
                    yield SyncItemResult.rejected(SESSION, dto.id(), "Not one of your sessions");
                }
                if (session.getModifiedAt().isAfter(deletedAt)) {
                    session.requestResend();
                    yield SyncItemResult.stale(SESSION, dto.id(), "Changed after this deletion");
                }
                workoutSessionService.delete(session, deletedAt);
                yield SyncItemResult.applied(SESSION, dto.id());
            }
            case ROUTINE -> {
                Optional<Routine> existing = routineRepository.findById(dto.id());
                if (existing.isPresent()) {
                    Routine routine = existing.get();
                    if (!routine.getUser().getId().equals(user.getId())) {
                        yield SyncItemResult.rejected(ROUTINE, dto.id(), "Not one of your routines");
                    }
                    if (routine.getModifiedAt().isAfter(deletedAt)) {
                        routine.requestResend();
                    yield SyncItemResult.stale(ROUTINE, dto.id(), "Changed after this deletion");
                    }
                    routineRepository.delete(routine);
                    routineRepository.flush();
                }
                tombstoneService.record(user.getId(), ROUTINE, dto.id(), deletedAt);
                yield SyncItemResult.applied(ROUTINE, dto.id());
            }
            case EXERCISE -> {
                Optional<Exercise> existing = exerciseRepository.findById(dto.id());
                if (existing.isPresent()) {
                    Exercise exercise = existing.get();
                    if (!isOwnCustom(exercise, user)) {
                        yield SyncItemResult.rejected(EXERCISE, dto.id(), "Not one of your custom exercises");
                    }
                    if (exercise.getModifiedAt().isAfter(deletedAt)) {
                        exercise.requestResend();
                    yield SyncItemResult.stale(EXERCISE, dto.id(), "Changed after this deletion");
                    }
                    exerciseRepository.delete(exercise);
                    try {
                        exerciseRepository.flush();
                    } catch (DataIntegrityViolationException e) {
                        throw new IllegalArgumentException("Exercise is used in routines or workout history");
                    }
                }
                tombstoneService.record(user.getId(), EXERCISE, dto.id(), deletedAt);
                yield SyncItemResult.applied(EXERCISE, dto.id());
            }
        };
    }

    // ------------------------------------------------------------------ pull

    @Transactional(readOnly = true)
    public SyncPullResponse pull(UUID userId, OffsetDateTime since) {
        // Taken before reading, so anything committed while we read is caught by the next pull.
        OffsetDateTime serverNow = OffsetDateTime.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        OffsetDateTime changedAfter = since == null ? BEGINNING : since;

        List<MuscleGroupResponse> muscleGroups = muscleGroupRepository.findAll(Sort.by("name")).stream()
                .map(mg -> new MuscleGroupResponse(mg.getId(), mg.getName()))
                .toList();

        List<SyncExercise> exercises = exerciseRepository.findVisibleChangedSince(userId, changedAfter).stream()
                .map(e -> new SyncExercise(e.getId(), e.getName(), e.getMuscleGroup().getId(), e.isCustom(),
                        e.getModifiedAt(), ExerciseContentResponse.of(e.getContent())))
                .toList();

        List<SyncRoutine> routines = routineRepository.findChangedSince(userId, changedAfter).stream()
                .map(r -> new SyncRoutine(r.getId(), r.getName(), r.getModifiedAt(),
                        r.getRoutineExercises().stream()
                                .map(re -> new SyncRoutineExercise(re.getId(), re.getExercise().getId(),
                                        re.getOrderIndex(), re.getTargetSets(), re.getTargetReps(),
                                        re.getTargetRepsMin(), re.getRestSeconds(), re.getSupersetGroup()))
                                .toList()))
                .toList();

        List<SyncSession> sessions = workoutSessionRepository.findChangedSince(userId, changedAfter).stream()
                .map(s -> new SyncSession(s.getId(), s.getRoutine() == null ? null : s.getRoutine().getId(),
                        s.getStartedAt(), s.getEndedAt(), s.getModifiedAt(),
                        s.getWorkoutSets().stream()
                                .sorted(Comparator.comparingInt(WorkoutSet::getSetNumber)
                                        .thenComparing(WorkoutSet::getId))
                                .map(ws -> new SyncSet(ws.getId(), ws.getExercise().getId(), ws.getSetNumber(),
                                        ws.getWeight(), ws.getReps(), ws.isWarmup(), ws.getRir()))
                                .toList()))
                .toList();

        List<SyncPersonalRecord> records = personalRecordRepository.findAllByUserId(userId).stream()
                .map(pr -> new SyncPersonalRecord(pr.getExercise().getId(), pr.getRecordType().toDbValue(),
                        pr.getValue(), pr.getAchievedAt(), pr.getAchievedInSet().getId()))
                .toList();

        // A first pull starts from an empty local store, so there is nothing to delete yet.
        List<SyncDeletion> deletions = since == null ? List.of()
                : tombstoneRepository.findAllByUserIdAndRecordedAtAfter(userId, since).stream()
                        .map(t -> new SyncDeletion(t.getEntityType().toDbValue(), t.getEntityId(), t.getDeletedAt()))
                        .toList();

        return new SyncPullResponse(serverNow.minus(CURSOR_OVERLAP), UserResponse.from(user), muscleGroups,
                exercises, routines, sessions, records,
                nutritionSync.customFoodsChangedSince(userId, changedAfter),
                nutritionSync.foodEntriesChangedSince(userId, changedAfter),
                nutritionSync.bodyWeightsChangedSince(userId, changedAfter),
                nutritionSync.goals(userId),
                progressSync.typesChangedSince(userId, changedAfter),
                progressSync.measurementsChangedSince(userId, changedAfter),
                progressSync.photosChangedSince(userId, changedAfter),
                deletions,
                trainingProfileSync.current(userId),
                splitSync.changedSince(userId, changedAfter));
    }

    // ------------------------------------------------------------------ helpers

    /** Postgres keeps microseconds; truncating keeps "same timestamp" comparisons exact on re-push. */
    static OffsetDateTime clientTime(OffsetDateTime value) {
        OffsetDateTime normalized = value.truncatedTo(ChronoUnit.MICROS);
        if (normalized.isAfter(OffsetDateTime.now().plus(MAX_CLOCK_SKEW))) {
            throw new IllegalArgumentException("Timestamp is in the future (device clock wrong?): " + value);
        }
        return normalized;
    }

    /**
     * Equal timestamps mean the same change was pushed again: idempotent success, not a conflict.
     * Otherwise the client loses; its next pull must bring the server's version, so resend it.
     */
    static SyncItemResult notNewer(SyncEntityType type, SyncableEntity stored, OffsetDateTime incoming) {
        if (incoming.isEqual(stored.getModifiedAt())) {
            return SyncItemResult.applied(type, stored.getId());
        }
        stored.requestResend();
        return SyncItemResult.stale(type, stored.getId(), "The server has a newer change");
    }

    private static boolean isOwnCustom(Exercise exercise, User user) {
        return exercise.getCreatedByUser() != null && exercise.getCreatedByUser().getId().equals(user.getId());
    }

    private Exercise visibleExercise(UUID exerciseId, User user, Map<UUID, Exercise> cache) {
        return cache.computeIfAbsent(exerciseId, id -> exerciseRepository.findVisibleExercise(id, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Exercise not found: " + id)));
    }

    private static UUID idOf(Object item) {
        return switch (item) {
            case SyncExercise e -> e.id();
            case SyncRoutine r -> r.id();
            case SyncSession s -> s.id();
            case SyncFood f -> f.id();
            case SyncFoodEntry e -> e.id();
            case SyncBodyWeight b -> b.id();
            case SyncMeasurementType t -> t.id();
            case SyncMeasurement m -> m.id();
            case SyncPhoto p -> p.id();
            case SyncTrainingProfile p -> p.id();
            case SyncSplit s -> s.id();
            case SyncDeletion d -> d.id();
            case null, default -> null;
        };
    }
}
