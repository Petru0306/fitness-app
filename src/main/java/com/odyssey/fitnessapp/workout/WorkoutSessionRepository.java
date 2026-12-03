package com.odyssey.fitnessapp.workout;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutSessionRepository extends JpaRepository<WorkoutSession, UUID> {

    @EntityGraph(attributePaths = {"routine", "workoutSets", "workoutSets.exercise"})
    Optional<WorkoutSession> findByIdAndUserId(UUID id, UUID userId);

    @EntityGraph(attributePaths = {"routine", "workoutSets", "workoutSets.exercise"})
    List<WorkoutSession> findAllByUserIdOrderByStartedAtDesc(UUID userId);

    @EntityGraph(attributePaths = {"routine", "workoutSets", "workoutSets.exercise"})
    @Query("""
            SELECT s FROM WorkoutSession s
            WHERE s.user.id = :userId
              AND s.updatedAt > :since
            """)
    List<WorkoutSession> findChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);

    /**
     * The user's most recent sessions that contain the exercise, newest first.
     *
     * @param excludeSessionId  typically the in-progress session, so "last time" means a previous workout; nullable
     * @param requireWorkingSet when true, sessions where the exercise only has warmup sets are skipped
     */
    @Query("""
            SELECT s FROM WorkoutSession s
            WHERE s.user.id = :userId
              AND (:excludeSessionId IS NULL OR s.id <> :excludeSessionId)
              AND EXISTS (SELECT 1 FROM WorkoutSet ws
                          WHERE ws.session = s AND ws.exercise.id = :exerciseId
                            AND (:requireWorkingSet = false OR ws.warmup = false))
            ORDER BY s.startedAt DESC
            """)
    List<WorkoutSession> findRecentContainingExercise(@Param("userId") UUID userId,
                                                      @Param("exerciseId") UUID exerciseId,
                                                      @Param("excludeSessionId") UUID excludeSessionId,
                                                      @Param("requireWorkingSet") boolean requireWorkingSet,
                                                      Limit limit);
}
