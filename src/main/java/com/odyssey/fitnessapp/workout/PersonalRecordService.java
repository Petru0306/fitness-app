package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

@Service
public class PersonalRecordService {

    private final PersonalRecordRepository personalRecordRepository;

    public PersonalRecordService(PersonalRecordRepository personalRecordRepository) {
        this.personalRecordRepository = personalRecordRepository;
    }

    @Transactional
    public void updateRecordsForSet(WorkoutSet set) {
        if (set.isWarmup()) {
            return;
        }

        checkAndUpdate(set, RecordType.MAX_WEIGHT, set.getWeight());
        checkAndUpdate(set, RecordType.MAX_SET_VOLUME, set.getWeight().multiply(BigDecimal.valueOf(set.getReps())));
        checkAndUpdate(set, RecordType.ESTIMATED_1RM, estimate1RM(set.getWeight(), set.getReps()));
    }

    private BigDecimal estimate1RM(BigDecimal weight, int reps) {
        BigDecimal repsOverThirty = BigDecimal.valueOf(reps)
                .divide(BigDecimal.valueOf(30), 4, RoundingMode.HALF_UP);
        return weight.multiply(BigDecimal.ONE.add(repsOverThirty))
                .setScale(2, RoundingMode.HALF_UP);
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
