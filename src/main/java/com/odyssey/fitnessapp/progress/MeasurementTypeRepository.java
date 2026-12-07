package com.odyssey.fitnessapp.progress;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeasurementTypeRepository extends JpaRepository<MeasurementType, UUID> {

    /** Predefined + the user's custom types written by the server after {@code since}. */
    @Query("""
            SELECT t FROM MeasurementType t
            WHERE (t.createdByUser IS NULL OR t.createdByUser.id = :userId) AND t.updatedAt > :since
            """)
    List<MeasurementType> findVisibleChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);

    @Query("SELECT t FROM MeasurementType t WHERE t.id = :id AND (t.createdByUser IS NULL OR t.createdByUser.id = :userId)")
    Optional<MeasurementType> findVisible(@Param("id") UUID id, @Param("userId") UUID userId);
}
