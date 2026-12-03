package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Service
public class PersonalRecordService {

    private final PersonalRecordRepository personalRecordRepository;
    private final WorkoutSetRepository workoutSetRepository;

    public PersonalRecordService(PersonalRecordRepository personalRecordRepository,
                                 WorkoutSetRepository workoutSetRepository) {
        this.personalRecordRepository = personalRecordRepository;
        this.workoutSetRepository = workoutSetRepository;
    }

    /** Incremental update after a new set is logged: a record only ever moves up here. */
    @Transactional
    public void updateRecordsForSet(WorkoutSet set) {
        if (set.isWarmup()) {
            return;
        }

        for (RecordType recordType : RecordType.values()) {
            checkAndUpdate(set, recordType, valueFor(recordType, set));
        }
    }

    /**
     * Removes the records that point at sets about to be deleted. Must run before the sets are
     * removed: the DB would cascade-delete those rows anyway, but doing it through JPA keeps the
     * persistence context consistent with the database.
     */
    @Transactional
    public void deleteRecordsAchievedIn(Collection<WorkoutSet> sets) {
        if (sets.isEmpty()) {
            return;
        }
        personalRecordRepository.deleteAll(personalRecordRepository.findAllByAchievedInSetIn(sets));
    }

    /**
     * Rebuilds a user's records for one exercise from the remaining working sets. Needed after
     * sets are deleted, since a deleted set may have held a record that must fall back to the
     * next-best set (not disappear, and not be claimed by whatever set is logged next).
     * Ties go to the earliest set, matching the strict "better than" rule of the incremental path.
     */
    @Transactional
    public void recomputeRecords(User user, Exercise exercise) {
        List<WorkoutSet> workingSets = workoutSetRepository.findWorkingSets(user.getId(), exercise.getId());

        for (RecordType recordType : RecordType.values()) {
            WorkoutSet best = null;
            BigDecimal bestValue = null;
            for (WorkoutSet set : workingSets) {
                BigDecimal value = valueFor(recordType, set);
                if (bestValue == null || value.compareTo(bestValue) > 0) {
                    best = set;
                    bestValue = value;
                }
            }

            Optional<PersonalRecord> existing =
                    personalRecordRepository.findByUserAndExerciseAndRecordType(user, exercise, recordType);
            if (best == null) {
                existing.ifPresent(personalRecordRepository::delete);
            } else if (existing.isEmpty()) {
                // Original achievement time isn't stored per set; the session start is the closest truth.
                personalRecordRepository.save(new PersonalRecord(user, exercise, recordType, bestValue,
                        best.getSession().getStartedAt(), best));
            } else if (!existing.get().getAchievedInSet().getId().equals(best.getId())
                    || existing.get().getValue().compareTo(bestValue) != 0) {
                existing.get().update(bestValue, best.getSession().getStartedAt(), best);
            }
        }
    }

    static BigDecimal valueFor(RecordType recordType, WorkoutSet set) {
        return switch (recordType) {
            case MAX_WEIGHT -> set.getWeight().setScale(WeightUnit.STORAGE_SCALE, RoundingMode.HALF_UP);
            case MAX_SET_VOLUME -> set.getWeight().multiply(BigDecimal.valueOf(set.getReps()))
                    .setScale(WeightUnit.STORAGE_SCALE, RoundingMode.HALF_UP);
            case ESTIMATED_1RM -> estimate1RM(set.getWeight(), set.getReps());
        };
    }

    /** Epley: weight x (1 + reps / 30). */
    static BigDecimal estimate1RM(BigDecimal weight, int reps) {
        BigDecimal repsOverThirty = BigDecimal.valueOf(reps)
                .divide(BigDecimal.valueOf(30), 6, RoundingMode.HALF_UP);
        return weight.multiply(BigDecimal.ONE.add(repsOverThirty))
                .setScale(WeightUnit.STORAGE_SCALE, RoundingMode.HALF_UP);
    }

    private void checkAndUpdate(WorkoutSet set, RecordType recordType, BigDecimal candidateValue) {
        User user = set.getSession().getUser();
        Exercise exercise = set.getExercise();

        personalRecordRepository.findByUserAndExerciseAndRecordType(user, exercise, recordType)
                .ifPresentOrElse(
                        existing -> {
                            if (candidateValue.compareTo(existing.getValue()) > 0) {
                                existing.update(candidateValue, OffsetDateTime.now(), set);
                            }
                        },
                        () -> personalRecordRepository.save(
                                new PersonalRecord(user, exercise, recordType, candidateValue, OffsetDateTime.now(), set))
                );
    }
}
