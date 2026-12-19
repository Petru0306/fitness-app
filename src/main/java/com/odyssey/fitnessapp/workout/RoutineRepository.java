package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoutineRepository extends JpaRepository<Routine, UUID> {

    Optional<Routine> findByIdAndUserId(UUID id, UUID userId);

    List<Routine> findAllByUserId(UUID userId);

    long countByUserIdAndCreatedAtAfter(UUID userId, OffsetDateTime after);

    @EntityGraph(attributePaths = {"routineExercises", "routineExercises.exercise"})
    @Query("""
            SELECT r FROM Routine r
            WHERE r.user.id = :userId
              AND r.updatedAt > :since
            """)
    List<Routine> findChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);
}
