package com.odyssey.fitnessapp.exercise;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExerciseRepository extends JpaRepository<Exercise, UUID> {

    List<Exercise> findByCreatedByUserIsNullOrCreatedByUserId(UUID userId);

    Optional<Exercise> findByIdAndCreatedByUserId(UUID id, UUID userId);

    @Query("SELECT e FROM Exercise e WHERE e.id = :id AND (e.createdByUser IS NULL OR e.createdByUser.id = :userId)")
    Optional<Exercise> findVisibleExercise(@Param("id") UUID id, @Param("userId") UUID userId);
}
