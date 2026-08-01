package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, UUID> {

    @EntityGraph(attributePaths = {"routine", "workoutSets", "workoutSets.exercise"})
    Optional<WorkoutSession> findByIdAndUserId(UUID id, UUID userId);

    @EntityGraph(attributePaths = {"routine", "workoutSets", "workoutSets.exercise"})
    List<WorkoutSession> findAllByUserIdOrderByStartedAtDesc(UUID userId);
}
