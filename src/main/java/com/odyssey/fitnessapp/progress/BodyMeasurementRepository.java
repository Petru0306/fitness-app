package com.odyssey.fitnessapp.progress;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface BodyMeasurementRepository extends JpaRepository<BodyMeasurement, UUID> {

    @Query("SELECT m FROM BodyMeasurement m JOIN FETCH m.type WHERE m.user.id = :userId AND m.updatedAt > :since")
    List<BodyMeasurement> findChangedSince(@Param("userId") UUID userId, @Param("since") OffsetDateTime since);
}
