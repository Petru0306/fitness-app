package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalRecordRepository extends JpaRepository<PersonalRecord, UUID> {

    Optional<PersonalRecord> findByUserAndExerciseAndRecordType(User user, Exercise exercise, RecordType recordType);

    @EntityGraph(attributePaths = {"exercise", "exercise.muscleGroup"})
    List<PersonalRecord> findAllByUserId(UUID userId);

    List<PersonalRecord> findAllByAchievedInSetIn(Collection<WorkoutSet> sets);
}
