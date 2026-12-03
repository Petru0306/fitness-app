package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface WorkoutSetRepository extends JpaRepository<WorkoutSet, UUID> {

    /** All non-warmup sets a user ever logged for an exercise, oldest first. */
    @Query("""
            SELECT ws FROM WorkoutSet ws JOIN FETCH ws.session s
            WHERE s.user.id = :userId AND ws.exercise.id = :exerciseId AND ws.warmup = false
            ORDER BY s.startedAt ASC, ws.setNumber ASC
            """)
    List<WorkoutSet> findWorkingSets(@Param("userId") UUID userId, @Param("exerciseId") UUID exerciseId);

    @Query("""
            SELECT ws FROM WorkoutSet ws
            WHERE ws.session.id IN :sessionIds AND ws.exercise.id = :exerciseId
            ORDER BY ws.setNumber ASC
            """)
    List<WorkoutSet> findBySessionsAndExercise(@Param("sessionIds") Collection<UUID> sessionIds,
                                               @Param("exerciseId") UUID exerciseId);
}
